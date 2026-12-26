package com.pablo.sketch

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Paint
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.google.firebase.Firebase
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke

const val DEFAULT_STROKE_WIDTH = 12f

data class StrokeData(
    val color: Long,
    val width: Float,
    val points: List<Pair<Float, Float>>, // Normalized 0f..1f
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NoteScreen()
        }
    }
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
    val myOutbox = "outbox"
    val myInbox = "outbox"

    DisposableEffect(myInbox) {
        val registration =
            listenForSketches(myInbox) { newStrokes ->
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
                .background(Color(0xFF121212)),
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
                                            width = 14f,
                                            points = normalized,
                                        )
                                }
                                currentPoints = emptyList()
                            },
                        )
                    },
        ) {
            // TODO: Extract common logic to functions

            // keep state of the current canvas
            strokes.forEach { stroke ->
                if (stroke.points.size > 1) {
                    // create a path from the normalized points for the current screen size

                    val path =
                        Path().apply {
                            moveTo(stroke.points.first().first * size.width, stroke.points.first().second * size.height)
                            stroke.points.drop(1).forEach { (nx, ny) ->
                                lineTo(nx * size.width, ny * size.height)
                            }
                        }
                    drawPath(
                        path = path,
                        color = Color(stroke.color),
                        // make it look like a pencil stroke with round caps and joins
                        style =
                            ComposeStroke(
                                width = stroke.width,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                    )
                }
            }

            // draw the current stroke if in progress
            if (currentPoints.size > 1) {
                val path =
                    Path().apply {
                        moveTo(currentPoints.first().x, currentPoints.first().y)
                        currentPoints.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                drawPath(
                    path = path,
                    color = activeColor,
                    style =
                        ComposeStroke(
                            width = 14f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                )
            }
        }

        // End TODO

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
            // Set the lockscreen wallpaper on current phone
            // TODO: change name to "Send sketch"
            Button(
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

fun uploadSketch(
    documentId: String,
    strokes: List<StrokeData>,
    onSuccess: () -> Unit,
    onFailure: (Exception) -> Unit,
) {
    val db = Firebase.firestore

    // Convert strokes to Firestore-friendly map.
    val payload =
        hashMapOf(
            "updatedAt" to System.currentTimeMillis(),
            "strokes" to
                strokes.map { stroke ->
                    hashMapOf(
                        "color" to stroke.color,
                        "width" to stroke.width,
                        "points" to
                            stroke.points.map { (x, y) ->
                                hashMapOf("x" to x, "y" to y)
                            },
                    )
                },
        )

    db
        .collection("notes")
        .document(documentId)
        .set(payload)
        .addOnSuccessListener { onSuccess() }
        .addOnFailureListener { e -> onFailure(e) }
}

fun listenForSketches(
    documentId: String,
    onNewSketch: (List<StrokeData>) -> Unit,
): ListenerRegistration {
    val db = Firebase.firestore

    return db
        .collection("notes")
        .document(documentId)
        .addSnapshotListener { snapshot, error ->
            // stop updating if there's an error or the document doesn't exist
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener

            // get the strokes data from the snapshot
            val strokesData = snapshot.get("strokes") as? List<*> ?: return@addSnapshotListener

            // convert the strokes data to a list of StrokeData objects
            val strokes =
                strokesData.mapNotNull { strokeMap ->
                    val map = strokeMap as? Map<*, *> ?: return@mapNotNull null

                    val color = (map["color"] as? Number)?.toLong() ?: return@mapNotNull null
                    val width = (map["width"] as? Number)?.toFloat() ?: DEFAULT_STROKE_WIDTH
                    val pointsData = map["points"] as? List<*> ?: return@mapNotNull null

                    val points =
                        pointsData.mapNotNull { pointItem ->
                            val point = pointItem as? Map<*, *> ?: return@mapNotNull null
                            val x = (point["x"] as? Number)?.toFloat() ?: return@mapNotNull null
                            val y = (point["y"] as? Number)?.toFloat() ?: return@mapNotNull null
                            Pair(x, y)
                        }

                    StrokeData(points = points, color = color, width = width)
                }
            onNewSketch(strokes)
        }
}

// TODO: change to send over Firebase to other phones and change name to "Send sketch"
fun setLockScreenWallpaper(
    context: Context,
    strokes: List<StrokeData>,
): Boolean {
    return try {
        // create a bitmap with the same dimensions as the screen
        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels

        val bitmap = createBitmap(width, height)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor("#121212".toColorInt())

        val paint =
            // create a paint object with anti-aliasing and round caps and joins for smooth strokes
            Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }

        strokes.forEach { stroke ->
            // skip strokes with less than 2 points
            if (stroke.points.size < 2) return@forEach
            paint.color = stroke.color.toInt()
            paint.strokeWidth = stroke.width

            val path = android.graphics.Path()
            val first = stroke.points.first()
            path.moveTo(first.first * width, first.second * height)
            stroke.points.drop(1).forEach { (nx, ny) ->
                path.lineTo(nx * width, ny * height)
            }
            canvas.drawPath(path, paint)
        }

        val wm = WallpaperManager.getInstance(context)
        wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}
