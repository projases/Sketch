package com.pablo.sketch.data

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.edit
import com.pablo.sketch.model.StrokeData
import com.pablo.sketch.render.renderSketchBitmap
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

// SketchCache.kt stores a downscaled version of the sketch. Then the future widget, notifications, and viewer all read from this cache.
private const val PREFS_NAME = "sketch_cache"
private const val KEY_LAST_APPLIED = "last_applied_"
private const val MAX_EDGE_PX = 720

// Save file to filesDir
fun sketchFile(
    context: Context,
    documentId: String,
): File = File(context.filesDir, "sketch_$documentId.png")

// Get the last applied timestamp for a given documentId
fun lastAppliedAt(
    context: Context,
    documentId: String,
) = context
    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    .getLong(KEY_LAST_APPLIED + documentId, 0L)

// Check if the sketch should be applied based on the updatedAt timestamp
fun shouldApplySketch(
    context: Context,
    documentId: String,
    updatedAt: Long,
): Boolean {
    val lastApplied = lastAppliedAt(context, documentId)
    return updatedAt > lastApplied
}

// Get the cache size based on the scaled device's screen dimensions
private fun cacheSize(context: Context): Pair<Int, Int> {
    val metrics = context.resources.displayMetrics
    val scale = MAX_EDGE_PX.toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels)
    return (metrics.widthPixels * scale).roundToInt() to (metrics.heightPixels * scale).roundToInt()
}

// Save the sketch bitmap to a file and update the last applied timestamp
fun saveSketch(
    context: Context,
    documentId: String,
    strokes: List<StrokeData>,
    updatedAt: Long,
): File {
    val (width, height) = cacheSize(context)
    val bitmap = renderSketchBitmap(strokes, width, height)
    val file = sketchFile(context, documentId)
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    bitmap.recycle()
    context
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit { putLong(KEY_LAST_APPLIED + documentId, updatedAt) }
    return file
}
