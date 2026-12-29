package com.pablo.sketch.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.core.graphics.createBitmap
import com.pablo.sketch.model.StrokeData

const val SKETCH_BACKGROUND = 0xFF121212L

// Build a Path from a list of points
fun buildPath(points: List<Offset>): Path =
    Path().apply {
        if (points.isNotEmpty()) {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
    }

// Scale points from normalized coordinates (0..1) to actual pixel coordinates based on the given width and height.
fun scalePoints(
    points: List<Pair<Float, Float>>,
    width: Float,
    height: Float,
): List<Offset> = points.map { (nx, ny) -> Offset(nx * width, ny * height) }

fun renderSketchBitmap(
    strokes: List<StrokeData>,
    width: Int,
    height: Int,
    strokeScale: Float = 1f,
): Bitmap {
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    canvas.drawColor(SKETCH_BACKGROUND.toInt())

    val paint =
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    strokes.forEach { stroke ->
        // skip strokes with less than 2 points
        if (stroke.points.size < 2) return@forEach
        val scaledPoints = scalePoints(stroke.points, width.toFloat(), height.toFloat())
        val path = buildPath(scaledPoints).asAndroidPath()
        paint.color = stroke.color.toInt()
        paint.strokeWidth = stroke.width * strokeScale
        canvas.drawPath(path, paint)
    }

    return bitmap
}
