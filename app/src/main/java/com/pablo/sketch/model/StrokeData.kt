package com.pablo.sketch.model

const val DEFAULT_STROKE_WIDTH = 12f

data class StrokeData(
    val color: Long,
    val width: Float,
    val points: List<Pair<Float, Float>>,
)
