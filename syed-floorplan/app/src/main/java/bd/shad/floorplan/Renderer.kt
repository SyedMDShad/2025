package bd.shad.floorplan

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Turns plan inches into screen pixels: screen = inches * scale + offset. */
data class ViewT(val scale: Float = 2f, val ox: Float = 0f, val oy: Float = 0f) {
    fun x(v: Double): Float = (v * scale + ox).toFloat()
    fun y(v: Double): Float = (v * scale + oy).toFloat()
    fun len(v: Double): Float = (v * scale).toFloat()
    fun wx(s: Float): Double = ((s - ox) / scale).toDouble()
    fun wy(s: Float): Double = ((s - oy) / scale).toDouble()

    companion object {
        const val MIN_SCALE = 0.08f
        const val MAX_SCALE = 60f

        /** Fits the whole drawing in a box of w × h pixels with some room around it. */
        fun fit(b: Bounds?, w: Float, h: Float, padPx: Float): ViewT {
            if (w <= 0 || h <= 0) return ViewT()
            if (b == null) {
                val s = ((w - 2 * padPx) / 360f).coerceIn(MIN_SCALE, MAX_SCALE)
                return ViewT(s, padPx, padPx + 40f)
            }
            val bw = max(b.w, 24.0); val bh = max(b.h, 24.0)
            val s = min((w - 2 * padPx) / bw, (h - 2 * padPx) / bh).toFloat().coerceIn(MIN_SCALE, MAX_SCALE)
            val cx = (b.minX + b.maxX) / 2; val cy = (b.minY + b.maxY) / 2
            return ViewT(s, (w / 2 - cx * s).toFloat(), (h / 2 - cy * s).toFloat())
        }
    }
}

enum class SelType { ROOM, WALL, OPENING, ITEM, ELEC, WIRE, LABEL, DIM }
data class Sel(val type: SelType, val id: String)

/** Colours for drawing a plan: on screen (light or dark) and on paper. */
class Palette(
    val bg: Int, val grid: Int, val gridMajor: Int, val wall: Int, val text: Int, val sub: Int,
    val fixture: Int, val fixtureFill: Int, val elec: Int, val elecDark: Int, val wire: Int, val sel: Int, val fills: IntArray
) {
    companion object {
        private val lightFills = intArrayOf(
            0x553E8BFF, 0x5536C28F, 0x55FFA45C, 0x559E7BFF, 0x5530C6E0, 0x55FFD34D, 0x40A9B8CC, 0x55FF7A9C
        )
        private val darkFills = intArrayOf(
            0x403E8BFF, 0x4036C28F, 0x40FFA45C, 0x409E7BFF, 0x4030C6E0, 0x40FFD34D, 0x30A9B8CC, 0x40FF7A9C
        )
        fun light() = Palette(
            bg = 0xFFF6F9FE.toInt(), grid = 0x1A1F63E6, gridMajor = 0x331F63E6, wall = 0xFF12234A.toInt(), text = 0xFF0D1A33.toInt(),
            sub = 0xFF4B5D7C.toInt(), fixture = 0xFF2C4777.toInt(), fixtureFill = 0xCCFFFFFF.toInt(), elec = 0xFFFFB020.toInt(),
            elecDark = 0xFF7A4A00.toInt(), wire = 0xFFE08A00.toInt(), sel = 0xFF2F7BFF.toInt(), fills = lightFills
        )
        fun dark() = Palette(
            bg = 0xFF071633.toInt(), grid = 0x228FDBFF, gridMajor = 0x408FDBFF, wall = 0xFFE8F1FF.toInt(), text = 0xFFEAF2FF.toInt(),
            sub = 0xFFA7BBDB.toInt(), fixture = 0xFFB8D4F2.toInt(), fixtureFill = 0x33071633, elec = 0xFFFFC247.toInt(),
            elecDark = 0xFF3A2400.toInt(), wire = 0xFFFFB020.toInt(), sel = 0xFF6FB0FF.toInt(), fills = darkFills
        )
        fun print() = Palette(
            bg = 0xFFFFFFFF.toInt(), grid = 0, gridMajor = 0, wall = 0xFF111111.toInt(), text = 0xFF111111.toInt(),
            sub = 0xFF444444.toInt(), fixture = 0xFF333333.toInt(), fixtureFill = 0xFFFFFFFF.toInt(), elec = 0xFFFFB020.toInt(),
            elecDark = 0xFF5A3600.toInt(), wire = 0xFFD07A00.toInt(), sel = 0, fills = lightFills
        )
        val swatches = intArrayOf(0xFF3E8BFF.toInt(), 0xFF36C28F.toInt(), 0xFFFFA45C.toInt(), 0xFF9E7BFF.toInt(),
            0xFF30C6E0.toInt(), 0xFFFFD34D.toInt(), 0xFFA9B8CC.toInt(), 0xFFFF7A9C.toInt())
    }
}

