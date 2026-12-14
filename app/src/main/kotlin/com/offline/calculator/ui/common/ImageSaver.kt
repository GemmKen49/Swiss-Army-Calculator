package com.offline.calculator.ui.common

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Saves a PNG to Pictures/Calculator. Adding your own pictures needs no permission. */
suspend fun saveImage(context: Context, image: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val safe = name.filter { it.isLetterOrDigit() || it in " -_" }.trim().ifEmpty { "Plot" }
    val details = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$safe ${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Calculator")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details) ?: return@withContext false
    val saved = runCatching {
        // A copy in ordinary memory, in case the picture was drawn on the graphics chip.
        val copy = image.copy(Bitmap.Config.ARGB_8888, false)
        resolver.openOutputStream(uri)?.use { copy.compress(Bitmap.CompressFormat.PNG, 100, it) } == true
    }.getOrDefault(false)
    if (saved) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } else {
        resolver.delete(uri, null, null)
    }
    saved
}
