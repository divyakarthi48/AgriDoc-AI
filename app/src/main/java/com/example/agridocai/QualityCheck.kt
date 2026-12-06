package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.graphics.Bitmap
import android.graphics.Color

// Simple photo checks. They only WARN the user; thresholds can be tuned from the
// "Photo check" numbers shown on the Result screen while testing.
const val BLUR_MIN = 40f          // below this the photo is probably blurry
const val DARK_MAX = 50f          // average brightness (0-255) below this = too dark
const val BRIGHT_MIN = 210f       // above this = washed out
const val NO_GREEN_MAX = 0.05f    // less than 5% green pixels = probably no leaf in the photo
const val SMALL_LEAF_MAX = 0.12f  // less than 12% = leaf too small in the frame
// Also "no leaf": little green AND little leaf colour overall (screens, posters, objects).
// Real leaf photos tested so far had 56-86% green; a colourful phone screen had 11%.
const val NO_LEAF_GREEN_MAX = 0.15f
const val NO_LEAF_LEAFCOLOUR_MAX = 0.25f

data class QualityReport(
    val sharpness: Float,     // variance of the Laplacian (higher = sharper)
    val brightness: Float,    // mean brightness 0-255
    val leafFraction: Float,  // share of green/yellow/brown pixels 0-1
    val greenFraction: Float, // share of clearly green pixels 0-1 (skin and eyes are not green)
) {
    val noLeaf get() = greenFraction < NO_GREEN_MAX ||
            (greenFraction < NO_LEAF_GREEN_MAX && leafFraction < NO_LEAF_LEAFCOLOUR_MAX)
    val smallLeaf get() = !noLeaf && leafFraction < SMALL_LEAF_MAX
    val blurry get() = sharpness < BLUR_MIN
    val tooDark get() = brightness < DARK_MAX
    val tooBright get() = brightness > BRIGHT_MIN
    val hasWarning get() = noLeaf || smallLeaf || blurry || tooDark || tooBright
}

object QualityCheck {
    fun analyse(src: Bitmap): QualityReport {
        // Work on a small copy so this is fast
        val scale = 256f / maxOf(src.width, src.height)
        val w = maxOf(3, (src.width * scale).toInt())
        val h = maxOf(3, (src.height * scale).toInt())
        val bmp = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val gray = FloatArray(w * h)
        val hsv = FloatArray(3)
        var sum = 0.0
        var leafSum = 0.0   // brightness of leaf-coloured pixels only
        var leaf = 0
        var green = 0
        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            gray[i] = y
            sum += y
            Color.RGBToHSV(r, g, b, hsv)
            // green, yellow-green and brown leaf tones
            if (hsv[0] in 20f..170f && hsv[1] > 0.2f && hsv[2] > 0.15f) {
                leaf++
                leafSum += y
            }
            // clearly green (yellow-green to green)
            if (hsv[0] in 60f..160f && hsv[1] > 0.25f && hsv[2] > 0.15f) green++
        }

        // Sharpness: variance of the Laplacian (edges). Blurry photos have few strong edges.
        var lapSum = 0.0
        var lapSq = 0.0
        var n = 0
        for (yy in 1 until h - 1) {
            for (xx in 1 until w - 1) {
                val i = yy * w + xx
                val lap = 4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]
                lapSum += lap
                lapSq += lap * lap
                n++
            }
        }
        val mean = lapSum / n
        val variance = (lapSq / n - mean * mean).toFloat()

        return QualityReport(
            sharpness = variance,
            // A leaf on a dark background is fine, so judge brightness on the leaf itself
            // when there is enough of it, otherwise on the whole photo.
            brightness = (if (leaf >= px.size * 0.03) leafSum / leaf else sum / px.size).toFloat(),
            leafFraction = leaf.toFloat() / px.size,
            greenFraction = green.toFloat() / px.size,
        )
    }
}