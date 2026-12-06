package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(
    val id: Long,            // also the time it was saved (milliseconds)
    val cropId: String,
    val label: String,       // e.g. "paddy__blast"
    val confidence: Float,
    val sure: Boolean,       // false = the app said "not sure"
)

// Saves results on the phone only (history.json + small photos in the app's private storage).
object HistoryStore {
    private const val MAX_ITEMS = 100

    private fun jsonFile(c: Context) = File(c.filesDir, "history.json")
    private fun thumbDir(c: Context) = File(c.filesDir, "thumbs")
    fun thumbFile(c: Context, id: Long) = File(thumbDir(c), "$id.jpg")

    @Synchronized
    fun load(c: Context): List<HistoryItem> {
        val f = jsonFile(c)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    id = o.getLong("id"),
                    cropId = o.getString("crop"),
                    label = o.getString("label"),
                    confidence = o.getDouble("conf").toFloat(),
                    sure = o.getBoolean("sure"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun add(c: Context, photo: Bitmap, cropId: String, label: String, confidence: Float, sure: Boolean): Long {
        val id = System.currentTimeMillis()

        // small copy of the photo
        thumbDir(c).mkdirs()
        val scale = 320f / maxOf(photo.width, photo.height)
        val thumb = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                photo,
                maxOf(1, (photo.width * scale).toInt()),
                maxOf(1, (photo.height * scale).toInt()),
                true
            )
        } else photo
        thumbFile(c, id).outputStream().use { thumb.compress(Bitmap.CompressFormat.JPEG, 85, it) }

        // newest first, keep the latest MAX_ITEMS
        val all = listOf(HistoryItem(id, cropId, label, confidence, sure)) + load(c)
        all.drop(MAX_ITEMS).forEach { thumbFile(c, it.id).delete() }
        write(c, all.take(MAX_ITEMS))
        return id
    }

    @Synchronized
    fun clear(c: Context) {
        jsonFile(c).delete()
        thumbDir(c).deleteRecursively()
    }

    private fun write(c: Context, items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("crop", it.cropId)
                    .put("label", it.label)
                    .put("conf", it.confidence.toDouble())
                    .put("sure", it.sure)
            )
        }
        jsonFile(c).writeText(arr.toString())
    }
}