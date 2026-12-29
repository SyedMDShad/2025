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
    val soft: Boolean = false, val lens: Boolean = false,
    /** Neon: flat surfaces with a bright line of [edge] around them and its light outside */
    val neon: Boolean = false, val edge: Int = 0,
    /** colours of kinds of things: icons, times on the road, words of the weather */
    val red: Int = accent, val blue: Int = accent, val green: Int = accent, val gold: Int = accent, val hot: Int = bad, val ok: Int = good, val stop: Int = bad) {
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

/**
 * The look of the whole app: one of three styles (Soft, Soft glass, Neon), and dark, light or like the phone.
 * The map and the tools run in two processes, and neither may open the settings file of the other. So the choice has a small file
 * of its own, written whole and renamed, and read again whenever a page comes to the front.
 */
object Style {
    const val SOFT = 0; const val GLASS = 1; const val NEON = 2
    const val DARK = 0; const val LIGHT = 1; const val PHONE = 2
    val STYLES = listOf("Soft", "Soft glass", "Neon"); val MODES = listOf("Dark", "Light", "Phone")
    var style = SOFT; private set
    var mode = DARK; private set
    private fun c(s: Long) = s.toInt()
    private fun soft(id: String, name: String, dark: Boolean, glass: Boolean) =
        if (dark) Look(id, name, true, c(0xFF21242B), c(0xFF21242B), 0, 0, 0, 0, c(0xFF2D313A), c(0xFF24272F), c(0x1AFFFFFF), 0, c(0xFFECEFF5), c(0xFF9BA3B4), c(0xFFFF8A58), c(0xFFFFB591), c(0xFFFF7033), c(0xFFFF7033), -1, c(0xFF5CD69A), c(0xFFFFC266), c(0xFFFF8585), 24, 99, 99, 0, c(0xFF1B1E24), false, c(0xFFFF7033), c(0xFFFF7033), c(0xFF7D4E38), c(0xFF7D4E38), false, true, glass,
            red = c(0xFFFF8A58), blue = c(0xFF8FB4FF), green = c(0xFF7FD8C0), gold = c(0xFFFFC266), hot = c(0xFFFF7868), ok = c(0xFF5CD69A), stop = c(0xFFB02622))
        else Look(id, name, false, c(0xFFE0E4ED), c(0xFFE0E4ED), 0, 0, 0, 0, c(0xFFEFF2F7), c(0xFFE4E8F0), c(0x1F4A5878), 0, c(0xFF24272F), c(0xFF5F6779), c(0xFFC04410), c(0xFF9A3A10), c(0xFFFF6A2B), c(0xFFFF6A2B), -1, c(0xFF1B7A45), c(0xFF8A5200), c(0xFFB3261E), 24, 99, 99, 0, c(0xFFDDE2EC), false, c(0xFFFF6A2B), c(0xFFFF6A2B), c(0xFFE7B298), c(0xFFE7B298), false, true, glass,
            red = c(0xFFC04410), blue = c(0xFF2F62C4), green = c(0xFF1E7D6B), gold = c(0xFF8A5A00), hot = c(0xFFC83222), ok = c(0xFF1B7A45), stop = c(0xFFB81C1C))
    private fun neon(id: String, name: String, dark: Boolean) =
        if (dark) Look(id, name, true, c(0xFF080518), c(0xFF080518), 0, 0, 0, 0, c(0xFF110D2A), c(0xFF0D0A20), c(0x3322D3EE), 0, c(0xFFF2FBFF), c(0xFFA7B3D6), c(0xFF22E6F5), c(0xFFFF6BE6), c(0xFFD946EF), c(0xFFD946EF), -1, c(0xFF5CFF9D), c(0xFFFFE45C), c(0xFFFF7A9C), 24, 99, 99, 0, c(0xFF1E193A), false, c(0xFFD946EF), c(0xFFD946EF), c(0xFF682880), c(0xFF682880), false, true, false, true, c(0xFF22D3EE),
            red = c(0xFFFF6BE6), blue = c(0xFF22E6F5), green = c(0xFF5CFF9D), gold = c(0xFFFFE45C), hot = c(0xFFFF7A9C), ok = c(0xFF5CFF9D), stop = c(0xFFBE185D))
        else Look(id, name, false, c(0xFFF3F6FF), c(0xFFF3F6FF), 0, 0, 0, 0, c(0xFFFFFFFF), c(0xFFFAFBFF), c(0x3300A8C4), 0, c(0xFF141030), c(0xFF545A7E), c(0xFF00748C), c(0xFFC026D3), c(0xFFC026D3), c(0xFFC026D3), -1, c(0xFF0A7A4E), c(0xFF925E00), c(0xFFC81E50), 24, 99, 99, 0, c(0xFFDEE4F6), false, c(0xFFC026D3), c(0xFFC026D3), c(0xFFE2A8EC), c(0xFFE2A8EC), false, true, false, true, c(0xFF00A8C4),
            red = c(0xFFC026D3), blue = c(0xFF00748C), green = c(0xFF0A7A4E), gold = c(0xFF925E00), hot = c(0xFFC81E50), ok = c(0xFF0A7A4E), stop = c(0xFFBE185D))
    val ALL = listOf(soft("softdark", "Soft Dark", true, false), soft("softlight", "Soft Light", false, false), soft("softdarkglass", "Soft glass Dark", true, true), soft("softlightglass", "Soft glass Light", false, true), neon("neondark", "Neon Dark", true), neon("neonlight", "Neon Light", false))
    fun of(style: Int, dark: Boolean) = ALL[style.coerceIn(0, 2) * 2 + if (dark) 0 else 1]
    private fun night() = android.content.res.Resources.getSystem().configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
    fun dark(phone: Boolean = night()) = when (mode) { LIGHT -> false; PHONE -> phone; else -> true }
    fun look(phone: Boolean = night()) = of(style, dark(phone))
    private fun file(c: android.content.Context) = java.io.File(c.filesDir, "look.json")
    /** reads the choice; true when it is another one than before */
    @Synchronized fun load(ctx: android.content.Context): Boolean {
        val s0 = style; val m0 = mode
        try { val o = org.json.JSONObject(file(ctx).readText()); style = o.getInt("style").coerceIn(0, 2); mode = o.getInt("mode").coerceIn(0, 2) }
        catch (_: Exception) { val (s, m) = before(ctx); style = s; mode = m; write(ctx) }
        return s0 != style || m0 != mode
    }
    @Synchronized fun set(ctx: android.content.Context, s: Int, m: Int) { style = s; mode = m; write(ctx) }
    private fun write(ctx: android.content.Context) { try { val t = java.io.File(ctx.filesDir, "look.${android.os.Process.myPid()}.tmp"); t.writeText("{\"style\":$style,\"mode\":$mode}"); t.renameTo(file(ctx)) } catch (_: Exception) { } }

    /** What was chosen in 1.3, when the map and the tools each had a setting: the same look, or the nearest one that is left. The files are only read as text. */
    private fun before(ctx: android.content.Context): Pair<Int, Int> {
        val dir = java.io.File(ctx.applicationInfo.dataDir ?: return SOFT to DARK, "shared_prefs")
        fun text(n: String) = try { java.io.File(dir, "$n.xml").readText() } catch (_: Exception) { "" }
        return old(text("settings"), text("mp"))
    }
    fun old(map: String, tools: String): Pair<Int, Int> {
        fun int(s: String, k: String) = Regex("<int name=\"$k\" value=\"(-?\\d+)\"").find(s)?.groupValues?.get(1)?.toIntOrNull()
        if ((int(map, "theme_v") ?: 0) >= 1) when (int(map, "theme")) {
            0 -> return SOFT to PHONE; 1, 4 -> return SOFT to LIGHT; 2, 3 -> return SOFT to DARK; 5 -> return GLASS to DARK; 6 -> return GLASS to LIGHT }
        if ((int(tools, "st_theme_v") ?: 0) >= 1) return when (Regex("<string name=\"st_theme\">(\\w+)<").find(tools)?.groupValues?.get(1)) {
            "softlight", "coral", "sky", "lilac", "honey" -> SOFT to LIGHT; "softdarkglass" -> GLASS to DARK; "softlightglass" -> GLASS to LIGHT; else -> SOFT to DARK }
        return SOFT to DARK
    }
}
