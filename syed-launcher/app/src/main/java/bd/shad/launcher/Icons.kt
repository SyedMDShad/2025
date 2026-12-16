package bd.shad.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

const val STYLE_GLASS = 0
const val STYLE_FROSTED = 1
const val STYLE_CLEAN = 2
const val STYLE_ORIGINAL = 3
val IconStyleNames = listOf("Glass", "Frosted", "Clean", "Original")

/**
 * Draws every app icon the same way: the real icon is cut into a smooth squircle and, for the Glass and
 * Frosted styles, gets a glass shine and a light edge. Results are cached in memory.
 */
class IconEngine(private val ctx: Context) {
    private val size = 176
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    /** Bumped when the icon style or pack changes. */
    var generation by mutableIntStateOf(0); private set
    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(4)
    private var pack: IconPack? = null
    private var packName: String = ""

    fun invalidate() { cache.evictAll(); generation++ }

    fun keyFor(app: AppInfo): String = "${app.key}|${L.prefs.iconStyle}|${L.prefs.iconPack}|${L.apps.version}"
    fun cached(app: AppInfo): ImageBitmap? = cache.get(keyFor(app))

    suspend fun load(app: AppInfo): ImageBitmap? = withContext(io) {
        val k = keyFor(app)
        cache.get(k)?.let { return@withContext it }
        val bmp = runCatching { renderApp(app) }.onFailure { Log.w(TAG, "icon failed ${app.key}", it) }.getOrNull() ?: return@withContext null
        val img = bmp.asImageBitmap()
        cache.put(k, img)
        img
    }

    private fun currentPack(): IconPack? {
        val want = L.prefs.iconPack
        if (want.isBlank()) return null
        synchronized(this) {
            if (packName != want) { pack = IconPacks.load(ctx, want); packName = want }
            return pack
        }
    }

    private fun renderApp(app: AppInfo): Bitmap? {
        val style = L.prefs.iconStyle
        currentPack()?.drawableFor(app.component)?.let { d ->
            return badge(drawPlain(d), app)
        }
        val info = L.apps.infos[app.key] ?: return null
        val d = info.getIcon(ctx.resources.displayMetrics.densityDpi.coerceAtLeast(480)) ?: return null
        return badge(render(d, style), app)
    }

    private fun badge(b: Bitmap, app: AppInfo): Bitmap {
        if (!app.isWork) return b
        val d = ctx.packageManager.getUserBadgedIcon(BitmapDrawable(ctx.resources, b), app.user)
        return drawPlain(d)
    }