class RenderOpts(
    val pal: Palette, val units: Units, val wallThick: Double, val density: Float,
    val dims: Boolean = true, val furniture: Boolean = true, val elec: Boolean = true,
    val elecFocus: Boolean = false, val grid: Boolean = true, val sel: Sel? = null, val wireStart: String? = null
)

object Renderer {
    private val tmp = RectF()

    private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; this.color = color; strokeWidth = w
    }
    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
    private fun text(color: Int, size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = size; textAlign = Paint.Align.CENTER
        typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
    }

    /** Size of an electrical symbol in pixels. */
    fun elecR(v: ViewT, d: Float): Float = (v.len(6.0)).coerceIn(7f * d, 15f * d)

    fun draw(c: Canvas, f: Floor, v: ViewT, o: RenderOpts, width: Float, height: Float) {
        val p = o.pal; val d = o.density
        c.drawColor(p.bg)
        if (o.grid) drawGrid(c, v, o, width, height)

        val fade = o.elecFocus && o.elec
        if (fade) c.saveLayerAlpha(0f, 0f, width, height, 115)

        // room floors
        for (r in f.rooms) {
            val col = p.fills[((r.color % p.fills.size) + p.fills.size) % p.fills.size]
            c.drawRect(v.x(r.x), v.y(r.y), v.x(r.x + r.w), v.y(r.y + r.h), fill(col))
        }
        // walls
        val wallW = max(v.len(o.wallThick), 1.6f * d)
        val wallP = stroke(p.wall, wallW).apply { strokeJoin = Paint.Join.MITER; strokeCap = Paint.Cap.SQUARE }
        for (r in f.rooms) c.drawRect(v.x(r.x), v.y(r.y), v.x(r.x + r.w), v.y(r.y + r.h), wallP)
        for (w in f.walls) {
            val wp = stroke(p.wall, max(v.len(w.thick), 1.6f * d)).apply { strokeCap = Paint.Cap.SQUARE }
            c.drawLine(v.x(w.x1), v.y(w.y1), v.x(w.x2), v.y(w.y2), wp)
        }
        // doors and windows
        for (op in f.openings) drawOpening(c, op, v, o, wallW)
        // fixtures and furniture
        for (it in f.items) if (o.furniture || it.kind in Items.fixed) drawItem(c, it, v, o)
        // room names and sizes
        for (r in f.rooms) drawRoomText(c, r, v, o)
        // loose wall lengths
        if (o.dims) for (w in f.walls) {
            if (w.length < 12) continue
            dimText(c, Seg(w.x1, w.y1, w.x2, w.y2), Fmt.len(w.length, o.units), v, o, max(v.len(w.thick), 1.6f * d) / 2 + 9f * d)
        }
        for (m in f.dims) drawDim(c, m, v, o)
        for (l in f.labels) drawLabel(c, l, v, o)

        if (fade) c.restore()

        if (o.elec) drawElec(c, f, v, o)
        drawSelection(c, f, v, o)
    }

    private fun drawGrid(c: Canvas, v: ViewT, o: RenderOpts, width: Float, height: Float) {
        val minor = if (o.units == Units.FEET) 12.0 else IN_PER_M * 0.2
        val major = if (o.units == Units.FEET) 60.0 else IN_PER_M
        val minorP = stroke(o.pal.grid, 1f); val majorP = stroke(o.pal.gridMajor, 1.2f)
        fun lines(step: Double, paint: Paint) {
            if (v.len(step) < 9f) return
            var gx = floor(v.wx(0f) / step) * step
            val endX = v.wx(width)
            while (gx <= endX) { val sx = v.x(gx); c.drawLine(sx, 0f, sx, height, paint); gx += step }
            var gy = floor(v.wy(0f) / step) * step
            val endY = v.wy(height)
            while (gy <= endY) { val sy = v.y(gy); c.drawLine(0f, sy, width, sy, paint); gy += step }
        }
        lines(minor, minorP)
        lines(major, majorP)
    }

    private fun drawOpening(c: Canvas, op: Opening, v: ViewT, o: RenderOpts, wallW: Float) {
        val p = o.pal; val d = o.density
        val hw = v.len(op.width / 2); val t = wallW
        val line = stroke(p.wall, max(1.3f * d, t * 0.12f))
        val thin = stroke(p.fixture, 1.2f * d)
        c.save()
        c.translate(v.x(op.x), v.y(op.y))
        c.rotate(op.angle.toFloat())
        // clear the wall where the opening is
        c.drawRect(-hw, -t / 2 - 1f, hw, t / 2 + 1f, fill(p.bg))
        val s = if (op.flip) -1f else 1f
        when (op.kind) {
            OpenKind.DOOR -> {
                val hx = if (op.mirror) hw else -hw
                val w = 2 * hw
                c.drawLine(hx, 0f, hx, s * w, line)
                val start = when { !op.mirror && s > 0 -> 0f; !op.mirror -> 270f; s > 0 -> 90f; else -> 180f }
                tmp.set(hx - w, -w, hx + w, w)
                c.drawArc(tmp, start, 90f, false, thin.apply { pathEffect = DashPathEffect(floatArrayOf(5f * d, 4f * d), 0f) })
                jambs(c, hw, t, line)
            }
            OpenKind.DOUBLE -> {
                c.drawLine(-hw, 0f, -hw, s * hw, line); c.drawLine(hw, 0f, hw, s * hw, line)
                val dash = thin.apply { pathEffect = DashPathEffect(floatArrayOf(5f * d, 4f * d), 0f) }
                tmp.set(-hw - hw, -hw, -hw + hw, hw); c.drawArc(tmp, if (s > 0) 0f else 270f, 90f, false, dash)
                tmp.set(hw - hw, -hw, hw + hw, hw); c.drawArc(tmp, if (s > 0) 90f else 180f, 90f, false, dash)
                jambs(c, hw, t, line)
            }
            OpenKind.SLIDING -> {
                val q = max(t * 0.22f, 2f * d)
                c.drawRect(-hw, -q, hw * 0.12f, 0f, line); c.drawRect(-hw * 0.12f, 0f, hw, q, line)
                jambs(c, hw, t, line)
            }
            OpenKind.OPENING -> jambs(c, hw, t, line)
            OpenKind.WINDOW -> {
                val wl = stroke(p.wall, 1.2f * d)
                c.drawRect(-hw, -t / 2, hw, t / 2, wl)
                c.drawLine(-hw, -t / 6, hw, -t / 6, wl); c.drawLine(-hw, t / 6, hw, t / 6, wl)
            }
            else -> {
                val wl = stroke(p.wall, 1.2f * d)
                c.drawRect(-hw, -t / 2, hw, t / 2, wl)
                c.drawLine(-hw, 0f, hw, 0f, wl.apply { pathEffect = DashPathEffect(floatArrayOf(3f * d, 3f * d), 0f) })
            }
        }
        c.restore()
    }

    private fun jambs(c: Canvas, hw: Float, t: Float, p: Paint) {
        c.drawLine(-hw, -t / 2, -hw, t / 2, p); c.drawLine(hw, -t / 2, hw, t / 2, p)
    }

    private fun drawItem(c: Canvas, it: Item, v: ViewT, o: RenderOpts) {
        val p = o.pal; val d = o.density
        val w = v.len(it.w); val h = v.len(it.h)
        if (w < 2f || h < 2f) return
        val l = -w / 2; val t = -h / 2; val r = w / 2; val b = h / 2
        val s = stroke(p.fixture, 1.2f * d)
        val bgF = fill(p.fixtureFill)
        c.save()
        c.translate(v.x(it.x), v.y(it.y))
        c.rotate(Geo.rotateTurns(it.rot) * 90f)
        when (it.kind) {
            "stairs" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                val n = max(2, (it.h / 10.0).toInt())
                for (i in 1 until n) { val y = t + h * i / n; c.drawLine(l, y, r, y, s) }
                val a = stroke(p.fixture, 1.6f * d)
                c.drawLine(0f, b - h * 0.08f, 0f, t + h * 0.1f, a)
                val ah = min(w * 0.25f, 9f * d)
                c.drawLine(0f, t + h * 0.1f, -ah, t + h * 0.1f + ah, a); c.drawLine(0f, t + h * 0.1f, ah, t + h * 0.1f + ah, a)
                if (w > 24f * d) {
                    val tp = text(p.fixture, min(11f * d, w * 0.3f), true)
                    c.drawRect(-w * 0.32f, b - h * 0.08f - tp.textSize * 1.3f, w * 0.32f, b - h * 0.08f + tp.textSize * 0.2f, bgF)
                    c.drawText("UP", 0f, b - h * 0.08f, tp)
                }
            }
            "commode" -> {
                c.drawRect(l, t, r, t + h * 0.28f, bgF); c.drawRect(l, t, r, t + h * 0.28f, s)
                tmp.set(l + w * 0.1f, t + h * 0.28f, r - w * 0.1f, b); c.drawOval(tmp, bgF); c.drawOval(tmp, s)
                tmp.set(l + w * 0.25f, t + h * 0.4f, r - w * 0.25f, b - h * 0.1f); c.drawOval(tmp, s)
            }
            "lowpan" -> {
                tmp.set(l, t, r, b); c.drawRoundRect(tmp, w * 0.15f, w * 0.15f, bgF); c.drawRoundRect(tmp, w * 0.15f, w * 0.15f, s)
                tmp.set(l + w * 0.28f, t + h * 0.12f, r - w * 0.28f, t + h * 0.62f); c.drawOval(tmp, s)
                c.drawRect(l + w * 0.08f, t + h * 0.66f, l + w * 0.32f, b - h * 0.06f, s)
                c.drawRect(r - w * 0.32f, t + h * 0.66f, r - w * 0.08f, b - h * 0.06f, s)
            }
            "basin" -> {
                tmp.set(l, t, r, b); c.drawRoundRect(tmp, w * 0.12f, w * 0.12f, bgF); c.drawRoundRect(tmp, w * 0.12f, w * 0.12f, s)
                tmp.set(l + w * 0.14f, t + h * 0.25f, r - w * 0.14f, b - h * 0.1f); c.drawOval(tmp, s)
                c.drawCircle(0f, t + h * 0.13f, min(w, h) * 0.06f, s)
            }
            "shower" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                c.drawLine(l, t, r, b, s); c.drawLine(r, t, l, b, s)
                c.drawCircle(0f, 0f, min(w, h) * 0.1f, s)
            }
            "tub" -> {
                tmp.set(l, t, r, b); c.drawRoundRect(tmp, w * 0.1f, w * 0.1f, bgF); c.drawRoundRect(tmp, w * 0.1f, w * 0.1f, s)
                tmp.set(l + w * 0.1f, t + h * 0.08f, r - w * 0.1f, b - h * 0.06f); c.drawRoundRect(tmp, w * 0.3f, w * 0.3f, s)
                c.drawCircle(0f, t + h * 0.16f, min(w, h) * 0.05f, s)
            }
            "sink" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                tmp.set(l + w * 0.06f, t + h * 0.15f, -w * 0.03f, b - h * 0.12f); c.drawRoundRect(tmp, 3f * d, 3f * d, s)
                tmp.set(w * 0.03f, t + h * 0.15f, r - w * 0.06f, b - h * 0.12f); c.drawRoundRect(tmp, 3f * d, 3f * d, s)
            }
            "counter" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                c.drawLine(l, b - h * 0.15f, r, b - h * 0.15f, stroke(p.fixture, 1f * d).apply { pathEffect = DashPathEffect(floatArrayOf(4f * d, 3f * d), 0f) })
            }
            "stove" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                val cr = min(w / 4, h / 2) * 0.7f
                c.drawCircle(-w / 4, 0f, cr, s); c.drawCircle(w / 4, 0f, cr, s)
            }
            "fridge" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                c.drawLine(l, t + h * 0.3f, r, t + h * 0.3f, s)
                if (w > 18f * d) c.drawText("FR", 0f, t + h * 0.7f, text(p.fixture, min(10f * d, w * 0.3f)))
            }
            "bed" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                tmp.set(l + w * 0.08f, t + h * 0.05f, -w * 0.04f, t + h * 0.18f); c.drawRoundRect(tmp, 3f * d, 3f * d, s)
                tmp.set(w * 0.04f, t + h * 0.05f, r - w * 0.08f, t + h * 0.18f); c.drawRoundRect(tmp, 3f * d, 3f * d, s)
                c.drawLine(l, t + h * 0.3f, r, t + h * 0.3f, s)
            }
            "sofa" -> {
                tmp.set(l, t, r, b); c.drawRoundRect(tmp, 4f * d, 4f * d, bgF); c.drawRoundRect(tmp, 4f * d, 4f * d, s)
                c.drawLine(l + w * 0.14f, t + h * 0.3f, r - w * 0.14f, t + h * 0.3f, s)
                c.drawLine(l + w * 0.14f, t + h * 0.3f, l + w * 0.14f, b, s); c.drawLine(r - w * 0.14f, t + h * 0.3f, r - w * 0.14f, b, s)
                c.drawLine(0f, t + h * 0.3f, 0f, b, s)
            }
            "table" -> {
                val cw = min(w * 0.18f, 16f * d); val ch = min(h * 0.22f, 10f * d)
                for (x in listOf(-w * 0.25f, w * 0.25f)) {
                    c.drawRect(x - cw / 2, t - ch, x + cw / 2, t, s); c.drawRect(x - cw / 2, b, x + cw / 2, b + ch, s)
                }
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
            }
            "desk" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                val cw = min(w * 0.3f, 18f * d)
                tmp.set(-cw / 2, b + 2f * d, cw / 2, b + 2f * d + cw * 0.8f); c.drawRoundRect(tmp, 3f * d, 3f * d, s)
            }
            "wardrobe" -> {
                c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s)
                c.drawLine(0f, t, 0f, b, s); c.drawLine(l, b, 0f, t, s); c.drawLine(0f, t, r, b, s)
            }
            "tank" -> {
                c.drawCircle(0f, 0f, min(w, h) / 2, bgF); c.drawCircle(0f, 0f, min(w, h) / 2, s)
                if (w > 20f * d) c.drawText("WT", 0f, 4f * d, text(p.fixture, min(10f * d, w * 0.3f), true))
            }
            "car" -> {
                tmp.set(l, t, r, b); c.drawRoundRect(tmp, w * 0.2f, w * 0.2f, bgF); c.drawRoundRect(tmp, w * 0.2f, w * 0.2f, s)
                tmp.set(l + w * 0.12f, t + h * 0.25f, r - w * 0.12f, b - h * 0.25f); c.drawRoundRect(tmp, w * 0.1f, w * 0.1f, s)
            }
            "column" -> c.drawRect(l, t, r, b, fill(p.wall))
            else -> { c.drawRect(l, t, r, b, bgF); c.drawRect(l, t, r, b, s); c.drawLine(l, t, r, b, s); c.drawLine(r, t, l, b, s) }
        }
        c.restore()
    }

    private fun drawRoomText(c: Canvas, r: Room, v: ViewT, o: RenderOpts) {
        val p = o.pal; val d = o.density
        val w = v.len(r.w); val h = v.len(r.h)
        if (w < 34f * d || h < 26f * d) return
        val cx = v.x(r.x + r.w / 2); val cy = v.y(r.y + r.h / 2)
        val name = text(p.text, min(14f * d, max(9f * d, w / 7f)), true)
        val sub = text(p.sub, min(11f * d, max(8f * d, w / 9f)))
        val lines = mutableListOf<Pair<String, Paint>>()
        lines.add(fitText(r.name, name, w * 0.9f) to name)
        if (o.dims && h > 40f * d) {
            lines.add(fitText(Fmt.size(r.w, r.h, o.units), sub, w * 0.92f) to sub)
            if (h > 56f * d) lines.add(fitText(Fmt.area(r.area, o.units), sub, w * 0.92f) to sub)
        }
        val gap = 3f * d
        val total = lines.sumOf { (it.second.textSize + gap).toDouble() }.toFloat() - gap
        var y = cy - total / 2
        for ((s, pt) in lines) {
            y += pt.textSize
            c.drawText(s, cx, y - pt.textSize * 0.15f, pt)
            y += gap
        }
    }

    private fun fitText(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var t = s
        while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }

    /** Writes a length along a line, a little off to one side. */
    private fun dimText(c: Canvas, s: Seg, label: String, v: ViewT, o: RenderOpts, off: Float) {
        val d = o.density
        var ang = s.angle.toFloat()
        if (ang > 90f) ang -= 180f
        if (ang < -90f) ang += 180f
        val mx = v.x((s.x1 + s.x2) / 2); val my = v.y((s.y1 + s.y2) / 2)
        val tp = text(o.pal.sub, 10.5f * d, true)
        if (tp.measureText(label) > v.len(s.length) * 1.4f) return
        c.save(); c.translate(mx, my); c.rotate(ang)
        val tw = tp.measureText(label)
        tmp.set(-tw / 2 - 3f * d, -off - tp.textSize, tw / 2 + 3f * d, -off + 3f * d)
        c.drawRoundRect(tmp, 3f * d, 3f * d, fill((o.pal.bg and 0x00FFFFFF) or 0xD9000000.toInt()))
        c.drawText(label, 0f, -off, tp)
        c.restore()
    }

    private fun drawDim(c: Canvas, m: Dim, v: ViewT, o: RenderOpts) {
        val d = o.density
        val p = stroke(o.pal.sub, 1.2f * d)
        val x1 = v.x(m.x1); val y1 = v.y(m.y1); val x2 = v.x(m.x2); val y2 = v.y(m.y2)
        c.drawLine(x1, y1, x2, y2, p)
        val l = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat()
        if (l > 1f) {
            val nx = -(y2 - y1) / l * 6f * d; val ny = (x2 - x1) / l * 6f * d
            c.drawLine(x1 - nx, y1 - ny, x1 + nx, y1 + ny, p); c.drawLine(x2 - nx, y2 - ny, x2 + nx, y2 + ny, p)
        }
        dimText(c, Seg(m.x1, m.y1, m.x2, m.y2), Fmt.len(m.length, o.units), v, o, 5f * d)
    }

    fun labelSize(l: Label, d: Float): Float = when (l.size) { 0 -> 11f; 2 -> 20f; else -> 14f } * d

    private fun drawLabel(c: Canvas, l: Label, v: ViewT, o: RenderOpts) {
        val tp = text(o.pal.text, labelSize(l, o.density), true)
        val lines = l.text.split("\n")
        var y = v.y(l.y) - (lines.size - 1) * tp.textSize * 0.6f + tp.textSize * 0.35f
        for (s in lines) { c.drawText(s, v.x(l.x), y, tp); y += tp.textSize * 1.2f }
    }

    private fun drawElec(c: Canvas, f: Floor, v: ViewT, o: RenderOpts) {
        val p = o.pal; val d = o.density
        val wp = stroke(p.wire, 1.6f * d).apply { pathEffect = DashPathEffect(floatArrayOf(7f * d, 4f * d), 0f) }
        val byId = f.elecs.associateBy { it.id }
        for (w in f.wires) {
            val a = byId[w.a] ?: continue; val b = byId[w.b] ?: continue
            val x1 = v.x(a.x); val y1 = v.y(a.y); val x2 = v.x(b.x); val y2 = v.y(b.y)
            val path = Path(); path.moveTo(x1, y1)
            val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
            val l = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()).toFloat().coerceAtLeast(1f)
            val bend = 0.12f * l
            path.quadTo(mx - (y2 - y1) / l * bend, my + (x2 - x1) / l * bend, x2, y2)
            c.drawPath(path, wp)
        }
        val r = elecR(v, d)
        for (e in f.elecs) drawElecSymbol(c, e, v.x(e.x), v.y(e.y), r, o)
    }

    fun drawElecSymbol(c: Canvas, e: Elec, x: Float, y: Float, r: Float, o: RenderOpts) {
        val p = o.pal; val d = o.density
        val s = stroke(p.elecDark, 1.3f * d)
        val fillA = fill(p.elec)
        val bgF = fill(o.pal.bg)
        fun tag(t: String, size: Float = r * 0.85f, color: Int = p.elecDark) {
            val tp = text(color, size, true); c.drawText(t, 0f, tp.textSize * 0.36f, tp)
        }
        c.save(); c.translate(x, y); c.rotate(Geo.rotateTurns(e.rot) * 90f)
        when (e.kind) {
            "board" -> {
                tmp.set(-r * 1.25f, -r * 0.8f, r * 1.25f, r * 0.8f)
                c.drawRoundRect(tmp, r * 0.25f, r * 0.25f, fillA); c.drawRoundRect(tmp, r * 0.25f, r * 0.25f, s)
                tag(e.label.ifBlank { "SB" }.take(4), r * 0.75f)
            }
            "switch" -> {
                c.drawCircle(0f, 0f, r * 0.42f, fillA); c.drawCircle(0f, 0f, r * 0.42f, s)
                c.drawLine(r * 0.3f, -r * 0.3f, r * 0.95f, -r * 0.95f, s)
                c.drawLine(r * 0.95f, -r * 0.95f, r * 1.2f, -r * 0.7f, s)
            }
            "socket", "power" -> {
                c.drawCircle(0f, 0f, r * 0.85f, if (e.kind == "power") fillA else bgF); c.drawCircle(0f, 0f, r * 0.85f, s)
                c.drawLine(-r * 0.3f, -r * 0.35f, -r * 0.3f, r * 0.15f, s); c.drawLine(r * 0.3f, -r * 0.35f, r * 0.3f, r * 0.15f, s)
                if (e.kind == "power") c.drawCircle(0f, r * 0.45f, r * 0.12f, fill(p.elecDark)) else c.drawCircle(0f, r * 0.45f, r * 0.1f, fill(p.elecDark))
            }
            "ac" -> { tmp.set(-r * 1.3f, -r * 0.7f, r * 1.3f, r * 0.7f); c.drawRect(tmp, fillA); c.drawRect(tmp, s); tag("AC", r * 0.8f) }
            "light" -> {
                c.drawCircle(0f, 0f, r * 0.8f, fillA); c.drawCircle(0f, 0f, r * 0.8f, s)
                val k = r * 0.56f
                c.drawLine(-k, -k, k, k, s); c.drawLine(-k, k, k, -k, s)
            }
            "tube" -> { tmp.set(-r * 1.6f, -r * 0.28f, r * 1.6f, r * 0.28f); c.drawRect(tmp, fillA); c.drawRect(tmp, s) }
            "fan" -> {
                c.drawCircle(0f, 0f, r * 0.95f, bgF); c.drawCircle(0f, 0f, r * 0.95f, s)
                val bl = stroke(p.elecDark, 2.4f * d).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 3) {
                    val a = Math.toRadians(i * 120.0 - 90.0)
                    c.drawLine(0f, 0f, (cos(a) * r * 0.8f).toFloat(), (sin(a) * r * 0.8f).toFloat(), bl)
                }
                c.drawCircle(0f, 0f, r * 0.22f, fillA)
            }
            "exhaust" -> {
                tmp.set(-r * 0.9f, -r * 0.9f, r * 0.9f, r * 0.9f); c.drawRect(tmp, bgF); c.drawRect(tmp, s)
                c.drawCircle(0f, 0f, r * 0.65f, s); tag("EX", r * 0.6f)
            }
            "tv" -> { tmp.set(-r * 1.1f, -r * 0.75f, r * 1.1f, r * 0.75f); c.drawRect(tmp, bgF); c.drawRect(tmp, s); tag("TV", r * 0.75f) }
            "bell" -> {
                c.drawCircle(0f, 0f, r * 0.8f, bgF); c.drawCircle(0f, 0f, r * 0.8f, s)
                tmp.set(-r * 0.5f, -r * 0.5f, r * 0.5f, r * 0.5f); c.drawArc(tmp, 180f, 180f, true, fillA); tag("B", r * 0.55f)
            }
            "db" -> {
                tmp.set(-r * 1.3f, -r * 0.95f, r * 1.3f, r * 0.95f); c.drawRect(tmp, fill(p.elecDark)); c.drawRect(tmp, s)
                tag(e.label.ifBlank { "DB" }.take(4), r * 0.75f, p.elec)
            }
            "meter" -> { c.drawCircle(0f, 0f, r * 0.9f, bgF); c.drawCircle(0f, 0f, r * 0.9f, s); tag("M", r * 0.85f) }
            "ips" -> { tmp.set(-r * 1.4f, -r * 0.8f, r * 1.4f, r * 0.8f); c.drawRect(tmp, fillA); c.drawRect(tmp, s); tag("IPS", r * 0.62f) }
            "cctv" -> {
                tmp.set(-r * 0.9f, -r * 0.45f, r * 0.5f, r * 0.45f); c.drawRect(tmp, fillA); c.drawRect(tmp, s)
                val path = Path(); path.moveTo(r * 0.5f, 0f); path.lineTo(r * 1.1f, -r * 0.45f); path.lineTo(r * 1.1f, r * 0.45f); path.close()
                c.drawPath(path, s)
            }
            else -> { c.drawCircle(0f, 0f, r * 0.8f, fillA); c.drawCircle(0f, 0f, r * 0.8f, s); tag(ElecKinds.of(e.kind).short.take(3), r * 0.6f) }
        }
        c.restore()
        if (e.label.isNotBlank() && e.kind != "board" && e.kind != "db") {
            val tp = text(p.text, 9.5f * d, true).apply { textAlign = Paint.Align.LEFT }
            c.drawText(e.label, x + r * 1.15f, y - r * 0.6f, tp)
        }
        if (e.kind == "board" && e.ways > 0) {
            val tp = text(p.sub, 9f * d).apply { textAlign = Paint.Align.LEFT }
            c.drawText("${e.ways} sw", x + r * 1.4f, y + r * 0.35f, tp)
        }
    }

    /** Corner or end points that can be dragged, in plan inches. */
    fun handles(f: Floor, sel: Sel?): List<Pair<Double, Double>> {
        sel ?: return emptyList()
        return when (sel.type) {
            SelType.ROOM -> f.rooms.firstOrNull { it.id == sel.id }?.let { r ->
                listOf(r.x to r.y, r.x + r.w to r.y, r.x + r.w to r.y + r.h, r.x to r.y + r.h)
            } ?: emptyList()
            SelType.ITEM -> f.items.firstOrNull { it.id == sel.id }?.let { i ->
                listOf(i.x - i.bw / 2 to i.y - i.bh / 2, i.x + i.bw / 2 to i.y - i.bh / 2, i.x + i.bw / 2 to i.y + i.bh / 2, i.x - i.bw / 2 to i.y + i.bh / 2)
            } ?: emptyList()
            SelType.WALL -> f.walls.firstOrNull { it.id == sel.id }?.let { listOf(it.x1 to it.y1, it.x2 to it.y2) } ?: emptyList()
            SelType.DIM -> f.dims.firstOrNull { it.id == sel.id }?.let { listOf(it.x1 to it.y1, it.x2 to it.y2) } ?: emptyList()
            else -> emptyList()
        }
    }

    private fun drawSelection(c: Canvas, f: Floor, v: ViewT, o: RenderOpts) {
        val d = o.density
        o.wireStart?.let { id ->
            f.elecs.firstOrNull { it.id == id }?.let { e ->
                c.drawCircle(v.x(e.x), v.y(e.y), elecR(v, d) * 1.7f, stroke(o.pal.sel, 2.5f * d).apply { pathEffect = DashPathEffect(floatArrayOf(5f * d, 4f * d), 0f) })
            }
        }
        val sel = o.sel ?: return
        val sp = stroke(o.pal.sel, 2.4f * d)
        val glow = stroke((o.pal.sel and 0x00FFFFFF) or 0x40000000, 8f * d)
        when (sel.type) {
            SelType.ROOM -> f.rooms.firstOrNull { it.id == sel.id }?.let { r ->
                tmp.set(v.x(r.x), v.y(r.y), v.x(r.x + r.w), v.y(r.y + r.h)); c.drawRect(tmp, glow); c.drawRect(tmp, sp)
            }
            SelType.ITEM -> f.items.firstOrNull { it.id == sel.id }?.let { i ->
                tmp.set(v.x(i.x - i.bw / 2), v.y(i.y - i.bh / 2), v.x(i.x + i.bw / 2), v.y(i.y + i.bh / 2)); c.drawRect(tmp, sp)
            }
            SelType.WALL -> f.walls.firstOrNull { it.id == sel.id }?.let { w ->
                c.drawLine(v.x(w.x1), v.y(w.y1), v.x(w.x2), v.y(w.y2), glow.apply { strokeWidth = max(v.len(w.thick), 2f * d) + 8f * d })
            }
            SelType.DIM -> f.dims.firstOrNull { it.id == sel.id }?.let { m ->
                c.drawLine(v.x(m.x1), v.y(m.y1), v.x(m.x2), v.y(m.y2), glow)
            }
            SelType.OPENING -> f.openings.firstOrNull { it.id == sel.id }?.let { op ->
                c.save(); c.translate(v.x(op.x), v.y(op.y)); c.rotate(op.angle.toFloat())
                val hw = v.len(op.width / 2); val t = max(v.len(o.wallThick), 1.6f * d)
                tmp.set(-hw - 3f * d, -t / 2 - 4f * d, hw + 3f * d, t / 2 + 4f * d); c.drawRect(tmp, sp)
                c.restore()
            }
            SelType.ELEC -> f.elecs.firstOrNull { it.id == sel.id }?.let { e ->
                c.drawCircle(v.x(e.x), v.y(e.y), elecR(v, d) * 1.55f, sp)
            }
            SelType.WIRE -> f.wires.firstOrNull { it.id == sel.id }?.let { w ->
                val a = f.elecs.firstOrNull { it.id == w.a }; val b = f.elecs.firstOrNull { it.id == w.b }
                if (a != null && b != null) c.drawLine(v.x(a.x), v.y(a.y), v.x(b.x), v.y(b.y), glow)
            }
            SelType.LABEL -> f.labels.firstOrNull { it.id == sel.id }?.let { l ->
                val tp = text(0, labelSize(l, d), true)
                val lines = l.text.split("\n")
                val tw = lines.maxOf { tp.measureText(it) }
                val th = lines.size * tp.textSize * 1.2f
                tmp.set(v.x(l.x) - tw / 2 - 5f * d, v.y(l.y) - th / 2 - 4f * d, v.x(l.x) + tw / 2 + 5f * d, v.y(l.y) + th / 2 + 4f * d)
                c.drawRoundRect(tmp, 5f * d, 5f * d, sp)
            }
        }
        val hf = fill(0xFFFFFFFF.toInt()); val hs = stroke(o.pal.sel, 2.2f * d)
        for ((hx, hy) in handles(f, sel)) {
            c.drawCircle(v.x(hx), v.y(hy), 7.5f * d, hf); c.drawCircle(v.x(hx), v.y(hy), 7.5f * d, hs)
        }
    }
}
