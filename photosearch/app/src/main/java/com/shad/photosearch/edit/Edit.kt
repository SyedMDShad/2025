package com.shad.photosearch

import android.graphics.*
import com.shad.syed.core.*

/** All settings of one edit. A copy of it is one step of undo. */
class Edit {
    val v = FloatArray(LAST); var filter = 0; var strength = 1f
    /** quarter turns, fine turn in degrees, mirrored */
    var turn = 0; var tilt = 0f; var flip = false
    /** the cut, as parts of the turned picture */
    val cut = RectF(0f, 0f, 1f, 1f)
    val marks = ArrayList<Ink>()
    /** eight colours, each with hue, saturation and light */
    val hsl = FloatArray(24)
    /** shadows, middle and highlights, each with hue (0 to 1), amount and light; then the balance between them */
    val grade = FloatArray(10)
    /** all, red, green, blue */
    val curve = Array(4) { Curve.line() }
    /** what is done to the person and to what is behind */
    val person = FloatArray(6)
    val heals = ArrayList<Heal>()
    /** a second picture that shines through */
    var over: String? = null; var mix = 0; var force = 0.5f
    /** the enhancer: which kind, how strong, and what stood there before it */
    var better = -1; var boost = 1f; var plain: FloatArray? = null
    fun copy() = Edit().also { System.arraycopy(v, 0, it.v, 0, v.size); it.filter = filter; it.strength = strength; it.turn = turn; it.tilt = tilt; it.flip = flip; it.cut.set(cut); it.marks += marks.map { m -> m.twin() }; hsl.copyInto(it.hsl); grade.copyInto(it.grade); person.copyInto(it.person); for (i in 0..3) it.curve[i] = curve[i].copyOf(); it.heals += heals; it.over = over; it.mix = mix; it.force = force; it.better = better; it.boost = boost; it.plain = plain }
    fun same(o: Edit) = v.contentEquals(o.v) && filter == o.filter && strength == o.strength && turn == o.turn && tilt == o.tilt && flip == o.flip && cut == o.cut && marks.size == o.marks.size && marks.indices.all { marks[it].same(o.marks[it]) } && hsl.contentEquals(o.hsl) && grade.contentEquals(o.grade) && person.contentEquals(o.person) && curve.indices.all { curve[it].contentEquals(o.curve[it]) } && heals == o.heals && over == o.over && mix == o.mix && force == o.force && better == o.better && boost == o.boost
    val curved get() = curve.any { !Curve.plain(it) }
    companion object { const val EXPOSURE = 0; const val BRILLIANCE = 1; const val HIGH = 2; const val SHADOW = 3; const val CONTRAST = 4; const val BRIGHT = 5; const val BLACK = 6; const val SAT = 7; const val VIB = 8; const val WARM = 9; const val TINT = 10; const val SHARP = 11; const val CLEAR = 12; const val SMOOTH = 13; const val VIGN = 14; const val GRAIN = 15; const val LAST = 16
        val NAMES = listOf("Exposure", "Brilliance", "Highlights", "Shadows", "Contrast", "Brightness", "Black point", "Saturation", "Vibrance", "Warmth", "Tint", "Sharpness", "Definition", "Noise", "Vignette", "Grain")
        val BETTER = listOf("Natural", "Strong", "Sharp", "Night")
        const val BLUR = 0; const val SKIN = 1; const val FACE = 2; const val BEHIND = 3; const val POP = 4; const val EDGE = 5
        val PERSON = listOf("Blur behind", "Smooth skin", "Light on the person", "Light behind", "Colour behind", "Edge")
        val BANDS = listOf("Red" to 0xFFFF453A, "Orange" to 0xFFFF9F0A, "Yellow" to 0xFFFFD60A, "Green" to 0xFF32D74B, "Aqua" to 0xFF40C8E0, "Blue" to 0xFF2F7BFF, "Purple" to 0xFF9B5CFF, "Pink" to 0xFFFF4FB0)
        val MIXES = listOf("Bright parts", "Lighter wins", "Dark parts", "Strong", "Half and half")
        /** these only go one way */
        val UP = setOf(SHARP, SMOOTH, GRAIN) }
}

/** one thing drawn on the picture; all measures are parts of the picture's width */
class Ink(val kind: Int, var col: Int, var size: Float, val pts: ArrayList<PointF> = ArrayList(), var text: String = "", var x: Float = 0.5f, var y: Float = 0.5f) { fun twin() = Ink(kind, col, size, ArrayList(pts), text, x, y)
    fun same(o: Ink) = kind == o.kind && col == o.col && size == o.size && text == o.text && x == o.x && y == o.y && pts.size == o.pts.size
    companion object { const val PEN = 0; const val MARKER = 1; const val BLUR = 2; const val TEXT = 3; const val ARROW = 4; const val BOX = 5; const val LINE = 6; const val RING = 7; /** a sticker of [Stamp], its name in text */ const val ART = 8 } }

class Look2(val name: String, val sat: Float = 1f, val con: Float = 0f, val warm: Float = 0f, val tint: Float = 0f, val fade: Float = 0f, val low: Int = 0x808080, val high: Int = 0x808080, val expo: Float = 0f)

val FILTERS = listOf(Look2("Original"), Look2("Vivid", 1.32f, 0.10f), Look2("Vivid warm", 1.28f, 0.10f, 0.16f), Look2("Vivid cool", 1.25f, 0.10f, -0.16f), Look2("Soft", 0.92f, -0.10f, 0.04f, 0f, 0.05f, 0x86808A, 0x8A8480), Look2("Golden", 1.08f, 0.04f, 0.24f, 0.02f, 0.03f, 0x80787A, 0x8E8674), Look2("Film", 0.88f, 0.05f, 0.06f, 0.02f, 0.09f, 0x74828C, 0x8E867A), Look2("Teal", 1.05f, 0.08f, 0f, 0f, 0.02f, 0x6A858E, 0x92847A), Look2("Rose", 1.02f, 0f, 0.05f, 0.12f, 0.04f, 0x867A86, 0x8E8084), Look2("Night", 0.85f, 0.12f, -0.2f, 0f, 0.02f, 0x707A92, 0x7E828C), Look2("Fade", 0.75f, -0.14f, 0.02f, 0f, 0.13f, 0x848484, 0x828080), Look2("Mono", 0f, 0.04f), Look2("Silver", 0f, -0.05f, 0f, 0f, 0.05f, 0x828282, 0x868686, 0.04f), Look2("Noir", 0f, 0.28f, 0f, 0f, 0f, 0x7A7A7A, 0x848484))
