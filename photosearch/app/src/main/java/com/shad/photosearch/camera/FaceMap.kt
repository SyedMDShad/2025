package com.shad.photosearch

import android.graphics.*
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** An oval that lies as the face lies. */
class Oval(val x: Float, val y: Float, val hw: Float, val hh: Float) { fun into(a: FloatArray, i: Int) { a[i] = x; a[i + 1] = y; a[i + 2] = hw; a[i + 3] = hh } }

/** A soft push of the picture: around x, y, as far as r, by dx, dy; [s] makes it bigger there. */
class Push(val x: Float, val y: Float, val r: Float, val dx: Float, val dy: Float, val s: Float = 0f)

/** The lines of one face: every list is x, y, x, y… How the finder orders the points does not matter. */
class Head(val oval: FloatArray, eyeA: FloatArray, eyeB: FloatArray, browA: FloatArray, browB: FloatArray, val upTop: FloatArray, val upLow: FloatArray, val lowTop: FloatArray, val lowLow: FloatArray, val nose: FloatArray, cheekA: FloatArray, cheekB: FloatArray) {
    private val raw = listOf(oval, eyeA, eyeB, browA, browB, upTop, upLow, lowTop, lowLow, nose, cheekA, cheekB)
    private fun make(l: List<FloatArray>) = Head(l[0], l[1], l[2], l[3], l[4], l[5], l[6], l[7], l[8], l[9], l[10], l[11])
    fun map(f: (Float, Float) -> PointF) = make(raw.map { a -> FloatArray(a.size).also { o -> for (i in a.indices step 2) { val p = f(a[i], a[i + 1]); o[i] = p.x; o[i + 1] = p.y } } })
    /** follows [to] softly; a jump is taken at once */
    fun toward(to: Head, k: Float): Head { val far = abs(mid(oval).x - to.mid(to.oval).x) + abs(mid(oval).y - to.mid(to.oval).y); if (far > 0.12f || raw.indices.any { raw[it].size != to.raw[it].size }) return to; return make(raw.mapIndexed { n, a -> val b = to.raw[n]; FloatArray(a.size) { a[it] + (b[it] - a[it]) * k } }) }
    private fun mid(a: FloatArray): PointF { var x = 0f; var y = 0f; for (i in a.indices step 2) { x += a[i]; y += a[i + 1] }; val n = max(1, a.size / 2); return PointF(x / n, y / n) }
    private val lips by lazy { upTop + lowLow }
    /** the way from one eye to the other, turned so that the mouth is below */
    private val dir: PointF by lazy { val a = mid(eyeA); val b = mid(eyeB); val l = max(1e-6f, hypot(b.x - a.x, b.y - a.y)); val p = PointF((b.x - a.x) / l, (b.y - a.y) / l); val m = mid(lips); if (-p.y * (m.x - a.x) + p.x * (m.y - a.y) < 0) PointF(-p.x, -p.y) else p }
    val ux get() = dir.x; val uy get() = dir.y
    fun u(x: Float, y: Float) = x * ux + y * uy; fun v(x: Float, y: Float) = -x * uy + y * ux
    fun x(u: Float, v: Float) = u * ux - v * uy; fun y(u: Float, v: Float) = u * uy + v * ux
    /** the points as u, v, from left to right */
    private fun flat(a: FloatArray) = (a.indices step 2).map { PointF(u(a[it], a[it + 1]), v(a[it], a[it + 1])) }.sortedBy { it.x }
    private val swap by lazy { mid(eyeA).let { u(it.x, it.y) } > mid(eyeB).let { u(it.x, it.y) } }
    val eyeLines by lazy { (if (swap) listOf(eyeB, eyeA) else listOf(eyeA, eyeB)).map { flat(it) } }
    val brows by lazy { (if (mid(browA).let { u(it.x, it.y) } > mid(browB).let { u(it.x, it.y) }) listOf(browB, browA) else listOf(browA, browB)).map { flat(it) } }
    val cheeks by lazy { listOf(mid(cheekA), mid(cheekB)).map { PointF(u(it.x, it.y), v(it.x, it.y)) }.sortedBy { it.x } }
    private fun round(l: List<PointF>, low: Float = 0f): Oval { val a = l.minOf { it.x }; val b = l.maxOf { it.x }; val c = l.minOf { it.y }; val d = l.maxOf { it.y }; return Oval(x((a + b) / 2, (c + d) / 2), y((a + b) / 2, (c + d) / 2), (b - a) / 2, max((d - c) / 2, low)) }
    private val rim by lazy { flat(oval) }; val wide by lazy { rim.last().x - rim.first().x }; val top by lazy { rim.minOf { it.y } }; val bottom by lazy { rim.maxOf { it.y } }
    val eyes by lazy { eyeLines.map { l -> round(l, (l.last().x - l.first().x) * 0.16f) } }; val mouth by lazy { round(flat(lips)) }; val inner by lazy { round(flat(upLow + lowTop)) }
    /** how far the face reaches to both sides at this height */
    fun sides(at: Float): Pair<Float, Float> { val p = (oval.indices step 2).map { PointF(u(oval[it], oval[it + 1]), v(oval[it], oval[it + 1])) }; var a = Float.MAX_VALUE; var b = -Float.MAX_VALUE; for (i in p.indices) { val q = p[i]; val r = p[(i + 1) % p.size]; if ((q.y <= at) != (r.y <= at)) { val t = q.x + (r.x - q.x) * (at - q.y) / (r.y - q.y); a = min(a, t); b = max(b, t) } }; return if (a > b) rim.first().x to rim.last().x else a to b }
    private val eyeV by lazy { eyes.map { v(it.x, it.y) }.average().toFloat() }; private val mouthV by lazy { v(mouth.x, mouth.y) }; private val midU by lazy { (rim.first().x + rim.last().x) / 2 }
    private fun push(u: Float, v: Float, r: Float, du: Float, dv: Float, s: Float = 0f) = Push(x(u, v), y(u, v), r, x(du, dv), y(du, dv), s)
    /** the tools that change the shape, as soft pushes */
    fun pushes(st: Style): List<Push> { val b = st.beauty; val W = wide; val o = ArrayList<Push>(); val gap = mouthV - eyeV
        fun both(at: Float, r: Float, by: Float, up: Float = 0f) { val (l, m) = sides(at); o += push(l, at, r, by, -up); o += push(m, at, r, -by, -up) }
        b[Style.SLIM].let { if (it > 0) { both(eyeV + gap * 0.62f, W * 0.36f, W * 0.05f * it); both(mouthV + (bottom - mouthV) * 0.25f, W * 0.33f, W * 0.05f * it) } }
        b[Style.CHEEK].let { if (it > 0) both(eyeV + gap * 0.32f, W * 0.30f, W * 0.03f * it) }
        b[Style.JAW].let { if (it > 0) both(mouthV + (bottom - mouthV) * 0.42f, W * 0.32f, W * 0.045f * it, W * 0.01f * it) }
        b[Style.CHIN].let { if (it != 0f) o += push(midU, bottom, W * 0.34f, 0f, W * 0.075f * it) }
        b[Style.FORE].let { if (it != 0f) o += push(midU, top, W * 0.52f, 0f, -W * 0.075f * it) }
        b[Style.BIGGER].let { if (it > 0) for (e in eyes) o += Push(e.x, e.y, e.hw * 2.1f, 0f, 0f, 0.24f * it) }
        b[Style.NARROW].let { if (it > 0) { val n = flat(nose); val c = (n.first().x + n.last().x) / 2; val h = max((n.last().x - n.first().x) / 2, W * 0.09f); val nv = n.map { p -> p.y }.average().toFloat(); o += push(c - h, nv, h * 1.5f, h * 0.24f * it, 0f); o += push(c + h, nv, h * 1.5f, -h * 0.24f * it, 0f) } }
        b[Style.LIPS].let { if (it != 0f) o += Push(mouth.x, mouth.y, mouth.hw * 1.7f, 0f, 0f, 0.2f * it) }
        b[Style.SMALLER].let { if (it > 0) o += push(midU, (top + bottom) / 2, (bottom - top) * 0.85f, 0f, 0f, -0.13f * it) }; return o }
    /** the two lines from the nose to the corners of the mouth */
    fun lines(): FloatArray { val n = flat(nose); val W = wide; val h = max((n.last().x - n.first().x) / 2, W * 0.09f); val c = (n.first().x + n.last().x) / 2; val nv = n.map { it.y }.average().toFloat() - W * 0.03f; val mu = u(mouth.x, mouth.y); val o = FloatArray(8); for ((i, s) in listOf(-1f, 1f).withIndex()) { val a = c + s * (h + W * 0.035f); val b = mu + s * (mouth.hw + W * 0.055f); val bv = mouthV + W * 0.01f; o[i * 4] = x(a, nv); o[i * 4 + 1] = y(a, nv); o[i * 4 + 2] = x(b, bv); o[i * 4 + 3] = y(b, bv) }; return o }
}

