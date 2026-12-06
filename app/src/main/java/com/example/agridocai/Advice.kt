package com.example.agridocai

import android.content.Context
import org.json.JSONObject

// One row of advice.json: names and care tips in English and Tamil.
data class AdviceEntry(
    val type: String,          // healthy / disease / pest / virus / nutrient
    val nameEn: String,
    val nameTa: String,
    val careEn: List<String>,
    val careTa: List<String>,
    val chemEn: String,
    val chemTa: String,
)

object AdviceRepo {
    fun load(context: Context): Map<String, AdviceEntry> {
        val text = context.assets.open("advice.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val out = mutableMapOf<String, AdviceEntry>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val o = root.getJSONObject(key)
            fun list(name: String): List<String> {
                val a = o.getJSONArray(name)
                return List(a.length()) { a.getString(it) }
            }
            out[key] = AdviceEntry(
                type = o.getString("type"),
                nameEn = o.getString("name_en"),
                nameTa = o.getString("name_ta"),
                careEn = list("care_en"),
                careTa = list("care_ta"),
                chemEn = o.optString("chem_en", ""),
                chemTa = o.optString("chem_ta", ""),
            )
        }
        return out
    }
}