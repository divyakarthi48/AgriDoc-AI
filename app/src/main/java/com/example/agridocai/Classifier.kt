package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Below this confidence the app says "not sure, retake the photo".
const val CONFIDENCE_THRESHOLD = 0.7f

data class Prediction(val label: String, val confidence: Float)

// cropMass = how much of the model's belief was on the crop the user selected.
// A low value means the photo probably is not that crop.
// cropMasses = the model's belief for EACH crop (adds up to about 1).
data class ClassifyResult(
    val top: List<Prediction>,
    val cropMass: Float,
    val cropMasses: Map<String, Float>,
) {
    // If the model is fairly sure the photo is a DIFFERENT crop than the one selected,
    // return that crop's id so the app can suggest switching. Otherwise null.
    fun suggestedCrop(selected: String?): String? {
        if (selected == null) return null
        val best = cropMasses.maxByOrNull { it.value } ?: return null
        val selectedMass = cropMasses[selected] ?: 0f
        return if (best.key != selected && best.value >= 0.5f &&
            best.value >= 3f * selectedMass && selectedMass < 0.5f
        ) best.key else null
    }
}

class Classifier(context: Context) {
    private val interpreter: Interpreter
    private val labels: List<String>
    private val size = 224

    init {
        val bytes = context.assets.open("plant_disease.tflite").use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()
        interpreter = Interpreter(model)


        val json = context.assets.open("labels.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(json)
        labels = List(arr.length()) { arr.getString(it) }
    }

    @Synchronized
    fun classify(bitmap: Bitmap, cropId: String?): ClassifyResult {
        // Same as training: squash to 224x224, raw 0-255 pixel values, RGB order.
        val scaled = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)

        val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
        for (p in pixels) {
            input.putFloat(((p shr 16) and 0xFF).toFloat())  // R
            input.putFloat(((p shr 8) and 0xFF).toFloat())   // G
            input.putFloat((p and 0xFF).toFloat())           // B
        }
        input.rewind()

        val output = Array(1) { FloatArray(labels.size) }
        interpreter.run(input, output)
        val probs = output[0]

        // Only compare classes of the selected crop, then rescale so they add up to 1.
        val idx = labels.indices.filter { cropId == null || labels[it].startsWith("${cropId}__") }
        val mass = idx.sumOf { probs[it].toDouble() }.toFloat()
        val top = idx.sortedByDescending { probs[it] }.take(3).map {
            Prediction(labels[it], if (mass > 0f) probs[it] / mass else 0f)
        }
        // Total belief per crop (crop name = the part of the label before "__")
        val masses = HashMap<String, Float>()
        for (i in labels.indices) {
            val crop = labels[i].substringBefore("__")
            masses[crop] = (masses[crop] ?: 0f) + probs[i]
        }

        return ClassifyResult(top, mass, masses)
    }
}