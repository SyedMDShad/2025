package com.shad.photosearch

import android.graphics.*
import com.google.mlkit.vision.face.Face
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min

/** What is painted on a face. A colour of 0 is none; the liner: 0 none, 1 thin, 2 full, 3 with a wing, 4 bold. */
data class Make(val lip: Int = 0, val blush: Int = 0, val shadow: Int = 0, val liner: Int = 0, val glit: Boolean = false, val force: Float = 0.75f, val name: String = "", val own: Boolean = true) {
    val none get() = force <= 0f || lip == 0 && blush == 0 && shadow == 0 && liner == 0 && !glit
    fun json(): JSONObject = JSONObject().put("n", name).put("l", lip).put("b", blush).put("s", shadow).put("i", liner).put("g", glit).put("f", force.toDouble())
    companion object { fun of(o: JSONObject, own: Boolean = true) = Make(o.optInt("l"), o.optInt("b"), o.optInt("s"), o.optInt("i"), o.optBoolean("g"), o.optDouble("f", 0.75).toFloat(), o.optString("n"), own)
        fun read(t: String, own: Boolean): List<Make> { val a = JSONArray(t); return (0 until a.length()).map { of(a.getJSONObject(it), own) } }
        private fun c(k: Int) = k or (0xFF shl 24)
        val LIPS = listOf("Rose" to c(0xCE4868), "Coral" to c(0xF46252), "Red" to c(0xBA1828), "Peach" to c(0xE88066), "Pink" to c(0xEC7892), "Berry" to c(0x9A2A50), "Plum" to c(0x7A284E), "Mauve" to c(0xB0687C), "Brick" to c(0xA43E30), "Cocoa" to c(0x8A4A3C), "Cherry" to c(0xD01E44), "Sand" to c(0xC48A76))
        val CHEEKS = listOf("Rose" to c(0xEE7C92), "Peach" to c(0xFAA07E), "Coral" to c(0xFC8E74), "Pink" to c(0xFC96AC), "Berry" to c(0xCC5A80), "Apricot" to c(0xF4B084), "Brick" to c(0xCC6A58), "Lilac" to c(0xD898C8))
        val EYES = listOf("Gold" to c(0xD6A646), "Bronze" to c(0x92603C), "Rose" to c(0xD68898), "Copper" to c(0xC06A3C), "Plum" to c(0x825280), "Grey" to c(0x4A3E48), "Blue" to c(0x4E78B8), "Green" to c(0x4C8A6A), "Peach" to c(0xECA484), "Champagne" to c(0xE8D0A4))
        val LINERS = listOf("None", "Thin", "Full", "Wing", "Bold") } }

/** Everything the owner chose for the face and the picture. */
class Style(var look: String = "", var strength: Float = 0.8f, val beauty: FloatArray = FloatArray(TOOLS.size), var make: Make = Make(), var sticker: String = "") {
    fun copy() = Style(look, strength, beauty.copyOf(), make, sticker)
    val pretty get() = beauty.any { it != 0f }
    /** nothing is changed but, perhaps, a sticker on top */
    val plainPicture get() = look.isEmpty() && !pretty && make.none
    val plain get() = plainPicture && sticker.isEmpty()
    val shaped get() = TOOLS.indices.any { TOOLS[it].shape && beauty[it] != 0f }
    /** the exact lines of a face are needed */
    val fine get() = !make.none || sticker.isNotEmpty() || beauty.indices.any { it > CLEAR && beauty[it] != 0f }
    val faces get() = pretty || fine
    fun json(): JSONObject = JSONObject().put("k", look).put("s", strength.toDouble()).put("b", JSONArray().also { a -> for (x in beauty) a.put(x.toDouble()) }).put("m", make.json())
    class Tool(val group: String, val name: String, val icon: String, val shape: Boolean = false, /** the slider goes both ways */ val both: Boolean = false)
    companion object { const val SMOOTH = 0; const val BRIGHTEN = 1; const val SPOTS = 2; const val PORES = 3; const val CLEAR = 4; const val SLIM = 5; const val SMALLER = 6; const val CHEEK = 7; const val JAW = 8; const val CHIN = 9; const val FORE = 10; const val BIGGER = 11; const val UNDER = 12; const val WHITES = 13; const val NARROW = 14; const val LINES = 15; const val TEETH = 16; const val LIPS = 17
        val TOOLS = listOf(Tool("Skin", "Smooth", "skin"), Tool("Skin", "Brighten", "bright"), Tool("Skin", "Spots", "marks"), Tool("Skin", "Pores", "pore"), Tool("Skin", "Clear", "clear"),
            Tool("Face", "Slim", "fslim", true), Tool("Face", "Smaller", "fsmall", true), Tool("Face", "Cheekbones", "cheek", true), Tool("Face", "Jaw", "jaw", true), Tool("Face", "Chin", "chin", true, true), Tool("Face", "Forehead", "fore", true, true),
            Tool("Eyes", "Bigger", "lash", true), Tool("Eyes", "Under eyes", "bags"), Tool("Eyes", "Clear eyes", "brow"),
            Tool("Nose and mouth", "Narrow", "nose", true), Tool("Nose and mouth", "Smile lines", "smile"), Tool("Nose and mouth", "Whiten teeth", "teeth"), Tool("Nose and mouth", "Lip shape", "lips", true, true))
        fun of(t: String?): Style = try { val o = JSONObject(t ?: "{}"); Style(o.optString("k"), o.optDouble("s", 0.8).toFloat().coerceIn(0f, 1f), make = o.optJSONObject("m")?.let { Make.of(it) } ?: Make()).apply { o.optJSONArray("b")?.let { a -> for (i in 0 until min(a.length(), beauty.size)) beauty[i] = a.getDouble(i).toFloat().coerceIn(-1f, 1f) } } } catch (_: Exception) { Style() } } }
