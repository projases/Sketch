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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.google.firebase.Firebase
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke

const val DEFAULT_STROKE_WIDTH = 12f
private const val DOC_FOR_ME = "to_pablo"
private const val DOC_FOR_HER = "to_lucie"

private const val LABEL_ME = "This is Pablo's phone"
private const val LABEL_HER = "This is Lucie's phone"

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

    val prefs = remember { context.getSharedPreferences("sketch_prefs", Context.MODE_PRIVATE) }
    var isMyPhone by remember { mutableStateOf(prefs.getBoolean("is_my_phone", true)) }

    val myOutbox = if (isMyPhone) DOC_FOR_HER else DOC_FOR_ME
    val myInbox = if (isMyPhone) DOC_FOR_ME else DOC_FOR_HER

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
                prefs.edit { putBoolean("is_my_phone", next) }
            },
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp, end = 16.dp),
        ) {
            Text(
                text = if (isMyPhone) "$LABEL_ME → Sends to her" else "$LABEL_HER → Sends to Pablo",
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
            // Sets the lockscreen wallpaper on current phone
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

fun buildPath(points: List<Offset>): Path =
    Path().apply {
        if (points.isNotEmpty()) {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
    }

fun scalePoints(
    points: List<Pair<Float, Float>>,
    width: Float,
    height: Float,
): List<Offset> = points.map { (nx, ny) -> Offset(nx * width, ny * height) }

// ///////////  Messaging and Firebase logic //////////////////////////////////////////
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
                strokes.map { it.toFirestoreMap() },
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
            val strokes = strokesData.mapNotNull(::strokeFromFirestoreMap)
            onNewSketch(strokes)
        }
}
// ///////////////////////////////////////////////////////////

// ////// Serialization logic////////////////////////////////////
fun StrokeData.toFirestoreMap(): Map<String, Any> =
    hashMapOf(
        "color" to color,
        "width" to width,
        "points" to points.map { (x, y) -> hashMapOf("x" to x, "y" to y) },
    )

fun strokeFromFirestoreMap(entry: Any?): StrokeData? {
    val strokeMap = entry as? Map<*, *> ?: return null
    val color = (strokeMap["color"] as? Number)?.toLong() ?: return null
    val width = (strokeMap["width"] as? Number)?.toFloat() ?: DEFAULT_STROKE_WIDTH
    val pointsData = strokeMap["points"] as? List<*> ?: return null

    val points =
        pointsData.mapNotNull { pointItem ->
            val point = pointItem as? Map<*, *> ?: return@mapNotNull null
            val x = (point["x"] as? Number)?.toFloat() ?: return@mapNotNull null
            val y = (point["y"] as? Number)?.toFloat() ?: return@mapNotNull null
            Pair(x, y)
        }

    return StrokeData(points = points, color = color, width = width)
}
// ///////////////////////////////////////////////////////////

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
            val scaledPoints = scalePoints(stroke.points, width.toFloat(), height.toFloat())
            val path = buildPath(scaledPoints).asAndroidPath()
            paint.color = stroke.color.toInt()
            paint.strokeWidth = stroke.width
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
