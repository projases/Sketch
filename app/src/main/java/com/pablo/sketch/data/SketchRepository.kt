package com.pablo.sketch.data

import com.google.firebase.Firebase
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.pablo.sketch.model.DEFAULT_STROKE_WIDTH
import com.pablo.sketch.model.StrokeData

private const val COLLECTION_NOTES = "notes"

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
        .collection(COLLECTION_NOTES)
        .document(documentId)
        .set(payload)
        .addOnSuccessListener { onSuccess() }
        .addOnFailureListener { e -> onFailure(e) }
}

fun listenForSketches(
    documentId: String,
    onNewSketch: (List<StrokeData>, Long) -> Unit,
): ListenerRegistration {
    val db = Firebase.firestore

    return db
        .collection(COLLECTION_NOTES)
        .document(documentId)
        .addSnapshotListener { snapshot, error ->
            // stop updating if there's an error or the document doesn't exist
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener

            // get the strokes data from the snapshot
            val strokesData = snapshot.get("strokes") as? List<*> ?: return@addSnapshotListener
            // get the updatedAt timestamp from the snapshot
            val updatedAt = snapshot.getLong("updatedAt") ?: return@addSnapshotListener

            // convert the strokes data to a list of StrokeData objects
            val strokes = strokesData.mapNotNull(::strokeFromFirestoreMap)
            onNewSketch(strokes, updatedAt)
        }
}

private fun StrokeData.toFirestoreMap(): Map<String, Any> =
    hashMapOf(
        "color" to color,
        "width" to width,
        "points" to points.map { (x, y) -> hashMapOf("x" to x, "y" to y) },
    )

private fun strokeFromFirestoreMap(entry: Any?): StrokeData? {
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
