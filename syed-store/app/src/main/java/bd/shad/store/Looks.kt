package bd.shad.store

import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * One complete style of an app: every colour, corner and surface that a page, a chart or a widget uses.
 */
class Look(val id: String, val name: String, val dark: Boolean,
    val bg1: Int, val bg2: Int, val g1: Int, val g2: Int, val g3: Int, val glow: Int,
    val card1: Int, val card2: Int, val stroke: Int, val sw: Int, val text: Int, val muted: Int, val accent: Int, val accent2: Int,
    val fill1: Int, val fill2: Int, val onFill: Int, val good: Int, val warn: Int, val bad: Int,
    val radius: Int, val chip: Int, val btn: Int, val shadow: Int, val track: Int, val serif: Boolean,
    /** chart colours: mobile, Wi-Fi, computer, hotspot */
    val c1: Int, val c2: Int, val c3: Int, val c4: Int, val blur: Boolean) {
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

/** The styles a person can choose from, each with its own surface, corners and colours. All text colours were checked for contrast on every surface. */
object Looks {
    class Two(val dark: Look, val light: Look?)
    private val ALL = listOf(
        Two(Look("pastel", "Pastel", true, 0xFF101711.toInt(), 0xFF101711.toInt(), 0xFF101711.toInt(), 0xFF101711.toInt(), 0xFF101711.toInt(), 0, 0xFF1C261D.toInt(), 0xFF1C261D.toInt(), 0x001C261D, 0, 0xFFF6F7F2.toInt(), 0xFFA9B8A6.toInt(), 0xFFA6E37F.toInt(), 0xFF8EC2FF.toInt(), 0xFFC9EFA4.toInt(), 0xFFC9EFA4.toInt(), 0xFF14241B.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 30, 99, 24, 0, 0xFF2F3B30.toInt(), false, 0xFFA6E37F.toInt(), 0xFF8EC2FF.toInt(), 0xFFC7B0FF.toInt(), 0xFFFFAC8A.toInt(), false),
            Look("pastel", "Pastel", false, 0xFFFBF7EE.toInt(), 0xFFFBF7EE.toInt(), 0xFFFBF7EE.toInt(), 0xFFFBF7EE.toInt(), 0xFFFBF7EE.toInt(), 0, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF, 0, 0xFF14241B.toInt(), 0xFF5A6A5F.toInt(), 0xFF1F6B3A.toInt(), 0xFF1D5FC4.toInt(), 0xFF1C3A28.toInt(), 0xFF1C3A28.toInt(), 0xFFFFFFFF.toInt(), 0xFF15803D.toInt(), 0xFFA15C07.toInt(), 0xFFC62828.toInt(), 30, 99, 24, 0, 0xFFEBE6D8.toInt(), false, 0xFF2F7D46.toInt(), 0xFF1D5FC4.toInt(), 0xFF6A3FC0.toInt(), 0xFFC2491D.toInt(), false)),
        Two(Look("chalk", "Chalk", true, 0xFF0C0C0D.toInt(), 0xFF0C0C0D.toInt(), 0xFF0C0C0D.toInt(), 0xFF0C0C0D.toInt(), 0xFF0C0C0D.toInt(), 0, 0xFF1A1A1C.toInt(), 0xFF1A1A1C.toInt(), 0x001A1A1C, 0, 0xFFF7F7F8.toInt(), 0xFFA6A6AD.toInt(), 0xFFF7F7F8.toInt(), 0xFFB9B9C1.toInt(), 0xFFF7F7F8.toInt(), 0xFFF7F7F8.toInt(), 0xFF111113.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 26, 99, 22, 0, 0xFF2C2C30.toInt(), false, 0xFF4ADE80.toInt(), 0xFF6AA9FF.toInt(), 0xFFB39BFF.toInt(), 0xFFFFC24D.toInt(), false),
            Look("chalk", "Chalk", false, 0xFFF1F1F3.toInt(), 0xFFF1F1F3.toInt(), 0xFFF1F1F3.toInt(), 0xFFF1F1F3.toInt(), 0xFFF1F1F3.toInt(), 0, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF, 0, 0xFF111113.toInt(), 0xFF66666E.toInt(), 0xFF111113.toInt(), 0xFF4C4C54.toInt(), 0xFF111113.toInt(), 0xFF111113.toInt(), 0xFFFFFFFF.toInt(), 0xFF15803D.toInt(), 0xFFA15C07.toInt(), 0xFFC62828.toInt(), 26, 99, 22, 2, 0xFFE9E9EC.toInt(), false, 0xFF16A34A.toInt(), 0xFF2F7DF0.toInt(), 0xFF7C5CE0.toInt(), 0xFFB87503.toInt(), false)),
        Two(Look("glass", "Glass", true, 0xFF0B1226.toInt(), 0xFF1B1030.toInt(), 0xFF3B82F6.toInt(), 0xFFEC4899.toInt(), 0xFF14B8A6.toInt(), 144, 0x6B1B2446, 0x5C171B38, 0x66FFFFFF, 1, 0xFFFFFFFF.toInt(), 0xFFDFE4F3.toInt(), 0xFFA8DDFF.toInt(), 0xFFFFC4E2.toInt(), 0xFF2F6FD6.toInt(), 0xFF7A55D8.toInt(), 0xFFFFFFFF.toInt(), 0xFF8AF0AE.toInt(), 0xFFFFD978.toInt(), 0xFFFFB9B9.toInt(), 32, 99, 22, 0, 0x33FFFFFF, false, 0xFF8FD3FF.toInt(), 0xFFFFB3DA.toInt(), 0xFF7CF0D8.toInt(), 0xFFFFD08A.toInt(), true),
            Look("glass", "Glass", false, 0xFFDCEBFF.toInt(), 0xFFFCE4F3.toInt(), 0xFF60A5FA.toInt(), 0xFFF9A8D4.toInt(), 0xFF5EEAD4.toInt(), 128, 0xC7FFFFFF.toInt(), 0x8FFFFFFF.toInt(), 0xE6FFFFFF.toInt(), 1, 0xFF0F1B33.toInt(), 0xFF3F4C68.toInt(), 0xFF0F5DB8.toInt(), 0xFFA8246E.toInt(), 0xFF2467CC.toInt(), 0xFF7A4FD0.toInt(), 0xFFFFFFFF.toInt(), 0xFF0B6B31.toInt(), 0xFF7F4600.toInt(), 0xFFA81E1E.toInt(), 32, 99, 22, 0, 0x16000000, false, 0xFF1F6FD1.toInt(), 0xFFC2417F.toInt(), 0xFF0B8273.toInt(), 0xFFA85A00.toInt(), true)),
        Two(Look("midnight", "Midnight", true, 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0, 0xFF0D0D10.toInt(), 0xFF0D0D10.toInt(), 0xFF24242B.toInt(), 1, 0xFFF5F5F7.toInt(), 0xFF9A9AA6.toInt(), 0xFF8AB4FF.toInt(), 0xFFC5C5D0.toInt(), 0xFF2E62C9.toInt(), 0xFF2E62C9.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 20, 99, 14, 0, 0xFF22222A.toInt(), false, 0xFF8AB4FF.toInt(), 0xFFC084FC.toInt(), 0xFF5EEAD4.toInt(), 0xFFFFB454.toInt(), false),
            null),
        Two(Look("emerald", "Emerald", true, 0xFF04140E.toInt(), 0xFF08241A.toInt(), 0xFF10B981.toInt(), 0xFF065F46.toInt(), 0xFF34D399.toInt(), 52, 0xFF0D2B20.toInt(), 0xFF0A2219.toInt(), 0xFF1C4A38.toInt(), 1, 0xFFECFDF5.toInt(), 0xFF94BFAC.toInt(), 0xFF4FE0A6.toInt(), 0xFFD4E89A.toInt(), 0xFF0A7A55.toInt(), 0xFF0A7A55.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 18, 12, 12, 0, 0xFF1F4A3A.toInt(), false, 0xFF4FE0A6.toInt(), 0xFFD4E89A.toInt(), 0xFF7DD3FC.toInt(), 0xFFFFB454.toInt(), false),
            Look("emerald", "Emerald", false, 0xFFF2FBF6.toInt(), 0xFFE0F5EA.toInt(), 0xFF6EE7B7.toInt(), 0xFFA7F3D0.toInt(), 0xFFBEF264.toInt(), 48, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFCBE8DA.toInt(), 1, 0xFF06281C.toInt(), 0xFF48695B.toInt(), 0xFF047857.toInt(), 0xFF4D6A0C.toInt(), 0xFF0A7A55.toInt(), 0xFF0A7A55.toInt(), 0xFFFFFFFF.toInt(), 0xFF15803D.toInt(), 0xFFA15C07.toInt(), 0xFFC62828.toInt(), 18, 12, 12, 3, 0x16000000, false, 0xFF059669.toInt(), 0xFF65A30D.toInt(), 0xFF0284C7.toInt(), 0xFFB45309.toInt(), false)),
        Two(Look("neon", "Neon", true, 0xFF05030F.toInt(), 0xFF0A0620.toInt(), 0xFFD946EF.toInt(), 0xFF06B6D4.toInt(), 0xFF7C3AED.toInt(), 60, 0xCC0D0A22.toInt(), 0xCC0A0818.toInt(), 0x9922D3EE.toInt(), 2, 0xFFF2FBFF.toInt(), 0xFFA7B3D6.toInt(), 0xFF22E6F5.toInt(), 0xFFFF6BE6.toInt(), 0xFFA21CAF.toInt(), 0xFF6D28D9.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CFF9D.toInt(), 0xFFFFE45C.toInt(), 0xFFFF7A9C.toInt(), 14, 10, 10, 0, 0xFF2B2550.toInt(), false, 0xFF22E6F5.toInt(), 0xFFFF6BE6.toInt(), 0xFF5CFF9D.toInt(), 0xFFFFE45C.toInt(), false),
            null),
        Two(Look("rose", "Rose", true, 0xFF1D1016.toInt(), 0xFF2A1520.toInt(), 0xFFFB7185.toInt(), 0xFFF9A8D4.toInt(), 0xFFC084FC.toInt(), 48, 0xFF3A1F2B.toInt(), 0xFF331B26.toInt(), 0xFF4D2A3A.toInt(), 1, 0xFFFFF1F5.toInt(), 0xFFD3A9B9.toInt(), 0xFFFF9DB8.toInt(), 0xFFE3C2F5.toInt(), 0xFFC22E5C.toInt(), 0xFFC22E5C.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFF9A8A.toInt(), 34, 99, 28, 0, 0xFF54303F.toInt(), false, 0xFFFF9DB8.toInt(), 0xFFD8B4FE.toInt(), 0xFFFDC98D.toInt(), 0xFF9BE0D0.toInt(), false),
            Look("rose", "Rose", false, 0xFFFFF5F8.toInt(), 0xFFFFE8EF.toInt(), 0xFFFDA4AF.toInt(), 0xFFFBCFE8.toInt(), 0xFFE9D5FF.toInt(), 68, 0xFFFFFFFF.toInt(), 0xFFFFFBFC.toInt(), 0xFFFBD5E0.toInt(), 1, 0xFF3D1524.toInt(), 0xFF7C5263.toInt(), 0xFFBE1F55.toInt(), 0xFF7E3BA8.toInt(), 0xFFC22E5C.toInt(), 0xFFC22E5C.toInt(), 0xFFFFFFFF.toInt(), 0xFF15803D.toInt(), 0xFFA15C07.toInt(), 0xFFC62828.toInt(), 34, 99, 28, 3, 0x16000000, false, 0xFFE0427A.toInt(), 0xFF9B5DD0.toInt(), 0xFFC2701A.toInt(), 0xFF1E8573.toInt(), false)),
        Two(Look("auto", "Auto", true, 0xFF101318.toInt(), 0xFF101318.toInt(), 0xFF101318.toInt(), 0xFF101318.toInt(), 0xFF101318.toInt(), 0, 0xFF1D2024.toInt(), 0xFF1D2024.toInt(), 0x001D2024, 0, 0xFFE3E2E9.toInt(), 0xFFC0C4CE.toInt(), 0xFFA8C8FF.toInt(), 0xFFD9BDE3.toInt(), 0xFFA8C8FF.toInt(), 0xFFA8C8FF.toInt(), 0xFF08305F.toInt(), 0xFF4ADE80.toInt(), 0xFFFBBF24.toInt(), 0xFFFB7A7A.toInt(), 24, 99, 20, 0, 0xFF3A3F47.toInt(), false, 0xFFA8C8FF.toInt(), 0xFFD9BDE3.toInt(), 0xFFBDC7DC.toInt(), 0xFFFFB454.toInt(), false),
            Look("auto", "Auto", false, 0xFFF9F9FF.toInt(), 0xFFF9F9FF.toInt(), 0xFFF9F9FF.toInt(), 0xFFF9F9FF.toInt(), 0xFFF9F9FF.toInt(), 0, 0xFFECEDF6.toInt(), 0xFFECEDF6.toInt(), 0x00ECEDF6, 0, 0xFF191C20.toInt(), 0xFF44474E.toInt(), 0xFF345E94.toInt(), 0xFF6D5677.toInt(), 0xFF345E94.toInt(), 0xFF345E94.toInt(), 0xFFFFFFFF.toInt(), 0xFF0B6B31.toInt(), 0xFF8A4B00.toInt(), 0xFFC62828.toInt(), 24, 99, 20, 0, 0xFFD3D7E1.toInt(), false, 0xFF345E94.toInt(), 0xFF8A6A96.toInt(), 0xFF5F6F8C.toInt(), 0xFFB45309.toInt(), false)))
    val start get() = ALL[0].light ?: ALL[0].dark
    val ids get() = ALL.map { it.dark.id }
    fun onlyDark(id: String) = ALL.first { it.dark.id == id }.light == null
    fun of(ctx: Context, id: String, dark: Boolean): Look { val t = ALL.firstOrNull { it.dark.id == id } ?: ALL[0]; val l = if (dark) t.dark else t.light ?: t.dark; return if (id == "auto" && Build.VERSION.SDK_INT >= 31) wall(ctx, l) else l }
    /** the colours that Android makes from the wallpaper */
    @RequiresApi(31) private fun wall(c: Context, l: Look): Look { fun g(i: Int) = c.getColor(i)
        return if (l.dark) Look(l.id, l.name, true, g(android.R.color.system_neutral1_900), g(android.R.color.system_neutral1_900), 0, 0, 0, 0, g(android.R.color.system_neutral1_800), g(android.R.color.system_neutral1_800), 0, 0, g(android.R.color.system_neutral1_50), g(android.R.color.system_neutral2_200), g(android.R.color.system_accent1_200), g(android.R.color.system_accent3_200),
            g(android.R.color.system_accent1_200), g(android.R.color.system_accent1_200), g(android.R.color.system_accent1_800), l.good, l.warn, l.bad, l.radius, l.chip, l.btn, 0, g(android.R.color.system_neutral2_700), false, g(android.R.color.system_accent1_200), g(android.R.color.system_accent3_200), g(android.R.color.system_accent2_400), l.c4, false)
        else Look(l.id, l.name, false, g(android.R.color.system_neutral1_10), g(android.R.color.system_neutral1_10), 0, 0, 0, 0, g(android.R.color.system_neutral1_50), g(android.R.color.system_neutral1_50), 0, 0, g(android.R.color.system_neutral1_900), g(android.R.color.system_neutral2_700), g(android.R.color.system_accent1_600), g(android.R.color.system_accent3_600),
            g(android.R.color.system_accent1_600), g(android.R.color.system_accent1_600), Color.WHITE, l.good, l.warn, l.bad, l.radius, l.chip, l.btn, 0, g(android.R.color.system_neutral2_200), false, g(android.R.color.system_accent1_600), g(android.R.color.system_accent3_500), g(android.R.color.system_accent2_500), l.c4, false) }
}

/** the three page layouts */
object Style {
    const val DASH = 2; const val BENTO = 3; const val PASTEL = 4   // 0 and 1 were two older layouts
    val LIST = listOf(PASTEL, BENTO, DASH)
    fun name(i: Int) = when (i) { PASTEL -> "Pastel"; BENTO -> "Bento"; else -> "Dashboard" }
    fun about(i: Int) = when (i) { PASTEL -> "Soft colours, round bars and drawings"; BENTO -> "Clean tiles with moving numbers"; else -> "Quiet tiles with every number" }
}

/** the pastel box colours, five of them, any index is fine */
object Blocks {
    private val BLOCKS_L = intArrayOf(0xFFC9EFA4.toInt(), 0xFFC3DEFC.toInt(), 0xFFFFCDB8.toInt(), 0xFFFBE2A8.toInt(), 0xFFE0D3FB.toInt())
    private val DEEP_L = intArrayOf(0xFF2F7D46.toInt(), 0xFF1D5FC4.toInt(), 0xFFC2491D.toInt(), 0xFF93650A.toInt(), 0xFF6A3FC0.toInt())
    private val BLOCKS_D = intArrayOf(0xFF26401F.toInt(), 0xFF1B3553.toInt(), 0xFF552C1E.toInt(), 0xFF4A3A14.toInt(), 0xFF39295C.toInt())
    private val DEEP_D = intArrayOf(0xFFA6E37F.toInt(), 0xFF8EC2FF.toInt(), 0xFFFFAC8A.toInt(), 0xFFF7CE6A.toInt(), 0xFFC7B0FF.toInt())
    fun fill(i: Int, dark: Boolean): Int = (if (dark) BLOCKS_D else BLOCKS_L).let { it[Math.floorMod(i, it.size)] }
    fun deep(i: Int, dark: Boolean): Int = (if (dark) DEEP_D else DEEP_L).let { it[Math.floorMod(i, it.size)] }
}
