package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// One thumbs-up / thumbs-down answer from the user.
data class FeedbackItem(
    val id: Long,            // same id as the History entry
    val cropId: String,
    val predicted: String,   // what the app said, e.g. "paddy__blast"
    val confidence: Float,
    val correct: Boolean,    // true = thumbs up
    val actual: String,      // the real problem the user chose ("" = not given)
)

// Saved on the phone only. The photo is copied so it stays even if History is cleared.
// "Share feedback data" makes one zip (feedback.json + photos) the user can send to the developer;
// those corrected photos are used to retrain the model in Day 11.
object FeedbackStore {
    private fun jsonFile(c: Context) = File(c.filesDir, "feedback.json")
    private fun photoDir(c: Context) = File(c.filesDir, "feedback_photos")

    @Synchronized
    fun load(c: Context): List<FeedbackItem> {
        val f = jsonFile(c)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                FeedbackItem(
                    id = o.getLong("id"),
                    cropId = o.getString("crop"),
                    predicted = o.getString("predicted"),
                    confidence = o.getDouble("conf").toFloat(),
                    correct = o.getBoolean("correct"),
                    actual = o.optString("actual", ""),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun get(c: Context, id: Long): FeedbackItem? = load(c).firstOrNull { it.id == id }

    fun count(c: Context): Int = load(c).size

    @Synchronized
    fun save(c: Context, item: FeedbackItem) {
        val src = HistoryStore.thumbFile(c, item.id)
        if (src.exists()) {
            photoDir(c).mkdirs()
            src.copyTo(File(photoDir(c), "${item.id}.jpg"), overwrite = true)
        }
        val all = load(c).filter { it.id != item.id } + item
        val arr = JSONArray()
        all.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("crop", it.cropId)
                    .put("predicted", it.predicted)
                    .put("conf", it.confidence.toDouble())
                    .put("correct", it.correct)
                    .put("actual", it.actual)
            )
        }
        jsonFile(c).writeText(arr.toString())
    }

    // Builds cache/images/agridoc_feedback.zip (that folder is already allowed by file_paths.xml)
    @Synchronized
    fun exportZip(c: Context): File? {
        if (!jsonFile(c).exists()) return null
        val dir = File(c.cacheDir, "images").apply { mkdirs() }
        val out = File(dir, "agridoc_feedback.zip")
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            z.putNextEntry(ZipEntry("feedback.json"))
            z.write(jsonFile(c).readBytes())
            z.closeEntry()
            photoDir(c).listFiles()?.forEach { p ->
                z.putNextEntry(ZipEntry("photos/${p.name}"))
                z.write(p.readBytes())
                z.closeEntry()
            }
        }
        return out
    }
}