package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Below this confidence the app says "not sure, retake the photo".
const val CONFIDENCE_THRESHOLD = 0.7f

// Calibration found on the validation set (Day 11, model v3). It makes the confidence numbers
// more honest: p^(1/T), then re-normalised (same as softmax(logits / T)).
const val TEMPERATURE = 1.2f           // used when two models are averaged (ensemble)
const val TEMPERATURE_SINGLE = 1.35f   // used if only the first model file is present

// false = use only plant_disease.tflite (model v3). true = also average with plant_disease_b.tflite (v2).
// Needs plant_disease_b.tflite in assets when true.
const val USE_ENSEMBLE = false

// If the model puts at least this much belief on its "not a leaf" class, we say so.
const val NON_LEAF_MASS = 0.5f

data class Prediction(val label: String, val confidence: Float)

// cropMass = how much of the model's belief was on the crop the user selected.
// A low value means the photo probably is not that crop.
// cropMasses = the model's belief for EACH crop (the "none" class is not counted here).
// noneMass = the model's belief that this is not a leaf of any supported crop.
data class ClassifyResult(
    val top: List<Prediction>,
    val cropMass: Float,
    val cropMasses: Map<String, Float>,
    val noneMass: Float,
) {
    val looksLikeNonLeaf: Boolean get() = noneMass >= NON_LEAF_MASS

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
    // second model (optional): its answer is averaged with the first one
    private val interpreterB: Interpreter?
    private val labels: List<String>
    private val size = 224

    private fun loadInterpreter(context: Context, name: String): Interpreter {
        val bytes = context.assets.open(name).use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()
        return Interpreter(model)
    }

    init {
        interpreter = loadInterpreter(context, "plant_disease.tflite")
        interpreterB = if (USE_ENSEMBLE) {
            runCatching { loadInterpreter(context, "plant_disease_b.tflite") }.getOrNull()
        } else null


        val json = context.assets.open("labels.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(json)
        labels = List(arr.length()) { arr.getString(it) }
    }

    // Shrinks a big photo in halves (like averaging pixels), so thin details such as small
    // leaf spots are kept instead of turning into noise. One rough big step gives different answers.
    private fun smoothResize(src: Bitmap, target: Int): Bitmap {
        var bmp = src
        while (bmp.width >= target * 2 && bmp.height >= target * 2) {
            bmp = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        }
        return Bitmap.createScaledBitmap(bmp, target, target, true)
    }

    @Synchronized
    fun classify(bitmap: Bitmap, cropId: String?): ClassifyResult {
        // Same as training: squash to 224x224, raw 0-255 pixel values, RGB order.
        val scaled = smoothResize(bitmap, size)
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)

        val input = ByteBuffer.allocateDirect(4 * size * size * 3).order(ByteOrder.nativeOrder())
        for (p in pixels) {
            input.putFloat(((p shr 16) and 0xFF).toFloat())  // R
            input.putFloat(((p shr 8) and 0xFF).toFloat())   // G
            input.putFloat((p and 0xFF).toFloat())           // B
        }
        input.rewind()

        val outA = Array(1) { FloatArray(labels.size) }
        interpreter.run(input, outA)
        val raw = FloatArray(labels.size) { outA[0][it] }
        val second = interpreterB
        if (second != null) {
            // average the two models' probabilities
            input.rewind()
            val outB = Array(1) { FloatArray(labels.size) }
            second.run(input, outB)
            for (i in raw.indices) raw[i] = (outA[0][i] + outB[0][i]) / 2f
        }
        val temp = if (second != null) TEMPERATURE else TEMPERATURE_SINGLE

        // Calibration: p^(1/T), then re-normalise so everything adds up to 1 again.
        val soft = DoubleArray(raw.size) { Math.pow(raw[it].coerceAtLeast(1e-9f).toDouble(), 1.0 / temp) }
        val softSum = soft.sum()
        val probs = FloatArray(raw.size) { (soft[it] / softSum).toFloat() }

        // Only compare classes of the selected crop (never the "none" class), then rescale to add up to 1.
        val idx = labels.indices.filter {
            !labels[it].startsWith("none__") && (cropId == null || labels[it].startsWith("${cropId}__"))
        }
        val mass = idx.sumOf { probs[it].toDouble() }.toFloat()
        val top = idx.sortedByDescending { probs[it] }.take(3).map {
            Prediction(labels[it], if (mass > 0f) probs[it] / mass else 0f)
        }
        // Total belief per crop (crop name = the part of the label before "__")
        val masses = HashMap<String, Float>()
        var noneMass = 0f
        for (i in labels.indices) {
            val crop = labels[i].substringBefore("__")
            if (crop == "none") {
                noneMass += probs[i]
            } else {
                masses[crop] = (masses[crop] ?: 0f) + probs[i]
            }
        }

        return ClassifyResult(top, mass, masses, noneMass)
    }
}