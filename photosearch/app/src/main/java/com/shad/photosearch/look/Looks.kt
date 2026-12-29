package com.shad.photosearch

import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Shader
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The one style, light or dark, and with glass under the finger if the owner wants it (the second one). All text colours were checked for contrast on every surface. */
object Looks {
    class Two(val dark: Look, val light: Look?)
    private val ALL = listOf(
        // raised and recessed surfaces, made after the pictures the owner gave (THEME.md); the second one turns to glass under the finger
        Two(Look("soft", "Soft", true, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0x1AFFFFFF, 0, 0xFFECEFF5.toInt(), 0xFF969EAF.toInt(), 0xFFFF8A58.toInt(), 0xFFFFB591.toInt(), 0xFFFF7033.toInt(), 0xFFFF7033.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CD69A.toInt(), 0xFFFFC266.toInt(), 0xFFFF8585.toInt(), 24, 99, 99, 0, 0xFF1B1E24.toInt(), false, 0xFFFF8A58.toInt(), 0xFF8FB4FF.toInt(), 0xFF7FD8C0.toInt(), 0xFFFFC266.toInt(), false, true, false),
            Look("soft", "Soft", false, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0x1F4A5878, 0, 0xFF24272F.toInt(), 0xFF687082.toInt(), 0xFFC84810.toInt(), 0xFF9A3A10.toInt(), 0xFFFF6A2B.toInt(), 0xFFFF6A2B.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B7A45.toInt(), 0xFF8A5200.toInt(), 0xFFB3261E.toInt(), 24, 99, 99, 0, 0xFFDDE2EC.toInt(), false, 0xFFC84810.toInt(), 0xFF2F62C4.toInt(), 0xFF1E7D6B.toInt(), 0xFF8A5A00.toInt(), false, true, false)),
        Two(Look("softglass", "Soft glass", true, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0xFF24272F.toInt(), 0, 0xFF2D313A.toInt(), 0xFF24272F.toInt(), 0x1AFFFFFF, 0, 0xFFECEFF5.toInt(), 0xFF969EAF.toInt(), 0xFFFF8A58.toInt(), 0xFFFFB591.toInt(), 0xFFFF7033.toInt(), 0xFFFF7033.toInt(), 0xFFFFFFFF.toInt(), 0xFF5CD69A.toInt(), 0xFFFFC266.toInt(), 0xFFFF8585.toInt(), 24, 99, 99, 0, 0xFF1B1E24.toInt(), false, 0xFFFF8A58.toInt(), 0xFF8FB4FF.toInt(), 0xFF7FD8C0.toInt(), 0xFFFFC266.toInt(), false, true, true),
            Look("softglass", "Soft glass", false, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0xFFE4E8F0.toInt(), 0, 0xFFEFF2F7.toInt(), 0xFFE4E8F0.toInt(), 0x1F4A5878, 0, 0xFF24272F.toInt(), 0xFF687082.toInt(), 0xFFC84810.toInt(), 0xFF9A3A10.toInt(), 0xFFFF6A2B.toInt(), 0xFFFF6A2B.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B7A45.toInt(), 0xFF8A5200.toInt(), 0xFFB3261E.toInt(), 24, 99, 99, 0, 0xFFDDE2EC.toInt(), false, 0xFFC84810.toInt(), 0xFF2F62C4.toInt(), 0xFF1E7D6B.toInt(), 0xFF8A5A00.toInt(), false, true, true)))
    val ids get() = ALL.map { it.dark.id }
    const val DARK = 0; const val LIGHT = 1; const val PHONE = 2
    var reopen = false
    fun id() = (Api.sp.getString("look_id", "soft") ?: "soft").takeIf { it in ids } ?: "soft"
    fun mode() = Api.sp.getInt("look_mode", LIGHT)
    /**
     * Soft, light and without glass, is what the app starts with. With 1.9 everybody comes here once, whatever was chosen before; every choice
     * after that stays. Since 2.1 there is only this style: whoever had another one comes here once, a light or dark Soft stays as it is. Before that (look_v 2), once, the order and the size of the pictures go back to newest first, by day. Since 2.4 three pictures stand in a row, once for everybody.
     */
    private fun tidy() { val sp = Api.sp; if (!sp.getBoolean("three", false)) sp.edit().putBoolean("three", true).remove("columns").apply(); val gone = sp.getString("look_id", null).let { it == null || it !in ids }; if (sp.getInt("look_v", 0) >= 4 && (!gone || !sp.contains("look_id"))) return; val e = sp.edit().putInt("look_v", 4).remove("look_id").remove("look_mode")
        if (sp.getInt("look_v", 0) < 2) e.remove("look_style").remove("look_before").remove("newest").remove("group").remove("columns").remove("at_size"); e.apply() }
    fun wantDark(ctx: Context) = when (mode()) { LIGHT -> false; PHONE -> ctx.applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_NO; DARK -> true; else -> false }
    var glass get() = id() == "softglass"; set(v) { Api.sp.edit().putString("look_id", if (v) "softglass" else "soft").apply() }
    fun of(ctx: Context, id: String, dark: Boolean): Look { val t = ALL.firstOrNull { it.dark.id == id } ?: ALL[0]; return if (dark) t.dark else t.light ?: t.dark }
    /** true when the style is now another one */
    fun apply(ctx: Context): Boolean { tidy(); Face.tidy(); val l = try { of(ctx, id(), wantDark(ctx)) } catch (_: Exception) { ALL[0].dark }; val same = AppTheme.look?.key == l.key; AppTheme.look = l; Ui.dark = l.dark; return !same }
}

/** a gradient at full strength: a paint keeps the see-through part of its last colour, and that would dim the gradient too */
fun Paint.wash(s: Shader) { color = 0xFF000000.toInt(); shader = s }