/** The faces in a picture; [boxes] are all of them, the lines are known for the biggest one. */
class FaceMap(val boxes: List<RectF>, val main: Head?) {
    /** from parts of the picture, 0 to 1, to its pixels */
    fun on(w: Float, h: Float) = FaceMap(boxes.map { RectF(it.left * w, it.top * h, it.right * w, it.bottom * h) }, main?.map { x, y -> PointF(x * w, y * h) })
    companion object {
        fun of(l: List<Face>, w: Float, h: Float, mirror: Boolean): FaceMap? { if (l.isEmpty()) return null; val s = l.sortedByDescending { it.boundingBox.width() }.take(4); fun x(v: Float) = if (mirror) 1 - v / w else v / w
            return FaceMap(s.map { val r = it.boundingBox; val a = x(r.left.toFloat()); val b = x(r.right.toFloat()); RectF(min(a, b), r.top / h, max(a, b), r.bottom / h) }, l.mapNotNull { f -> head(f) { p -> PointF(x(p.x), p.y / h) } }.maxByOrNull { h1 -> h1.oval.let { o -> (o.indices step 2).maxOf { i -> o[i] } - (o.indices step 2).minOf { i -> o[i] } } }) }
        private fun head(f: Face, to: (PointF) -> PointF): Head? { fun g(k: Int) = f.getContour(k)?.points?.takeIf { it.isNotEmpty() }?.let { l -> FloatArray(l.size * 2).also { a -> l.forEachIndexed { i, p -> val q = to(p); a[i * 2] = q.x; a[i * 2 + 1] = q.y } } }
            return Head(g(FaceContour.FACE) ?: return null, g(FaceContour.LEFT_EYE) ?: return null, g(FaceContour.RIGHT_EYE) ?: return null, g(FaceContour.LEFT_EYEBROW_BOTTOM) ?: return null, g(FaceContour.RIGHT_EYEBROW_BOTTOM) ?: return null, g(FaceContour.UPPER_LIP_TOP) ?: return null, g(FaceContour.UPPER_LIP_BOTTOM) ?: return null, g(FaceContour.LOWER_LIP_TOP) ?: return null, g(FaceContour.LOWER_LIP_BOTTOM) ?: return null, g(FaceContour.NOSE_BOTTOM) ?: return null, g(FaceContour.LEFT_CHEEK) ?: return null, g(FaceContour.RIGHT_CHEEK) ?: return null) } }
}