    private fun drawPlain(d: Drawable): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        d.setBounds(0, 0, size, size); d.draw(c)
        return b
    }

    fun render(d: Drawable, style: Int): Bitmap {
        if (style == STYLE_ORIGINAL) return drawPlain(d)
        val s = size.toFloat()
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val inset = s * 0.015f
        val path = squirclePath(s, inset)
        c.save(); c.clipPath(path)
        val adaptive = d as? AdaptiveIconDrawable
        val big = (s * 0.25f).toInt()
        if (style == STYLE_FROSTED) {
            // Translucent frosted tile: the wallpaper shows through, like real glass.
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, s, s, android.graphics.Color.argb(150, 255, 255, 255), android.graphics.Color.argb(70, 235, 232, 245), Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, s, s, p)
            val mono = if (Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
            if (mono != null) {
                mono.mutate().colorFilter = PorterDuffColorFilter(android.graphics.Color.WHITE, PorterDuff.Mode.SRC_IN)
                mono.setBounds(-big, -big, size + big, size + big); mono.draw(c)
            } else if (adaptive != null && adaptive.foreground != null) {
                adaptive.foreground.setBounds(-big, -big, size + big, size + big); adaptive.foreground.draw(c)
            } else {
                val m = (s * 0.18f).toInt(); d.setBounds(m, m, size - m, size - m); d.draw(c)
            }
        } else if (adaptive != null) {
            adaptive.background?.let { it.setBounds(-big, -big, size + big, size + big); it.draw(c) }
            adaptive.foreground?.let { it.setBounds(-big, -big, size + big, size + big); it.draw(c) }
        } else {
            // Old-style icon: put it on a soft tile in its own main colour.
            val col = mainColor(d)
            val light = ColorUtils.blendARGB(col, android.graphics.Color.WHITE, 0.55f)
            val dark = ColorUtils.blendARGB(col, android.graphics.Color.WHITE, 0.25f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, s, light, dark, Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, s, s, p)
            val m = (s * 0.14f).toInt(); d.setBounds(m, m, size - m, size - m); d.draw(c)
        }
        if (style == STYLE_GLASS || style == STYLE_FROSTED) {
            val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, s * 0.5f, android.graphics.Color.argb(if (style == STYLE_GLASS) 105 else 80, 255, 255, 255),
                    android.graphics.Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
            }
            c.drawOval(RectF(-s * 0.3f, -s * 0.66f, s * 1.3f, s * 0.44f), shine)
            val shade = Paint().apply {
                shader = LinearGradient(0f, s * 0.55f, 0f, s, android.graphics.Color.argb(0, 0, 0, 0), android.graphics.Color.argb(38, 0, 0, 0), Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, s, s, shade)
        }
        c.restore()
        if (style == STYLE_GLASS || style == STYLE_FROSTED) {
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE; strokeWidth = s * 0.024f
                shader = LinearGradient(0f, 0f, 0f, s, android.graphics.Color.argb(190, 255, 255, 255), android.graphics.Color.argb(45, 255, 255, 255), Shader.TileMode.CLAMP)
            }
            c.drawPath(squirclePath(s, inset + s * 0.012f), edge)
        }
        return b
    }

    private fun mainColor(d: Drawable): Int {
        val small = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val c = Canvas(small); d.setBounds(0, 0, 16, 16); d.draw(c)
        var r = 0L; var g = 0L; var bl = 0L; var n = 0L
        for (x in 0 until 16) for (y in 0 until 16) {
            val p = small.getPixel(x, y)
            if (android.graphics.Color.alpha(p) < 160) continue
            r += android.graphics.Color.red(p); g += android.graphics.Color.green(p); bl += android.graphics.Color.blue(p); n++
        }
        if (n == 0L) return android.graphics.Color.rgb(200, 204, 212)
        return android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    fun drawableBitmap(d: Drawable, px: Int = 96): ImageBitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); d.setBounds(0, 0, px, px); d.draw(c)
        return b.asImageBitmap()
    }

    companion object {
        fun squirclePath(s: Float, inset: Float): Path {
            val p = Path()
            val r = s / 2f - inset; val cx = s / 2f
            val n = 5.0
            for (i in 0 until 120) {
                val t = i * 2 * Math.PI / 120
                val co = cos(t); val si = sin(t)
                val x = cx + r * (sign(co) * abs(co).pow(2.0 / n)).toFloat()
                val y = cx + r * (sign(si) * abs(si).pow(2.0 / n)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            return p
        }
    }
}

/** Shows an app's icon in the chosen style (loads in the background, cached afterwards). */
@Composable
fun AppIcon(app: AppInfo, size: Dp, modifier: Modifier = Modifier) {
    val eng = L.icons
    val key = eng.keyFor(app) + "|" + eng.generation
    var img by remember(key) { mutableStateOf(eng.cached(app)) }
    if (img == null) LaunchedEffect(key) { img = eng.load(app) }
    val i = img
    if (i != null) Image(i, app.label, modifier.size(size))
    else Box(modifier.size(size).clip(Squircle).background(Glass.homeFill).border(androidx.compose.ui.unit.Dp.Hairline, Glass.homeEdge, Squircle))
}

data class IconPackInfo(val pkg: String, val label: String)

class IconPack(private val pkg: String, private val res: Resources, private val map: Map<String, String>, private val byPkg: Map<String, String>) {
    private val density = res.displayMetrics.densityDpi
    fun drawableFor(c: ComponentName): Drawable? {
        val name = map[c.flattenToString()] ?: byPkg[c.packageName] ?: return null
        val id = res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } ?: res.getIdentifier(name, "mipmap", pkg)
        if (id == 0) return null
        return runCatching { ResourcesCompat.getDrawableForDensity(res, id, density.coerceAtLeast(480), null) }.getOrNull()
    }
    val count get() = map.size
}

/** Third-party icon packs (the kind made for Nova, ADW, Apex and other launchers). */
object IconPacks {
    private val actions = listOf(
        "org.adw.launcher.THEMES", "com.gau.go.launcherex.theme", "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME", "com.anddoes.launcher.THEME", "org.adw.ActivityStarter.THEMES"
    )

    fun installed(ctx: Context): List<IconPackInfo> {
        val pm = ctx.packageManager
        val seen = LinkedHashMap<String, IconPackInfo>()
        for (a in actions) {
            val list = runCatching { pm.queryIntentActivities(Intent(a), 0) }.getOrDefault(emptyList())
            for (r in list) {
                val p = r.activityInfo?.packageName ?: continue
                if (p !in seen) seen[p] = IconPackInfo(p, runCatching { r.loadLabel(pm).toString() }.getOrDefault(p))
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    fun load(ctx: Context, pkg: String): IconPack? = runCatching {
        val res = ctx.packageManager.getResourcesForApplication(pkg)
        val map = HashMap<String, String>(); val byPkg = HashMap<String, String>()
        val id = res.getIdentifier("appfilter", "xml", pkg)
        val parser: XmlPullParser = if (id != 0) res.getXml(id) else {
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "UTF-8") }
        }
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && parser.name == "item") {
                val comp = parser.getAttributeValue(null, "component") ?: ""
                val draw = parser.getAttributeValue(null, "drawable") ?: ""
                val inner = comp.substringAfter("{", "").substringBefore("}", "")
                val cn = ComponentName.unflattenFromString(inner)
                if (cn != null && draw.isNotBlank()) {
                    map[cn.flattenToString()] = draw
                    if (cn.packageName !in byPkg) byPkg[cn.packageName] = draw
                }
            }
            ev = parser.next()
        }
        IconPack(pkg, res, map, byPkg)
    }.onFailure { Log.w(TAG, "icon pack $pkg failed", it) }.getOrNull()
}
