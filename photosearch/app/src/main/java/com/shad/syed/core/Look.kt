package com.shad.syed.core

/**
 * One complete style of an app: every colour, corner and surface that a page, a chart or a widget uses.
 * An app that sets AppTheme.look gets all of it from here; an app that does not keeps its own fixed look.
 */
class Look(val id: String, val name: String, val dark: Boolean,
    val bg1: Int, val bg2: Int, val g1: Int, val g2: Int, val g3: Int, val glow: Int,
    val card1: Int, val card2: Int, val stroke: Int, val sw: Int, val text: Int, val muted: Int, val accent: Int, val accent2: Int,
    val fill1: Int, val fill2: Int, val onFill: Int, val good: Int, val warn: Int, val bad: Int,
    val radius: Int, val chip: Int, val btn: Int, val shadow: Int, val track: Int, val serif: Boolean,
    /** chart colours: mobile, Wi-Fi, computer, hotspot */
    val c1: Int, val c2: Int, val c3: Int, val c4: Int, val blur: Boolean,
    /** raised and recessed surfaces (Soft.kt); [lens]: a control turns to glass under the finger (Lens.kt) */
    val soft: Boolean = false, val lens: Boolean = false) {
    companion object {
        /** [top] laid over [under], as one solid colour */
        fun over(top: Int, under: Int): Int {
            val a = (top ushr 24) / 255f
            fun mix(s: Int): Int { val t = (top shr s) and 255; val u = (under shr s) and 255; return (t * a + u * (1f - a)).toInt() }
            return (255 shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }
        fun alpha(c: Int, a: Int) = (a shl 24) or (c and 0xFFFFFF)
    }
    val key get() = "$id-$dark-$accent-$bg1"
    /** the card colour without anything shining through */
    val solid get() = over(card1, bg1)
}
