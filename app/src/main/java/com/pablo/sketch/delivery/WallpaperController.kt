package com.pablo.sketch.delivery

import android.app.WallpaperManager
import android.content.Context
import com.pablo.sketch.model.StrokeData
import com.pablo.sketch.render.renderSketchBitmap

fun setLockScreenWallpaper(
    context: Context,
    strokes: List<StrokeData>,
): Boolean {
    return try {
        // create a bitmap with the same dimensions as the screen
        val metrics = context.resources.displayMetrics
        val bitmap = renderSketchBitmap(strokes, metrics.widthPixels, metrics.heightPixels)

        val wm = WallpaperManager.getInstance(context)
        wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}
