package com.pablo.sketch.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pablo.sketch.data.Pairing
import com.pablo.sketch.data.listenForSketches
import com.pablo.sketch.data.uploadSketch
import com.pablo.sketch.delivery.setLockScreenWallpaper
import com.pablo.sketch.model.DEFAULT_STROKE_WIDTH
import com.pablo.sketch.model.StrokeData
import com.pablo.sketch.render.SKETCH_BACKGROUND
import com.pablo.sketch.render.buildPath
import com.pablo.sketch.render.scalePoints
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke

private fun DrawScope.drawStroke(
    points: List<Offset>,
    color: Color,
    width: Float,
) {
    if (points.size <= 1) return
    val path = buildPath(points)
    drawPath(
        path = path,
        color = color,
        style =
            ComposeStroke(
                width = width,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
    )
}

@Composable
fun NoteScreen() {
    val context = LocalContext.current
    // keep track of the strokes and the current points being drawn.
    // strokes holds the completed strokes.
    var strokes by remember { mutableStateOf(listOf<StrokeData>()) }
    // currentPoints holds the points of the stroke currently being drawn.
    var currentPoints by remember { mutableStateOf(listOf<Offset>()) }
    val activeColor = Color.White

    var isMyPhone by remember { mutableStateOf(Pairing.isMyPhone(context)) }

    val myOutbox = Pairing.outbox(isMyPhone)
    val myInbox = Pairing.inbox(isMyPhone)

    DisposableEffect(myInbox) {
        val registration =
            listenForSketches(myInbox) { newStrokes, id ->
                if (newStrokes.isNotEmpty()) {
                    setLockScreenWallpaper(context, newStrokes)
                    Toast.makeText(context, "New sketch received!", Toast.LENGTH_SHORT).show()
                }
            }
        onDispose {
            registration.remove()
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(SKETCH_BACKGROUND)),
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            // start new currentPoints list from initial coordinate
                            onDragStart = { offset ->
                                currentPoints = listOf(offset)
                            },
                            // add new coordinates to currentPoints list as user drags
                            onDrag = { change, _ ->
                                // consume the touch event
                                change.consume()
                                currentPoints = currentPoints + change.position
                            },
                            // lift finger, add currentPoints
                            onDragEnd = {
                                // min two points to make a stroke
                                if (currentPoints.size > 1) {
                                    // normalize vector for different screen sizes
                                    val normalized =
                                        currentPoints.map {
                                            (it.x / size.width) to (it.y / size.height)
                                        }
                                    strokes = strokes +
                                        StrokeData(
                                            color = 0xFFFFFFFFL,
                                            width = DEFAULT_STROKE_WIDTH,
                                            points = normalized,
                                        )
                                }
                                currentPoints = emptyList()
                            },
                        )
                    },
        ) {
            // keep state of the current canvas
            strokes.forEach { stroke ->
                drawStroke(
                    points = scalePoints(stroke.points, size.width, size.height),
                    color = Color(stroke.color),
                    width = stroke.width,
                )
            }

            // draw the current stroke being drawn
            drawStroke(
                points = currentPoints,
                color = activeColor,
                width = DEFAULT_STROKE_WIDTH,
            )
        }
        TextButton(
            onClick = {
                val next = !isMyPhone
                isMyPhone = next
                Pairing.setMyPhone(context, next)
            },
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp, end = 16.dp),
        ) {
            Text(
                text = Pairing.buttonLabel(isMyPhone),
                color = Color.White.copy(alpha = 0.7f),
            )
        }

        // Buttons layout at the bottom of the screen
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp, start = 24.dp, end = 24.dp)
                    .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedButton(
                onClick = { strokes = emptyList() },
                modifier = Modifier.weight(1f),
            ) {
                Text("Clear", color = Color.White)
            }
            // Send button to upload the sketch to Firestore
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    // val ok = setLockScreenWallpaper(context, strokes)
                    // val msg = if (ok) "Lockscreen updated!" else "Failed to set wallpaper"
                    if (strokes.isNotEmpty()) {
                        uploadSketch(
                            documentId = myOutbox,
                            strokes = strokes,
                            onSuccess = {
                                Toast.makeText(context, "Sketch sent!", Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { e ->
                                Toast.makeText(context, "Failed to send sketch: ${e.message}", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                },
            ) {
                Text("Send")
            }
        }
    }
}
