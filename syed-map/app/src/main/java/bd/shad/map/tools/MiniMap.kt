package bd.shad.map.tools

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.LinearLayout
import bd.shad.map.MapFiles
import bd.shad.map.route.LL
import bd.shad.map.route.distance
import com.shad.syed.core.*
import org.oscim.core.Tile
import org.oscim.tiling.source.mapfile.MapFile
import org.oscim.tiling.source.mapfile.MapFileTileSource
import kotlin.math.*

/**
 * A still picture of a part of the map with things drawn on it, for the pages of the tools. It reads roads, rivers and borders straight from the
 * map file on the phone (far out from the small one inside the app) and needs neither the map's process nor the internet.
 */
class MiniMap(c: Context, private val high: Int) : View(c) {
    /** a line over the map; [col] null = the accent colour */
    class Line(val points: List<LL>, val col: Int)
    class Pin(val at: LL, val col: Int, val icon: String = "", /** a round spot, not a pin */ val round: Boolean = false)
    class Word(val at: LL, val text: String, /** -1 left of the place, 1 right, 0 above */ val side: Int = 1)

    var lines: List<Line> = emptyList(); var pins: List<Pin> = emptyList(); var words: List<Word> = emptyList()
    /** a circle around a place, in metres */
    var ring: Pair<LL, Double>? = null
    /** his place */
    var me: LL? = null
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cx = 0.5; private var cy = 0.5; private var scale = 256.0 * 128   // world = 1.0; pixels per world
    private var fit: List<LL> = emptyList(); private var back: Bitmap? = null; private var no = 0; private var made = ""
    init { layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(c, high)); setLayerType(LAYER_TYPE_HARDWARE, null) }

    /** shows all of these places */
    fun show(points: List<LL>) { fit = points; if (width > 0) place() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { if (fit.isNotEmpty()) place() }

    private fun place() {
        val x = fit.map { mx(it.lon) }; val y = fit.map { my(it.lat) }; if (x.isEmpty()) return
        cx = (x.min() + x.max()) / 2; cy = (y.min() + y.max()) / 2
        val room = 46 * d; val w = max(40f, width - 2 * room); val h = max(40f, height - 2 * room)
        scale = min(w / max(1e-9, x.max() - x.min()), h / max(1e-9, y.max() - y.min())).coerceIn(256.0 * 64, 256.0 * 2.0.pow(15.5))
        val key = "$cx/$cy/$scale/$width/$height/${AppTheme.look?.id}"; if (key == made) { invalidate(); return }; made = key
        val n = ++no; val look = AppTheme.look!!
        val q = View0(cx, cy, scale, width, height)
        if (sync) back = draw(context, q, look, d) else bg { val b = draw(context, q, look, d); ui { if (n == no) { back = b; invalidate() } } }
        invalidate()
    }
    fun sx(q: LL) = ((mx(q.lon) - cx) * scale + width / 2).toFloat()
    fun sy(q: LL) = ((my(q.lat) - cy) * scale + height / 2).toFloat()

    override fun onDraw(c: Canvas) {
        val l = AppTheme.look ?: return; val box = RectF(0f, 0f, width.toFloat(), height.toFloat()); val clip = Path().apply { addRoundRect(box, 18 * d, 18 * d, Path.Direction.CW) }
        c.save(); c.clipPath(clip); val pal = Colors.of(l)
        back?.let { c.drawBitmap(it, 0f, 0f, null) } ?: c.drawColor(pal.land)
        ring?.let { (at, r) -> val k = (r / (40075016.7 * cos(Math.toRadians(at.lat))) * scale).toFloat().coerceAtLeast(10 * d); p.style = Paint.Style.FILL; p.color = Look.alpha(l.fill1, 60); c.drawCircle(sx(at), sy(at), k, p); p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = l.accent; c.drawCircle(sx(at), sy(at), k, p) }
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        val paths = lines.map { q -> path(q.points) to q.col }
        p.strokeWidth = 7.5f * d; p.color = pal.land; for ((a, _) in paths) c.drawPath(a, p)
        p.strokeWidth = 4.8f * d; for ((a, k) in paths) { p.color = k; c.drawPath(a, p) }
        p.style = Paint.Style.FILL
        for (q in pins) if (q.round) { val x = sx(q.at); val y = sy(q.at); val b = RectF(x - 15 * d, y - 15 * d, x + 15 * d, y + 15 * d); p.color = l.card1; p.setShadowLayer(3 * d, 0f, 1 * d, 0x66000000); c.drawOval(b, p); p.clearShadowLayer(); Soft.shine(c, b, 15 * d, l); Ico.draw(c, q.icon, x, y, 8 * d, q.col, 1.8f * d) } else pin(c, sx(q.at), sy(q.at), q.col)
        me?.let { val x = sx(it); val y = sy(it); p.color = Color.WHITE; p.setShadowLayer(3 * d, 0f, 1 * d, 0x66000000); c.drawCircle(x, y, 12 * d, p); p.clearShadowLayer(); p.color = l.fill1; c.drawCircle(x, y, 8.8f * d, p) }
        p.typeface = Soft.face("SemiBold"); p.textSize = 13 * d
        for (w in words) { val t = w.text; val m = p.measureText(t); var x = sx(w.at); var y = sy(w.at) + 4.5f * d; when (w.side) { 1 -> x += 17 * d; -1 -> x -= m + 17 * d; else -> { x -= m / 2; y -= 32 * d } }
            x = x.coerceIn(6 * d, max(6 * d, width - m - 6 * d)); y = y.coerceIn(16 * d, height - 8 * d); p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = pal.land; c.drawText(t, x, y, p); p.style = Paint.Style.FILL; p.color = pal.text; c.drawText(t, x, y, p) }
        c.restore()
    }
    private fun path(l: List<LL>): Path { val a = Path(); var x0 = 0f; var y0 = 0f; l.forEachIndexed { i, q -> val x = sx(q); val y = sy(q); if (i == 0) { a.moveTo(x, y); x0 = x; y0 = y } else if (abs(x - x0) + abs(y - y0) > 1.5f * d || i == l.size - 1) { a.lineTo(x, y); x0 = x; y0 = y } }; return a }
    private fun pin(c: Canvas, x: Float, y: Float, col: Int) { val s = Path().apply { moveTo(x, y); cubicTo(x - 2 * d, y - 7 * d, x - 11 * d, y - 12 * d, x - 11 * d, y - 21 * d); arcTo(x - 11 * d, y - 32 * d, x + 11 * d, y - 10 * d, 180f, 180f, false); cubicTo(x + 11 * d, y - 12 * d, x + 2 * d, y - 7 * d, x, y); close() }
        p.color = Color.WHITE; p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = 2.5f * d; p.setShadowLayer(2.5f * d, 0f, 1 * d, 0x66000000); c.drawPath(s, p); p.clearShadowLayer(); p.style = Paint.Style.FILL; p.color = col; c.drawPath(s, p); p.color = Color.WHITE; c.drawCircle(x, y - 21 * d, 4 * d, p) }

    private class View0(val cx: Double, val cy: Double, val scale: Double, val w: Int, val h: Int)
    class Colors(val land: Int, val water: Int, val motorway: Int, val trunk: Int, val primary: Int, val minor: Int, val border: Int, val district: Int, val rail: Int, val text: Int, val dim: Int) {
        companion object {
            private fun c(s: Long) = s.toInt()
            /** the colours of the big map (data/make_vtm_theme.py) */
            private val dark = Colors(c(0xFF12181B), c(0xFF0B2B3B), c(0xFF9A6231), c(0xFF87602F), c(0xFF6E5A34), c(0xFF3A4448), c(0xFFA8606E), c(0xFF55474F), c(0xFF6C6B7A), c(0xFFEDF1F2), c(0xFF9AA5AB))
            private val light = Colors(c(0xFFF7F5F0), c(0xFFB4DCEB), c(0xFFF2A35E), c(0xFFF6BC74), c(0xFFFBD793), c(0xFFDAD5CB), c(0xFFA35A68), c(0xFFB9A6B0), c(0xFF8C8896), c(0xFF2B2F33), c(0xFF5F666E))
            fun of(l: Look) = if (l.dark) dark else light
        }
    }

    companion object {
        /** the pictures of the tests are drawn at once */
        @Volatile var sync = false
        fun mx(lon: Double) = (lon + 180) / 360
        fun my(lat: Double): Double { val s = sin(Math.toRadians(lat)); return 0.5 - ln((1 + s) / (1 - s)) / (4 * PI) }

        private val lock = Any()
        /** Draws land, water, roads and names of towns. A few hundred milliseconds, never on the main thread. */
        private fun draw(ctx: Context, v: View0, l: Look, d: Float): Bitmap? = synchronized(lock) { try {
            val out = Bitmap.createBitmap(v.w, v.h, Bitmap.Config.ARGB_8888); val c = Canvas(out); val pal = Colors.of(l); c.drawColor(pal.land)
            val z = (ln(v.scale / 256 / d) / ln(2.0) + 0.35).roundToInt().coerceIn(6, 15)
            val whole = MapFiles.have(ctx)?.takeIf { it.parts == null }?.let { java.io.File(it.dir, "bd.map").path }
            // the small map has all that shows far out, and reads faster
            val path = (if (z >= 11) whole else null) ?: MapFiles.overview(ctx)?.path ?: return@synchronized out
            val src = MapFileTileSource(); if (!src.setMapFile(path)) return@synchronized out; src.setPreferredLanguage("en"); src.open()
            try {
                val n = 1 shl z; val x0 = ((v.cx - v.w / 2 / v.scale) * n).toInt(); val x1 = ((v.cx + v.w / 2 / v.scale) * n).toInt(); val y0 = ((v.cy - v.h / 2 / v.scale) * n).toInt(); val y1 = ((v.cy + v.h / 2 / v.scale) * n).toInt()
                val r = MapFile(src).readMapData(Tile(x0, y0, z.toByte()), Tile(x1, y1, z.toByte())) ?: return@synchronized out
                fun px(lon: Double) = ((mx(lon) - v.cx) * v.scale + v.w / 2).toFloat()
                fun py(lat: Double) = ((my(lat) - v.cy) * v.scale + v.h / 2).toFloat()
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
                class W(val a: Path, val rank: Int, val col: Int, val w: Float)
                val list = ArrayList<W>()
                for (w in r.ways) { val t = w.tags.associate { it.key to it.value }; val hi = t["highway"]
                    val k = when {
                        t["natural"] == "nosea" -> W(Path(), -2, pal.land, 0f); t["natural"] == "sea" -> W(Path(), -3, pal.water, 0f)
                        t["natural"] in WATER || t["waterway"] == "riverbank" || t["landuse"] in listOf("basin", "reservoir") -> W(Path(), 0, pal.water, 0f)
                        t["waterway"] in listOf("river", "canal") && z >= 9 -> W(Path(), 1, pal.water, 1.4f)
                        t["admin_level"] == "4" -> W(Path(), 2, pal.district, 1f); t["admin_level"] == "2" -> W(Path(), 3, pal.border, 1.6f)
                        t["railway"] == "rail" && z >= 9 -> W(Path(), 4, pal.rail, 1f)
                        hi in MINOR && z >= 13 -> W(Path(), 5, pal.minor, 1.2f); (hi == "tertiary" || hi == "secondary") && z >= 11 -> W(Path(), 6, pal.minor, 1.8f)
                        hi == "primary" -> W(Path(), 7, pal.primary, if (z >= 11) 2.6f else 1.6f); hi == "trunk" -> W(Path(), 8, pal.trunk, if (z >= 11) 3.2f else 2f); hi == "motorway" -> W(Path(), 9, pal.motorway, if (z >= 11) 3.8f else 2.6f)
                        else -> continue }
                    for (ring in w.geoPoints) ring.forEachIndexed { i, g -> if (i == 0) k.a.moveTo(px(g.longitude), py(g.latitude)) else k.a.lineTo(px(g.longitude), py(g.latitude)) }
                    if (k.w == 0f) k.a.fillType = Path.FillType.EVEN_ODD; list += k }
                for (w in list.sortedBy { it.rank }) { p.color = w.col; if (w.w == 0f) p.style = Paint.Style.FILL else { p.style = Paint.Style.STROKE; p.strokeWidth = w.w * d }; c.drawPath(w.a, p) }
                // names of towns, the big ones first, none over another
                val used = ArrayList<RectF>(); p.typeface = Soft.face("Medium"); p.textAlign = Paint.Align.CENTER
                val towns = r.pointOfInterests.mapNotNull { q -> val t = q.tags.associate { it.key to it.value }; val n0 = t["name:en"] ?: t["name"] ?: return@mapNotNull null; val rank = when (t["poi"]) { "city" -> 0; "town" -> 1; "area", "village" -> if (z >= 13) 2 else return@mapNotNull null; else -> return@mapNotNull null }; Triple(rank, n0, q.position) }.distinctBy { it.second }.sortedBy { it.first }
                for ((rank, name, at) in towns) { val x = px(at.longitude); val y = py(at.latitude); p.textSize = (if (rank == 0) 12.5f else 11f) * d; val m = p.measureText(name) / 2 + 6 * d; val b = RectF(x - m, y - 12 * d, x + m, y + 6 * d)
                    if (b.left < 4 * d || b.right > v.w - 4 * d || b.top < 4 * d || b.bottom > v.h - 4 * d || used.any { RectF.intersects(it, b) }) continue; used += b
                    p.style = Paint.Style.STROKE; p.strokeWidth = 3.5f * d; p.color = pal.land; c.drawText(name, x, y, p); p.style = Paint.Style.FILL; p.color = if (rank == 0) pal.text else pal.dim; c.drawText(name, x, y, p) }
            } finally { src.close() }
            out } catch (_: Throwable) { null } }
        private val WATER = listOf("water", "lake", "pond"); private val MINOR = listOf("residential", "unclassified", "living_street", "road")
        /** 30 points a side are enough around a circle or a far place */
        fun around(p: LL, metres: Double): List<LL> { val a = metres / 111000; val o = a / cos(Math.toRadians(p.lat)); return listOf(LL(p.lat - a, p.lon - o), LL(p.lat + a, p.lon + o)) }
        /** km/h as a colour: slow, middling, quick */
        fun speed(v: Float, l: Look) = if (v < 25) l.hot else if (v < 50) l.gold else l.ok
        /** a way in pieces of one colour each */
        fun coloured(p: List<Pt>, l: Look): List<Line> { if (p.size < 2) return emptyList(); val out = ArrayList<Line>(); var cur = arrayListOf(p[0].at); var col = 0
            // the speed over about 300 m, so a short stop does not paint a dot
            var j = 0; var dist = 0.0
            for (i in 1 until p.size) { dist += distance(p[i - 1].at, p[i].at); while (j < i - 1 && dist > 300) { dist -= distance(p[j].at, p[j + 1].at); j++ }
                val k = speed((dist / max(1, p[i].t - p[j].t) * 3.6).toFloat(), l); if (col == 0) col = k
                if (k != col) { out += Line(cur, col); cur = arrayListOf(p[i - 1].at); col = k }; cur += p[i].at }
            out += Line(cur, col); return out }
    }
}
