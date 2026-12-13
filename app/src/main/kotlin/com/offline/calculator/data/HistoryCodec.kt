package com.offline.calculator.data

data class HistoryEntry(val expression: String, val result: String, val time: Long)

/** One entry per line, fields separated by tabs, with escaping so any text survives. */
object HistoryCodec {
    fun encode(entries: List<HistoryEntry>): String =
        entries.joinToString("\n") { "${it.time}\t${escape(it.expression)}\t${escape(it.result)}" }

    /** Damaged lines are skipped so one bad entry never loses the rest. */
    fun decode(text: String): List<HistoryEntry> = text.split('\n').mapNotNull { line ->
        val parts = line.split('\t')
        val time = parts.firstOrNull()?.toLongOrNull()
        if (parts.size != 3 || time == null) null else HistoryEntry(unescape(parts[1]), unescape(parts[2]), time)
    }

    private fun escape(value: String) =
        value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(value: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < value.length) {
            if (value[i] == '\\' && i + 1 < value.length) {
                out.append(when (value[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> value[i + 1] })
                i += 2
            } else {
                out.append(value[i])
                i++
            }
        }
        return out.toString()
    }
}
