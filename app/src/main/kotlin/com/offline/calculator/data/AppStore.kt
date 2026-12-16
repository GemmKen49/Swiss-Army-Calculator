package com.offline.calculator.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.offline.calculator.engine.AngleMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }
enum class Accent { WALLPAPER, BLUE, GREEN, ORANGE, PURPLE, RED, TEAL }
enum class KeyShape { CIRCLE, ROUNDED, SQUARE }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.WALLPAPER,
    val keyShape: KeyShape = KeyShape.CIRCLE,
    val keySpacing: Float = 8f,
    val keyTextScale: Float = 1f,
    val haptics: Boolean = true,
    val angleMode: AngleMode = AngleMode.DEG,
    /** Which keypad layout is showing: function keys or number pad. */
    val functionKeys: Boolean = false,
    val systemKeyboard: Boolean = false,
    /** The keypad is folded away, leaving only its top row. */
    val keypadCollapsed: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "calculator",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** All data the app keeps, stored privately on the device. */
class AppStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val shape = stringPreferencesKey("shape")
        val spacing = floatPreferencesKey("spacing")
        val textScale = floatPreferencesKey("textScale")
        val haptics = booleanPreferencesKey("haptics")
        val angle = stringPreferencesKey("angle")
        val scientific = booleanPreferencesKey("scientific")
        val systemKeyboard = booleanPreferencesKey("systemKeyboard")
        val keypadCollapsed = booleanPreferencesKey("keypadCollapsed")
        val history = stringPreferencesKey("history")
        val functions = stringPreferencesKey("functions")
        val notebook = stringPreferencesKey("notebook")
        val graphs = stringPreferencesKey("graphs")
        val matrices = stringPreferencesKey("matrices")
        val statistics = stringPreferencesKey("statistics")
        val statsPrefs = stringPreferencesKey("statsPrefs")
    }

    private val data: Flow<Preferences> = context.dataStore.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }

    val settings: Flow<Settings> = data.map { p ->
        val d = Settings()
        Settings(
            themeMode = enumOr(p[Keys.theme], d.themeMode),
            accent = enumOr(p[Keys.accent], d.accent),
            keyShape = enumOr(p[Keys.shape], d.keyShape),
            keySpacing = p[Keys.spacing] ?: d.keySpacing,
            keyTextScale = p[Keys.textScale] ?: d.keyTextScale,
            haptics = p[Keys.haptics] ?: d.haptics,
            angleMode = enumOr(p[Keys.angle], d.angleMode),
            functionKeys = p[Keys.scientific] ?: d.functionKeys,
            systemKeyboard = p[Keys.systemKeyboard] ?: d.systemKeyboard,
            keypadCollapsed = p[Keys.keypadCollapsed] ?: d.keypadCollapsed,
        )
    }

    /** Newest first. */
    val history: Flow<List<HistoryEntry>> = data.map { HistoryCodec.decode(it[Keys.history].orEmpty()) }

    val functions: Flow<List<String>> = data.map { p ->
        p[Keys.functions]?.split('\n') ?: listOf("sin(x)")
    }

    /** The graph tabs, as written by GraphCodec. */
    val graphs: Flow<String> = data.map { it[Keys.graphs].orEmpty() }

    suspend fun saveGraphs(text: String) = write { it[Keys.graphs] = text }

    /** Matrices A, B and C, as written by MatrixState.encode. */
    val matrices: Flow<String> = data.map { it[Keys.matrices].orEmpty() }

    suspend fun saveMatrices(text: String) = write { it[Keys.matrices] = text }

    /** The statistics list, as comma-separated numbers. */
    val statistics: Flow<String> = data.map { it[Keys.statistics].orEmpty() }

    suspend fun saveStatistics(text: String) = write { it[Keys.statistics] = text }

    /** Chart set-ups and probability boxes, as written by StatsPrefs. */
    val statsPrefs: Flow<String> = data.map { it[Keys.statsPrefs].orEmpty() }

    suspend fun saveStatsPrefs(text: String) = write { it[Keys.statsPrefs] = text }

    /** The calculator lines and memories, as written by NotebookCodec. */
    val notebook: Flow<String> = data.map { it[Keys.notebook].orEmpty() }

    suspend fun saveNotebook(text: String) = write { it[Keys.notebook] = text }

    suspend fun save(settings: Settings) = write {
        it[Keys.theme] = settings.themeMode.name
        it[Keys.accent] = settings.accent.name
        it[Keys.shape] = settings.keyShape.name
        it[Keys.spacing] = settings.keySpacing
        it[Keys.textScale] = settings.keyTextScale
        it[Keys.haptics] = settings.haptics
        it[Keys.angle] = settings.angleMode.name
        it[Keys.scientific] = settings.functionKeys
        it[Keys.systemKeyboard] = settings.systemKeyboard
        it[Keys.keypadCollapsed] = settings.keypadCollapsed
    }

    suspend fun updateHistory(change: (List<HistoryEntry>) -> List<HistoryEntry>) = write {
        val next = change(HistoryCodec.decode(it[Keys.history].orEmpty())).take(HISTORY_LIMIT)
        it[Keys.history] = HistoryCodec.encode(next)
    }

    private suspend fun write(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        try {
            context.dataStore.edit { change(it) }
        } catch (e: IOException) {
            // A full disk must not crash the calculator; the change is simply not saved.
            android.util.Log.w("AppStore", "Could not save", e)
        }
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val HISTORY_LIMIT = 500
    }
}
