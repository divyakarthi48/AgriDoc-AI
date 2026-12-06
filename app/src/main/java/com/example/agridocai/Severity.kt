package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.graphics.Bitmap
import android.graphics.Color

// Rough disease severity: what share of the leaf area has a "diseased" colour
// (yellow, orange, brown, rust-red) compared with healthy green.
// This is an estimate from colour only. It works best for one leaf on a plain background.
// Background plants in the photo also count as "leaf", which dilutes the percentage,
// so the limits are low. Tuned on a few test photos; adjust after more testing.
const val SEVERITY_MILD_MAX = 0.05f      // below 5% affected = mild
const val SEVERITY_MODERATE_MAX = 0.20f  // 5-20% = moderate, above = severe

object Severity {
    // Returns the affected share of the leaf (0..1), or null if there is too little leaf to judge.
    fun estimate(src: Bitmap): Float? {
        val scale = 256f / maxOf(src.width, src.height)
        val w = maxOf(2, (src.width * scale).toInt())
        val h = maxOf(2, (src.height * scale).toInt())
        val bmp = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val hsv = FloatArray(3)
        var healthy = 0
        var diseased = 0
        for (p in px) {
            Color.RGBToHSV((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF, hsv)
            val hue = hsv[0]; val sat = hsv[1]; val v = hsv[2]
            if (sat >= 0.25f && v >= 0.15f && hue in 62f..165f) {
                healthy++                                             // green
            } else if (sat >= 0.25f && v >= 0.15f && hue in 10f..58f) {
                diseased++                                            // rust, orange, yellow, brown
            } else if (sat >= 0.12f && v >= 0.08f && v < 0.75f && (hue >= 330f || hue < 58f)) {
                diseased++                                            // dark brown / black-red spot cores and dead tissue
            }
        }
        val leaf = healthy + diseased
        if (leaf < px.size * 0.05) return null
        return diseased.toFloat() / leaf
    }
}