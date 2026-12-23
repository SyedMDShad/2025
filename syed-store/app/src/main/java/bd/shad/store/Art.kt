package bd.shad.store

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp

private val Ink = Color(0xFF22314A)
private val Sun = Color(0xFFFFC23D)
private val Sky = Color(0xFF3E8DF3)
private val Leaf = Color(0xFF2FB28A)
private val Clay = Color(0xFFF0714A)
private val Paper = Color(0xFFFDFEFF)

/** The small drawings of the Pastel boxes, on a field of 64 by 64. */
@Composable
fun Art(kind: String, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val z = this.size.width / 64f
    scale(z, z, Offset.Zero) {
        drawOval(Color(0x1F000000), Offset(12f, 55f), Size(42f, 6f))
        when (kind) {
            "updates" -> bag(); "phone" -> phone(); "fresh" -> star(); "latest" -> parcel()
            "kinds" -> shapes(); "missing" -> basket(); else -> clock()
        }
    }
}

private fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
private fun DrawScope.box(c: Color, x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
private fun path(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }

private fun DrawScope.arrowDown(c: Color, x: Float, y: Float, s: Float) {
    drawLine(c, Offset(x, y - s), Offset(x, y + s * 0.8f), s * 0.5f, StrokeCap.Round)
    drawPath(path(x - s * 0.75f, y + s * 0.15f, x, y + s * 0.9f, x + s * 0.75f, y + s * 0.15f), c, style = line(s * 0.5f))
}

private fun DrawScope.bag() {
    drawArc(Ink, 180f, 180f, false, Offset(21f, 6f), Size(22f, 26f), style = line(4.5f))
    drawPath(Path().apply { moveTo(11f, 21f); lineTo(53f, 21f); lineTo(57f, 53f); quadraticTo(57f, 58f, 52f, 58f); lineTo(12f, 58f); quadraticTo(7f, 58f, 7f, 53f); close() }, Leaf)
    drawPath(path(7.6f, 48f, 56.4f, 48f, 57f, 53f, 52f, 58f, 12f, 58f, 7f, 53f), Color(0x1A000000))
    drawCircle(Paper, 12f, Offset(32f, 39f)); arrowDown(Leaf, 32f, 39f, 6.4f)
}

private fun DrawScope.phone() = rotate(8f, Offset(32f, 32f)) {
    box(Ink, 15f, 3f, 34f, 56f, 8f); box(Paper, 18.5f, 7f, 27f, 48f, 5f)
    val c = listOf(Sun, Sky, Leaf, Clay, Color(0xFF9A78E8), Sky)
    for (i in 0 until 6) box(c[i], 22f + i % 2 * 11f, 12f + i / 2 * 12f, 8.6f, 8.6f, 2.6f)
    box(Color(0x33223149), 26f, 49.5f, 12f, 2.2f, 1.1f)
}

private fun DrawScope.star() {
    drawCircle(Sun, 25f, Offset(32f, 32f)); drawCircle(Color(0x33FFFFFF), 19f, Offset(29f, 28f))
    val p = Path()
    for (i in 0 until 10) { val r = if (i % 2 == 0) 15f else 6.6f; val a = Math.toRadians(-90.0 + i * 36); val x = 32f + r * Math.cos(a).toFloat(); val y = 32.5f + r * Math.sin(a).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
    p.close(); drawPath(p, Ink); drawPath(p, Ink, style = line(3f))
}

private fun DrawScope.parcel() {
    drawPath(path(32f, 6f, 57f, 18f, 32f, 30f, 7f, 18f), Color(0xFFFFD27A))
    drawPath(path(7f, 18f, 32f, 30f, 32f, 59f, 7f, 46f), Sun); drawPath(path(57f, 18f, 32f, 30f, 32f, 59f, 57f, 46f), Color(0xFFE99F22))
    drawPath(path(19f, 12f, 44f, 24f, 44f, 34f, 38f, 37f, 38f, 27f, 13.5f, 15f), Ink)
}

private fun DrawScope.shapes() {
    box(Sky, 6f, 6f, 24f, 24f, 7f); drawCircle(Clay, 12.5f, Offset(46f, 18f)); box(Sun, 6f, 34f, 24f, 24f, 12f)
    drawPath(path(46f, 35f, 58f, 56f, 34f, 56f), Leaf); drawPath(path(46f, 35f, 58f, 56f, 34f, 56f, 46f, 35f), Leaf, style = line(3f))
}

private fun DrawScope.basket() {
    drawPath(path(18f, 26f, 28f, 8f), Ink, style = line(4f)); drawPath(path(46f, 26f, 36f, 8f), Ink, style = line(4f))
    box(Clay, 5f, 23f, 54f, 10f, 5f)
    drawPath(Path().apply { moveTo(9f, 33f); lineTo(55f, 33f); lineTo(50f, 54f); quadraticTo(49f, 58f, 45f, 58f); lineTo(19f, 58f); quadraticTo(15f, 58f, 14f, 54f); close() }, Color(0xFFFF9A76))
    for (x in listOf(22f, 32f, 42f)) drawLine(Paper, Offset(x, 39f), Offset(x, 51f), 3.4f, StrokeCap.Round)
}

private fun DrawScope.clock() {
    drawCircle(Ink, 27f, Offset(32f, 32f)); drawCircle(Paper, 21.5f, Offset(32f, 32f))
    for (i in 0 until 12 step 3) { val a = Math.toRadians(i * 30.0); drawCircle(Sky, 1.8f, Offset(32f + 17f * Math.cos(a).toFloat(), 32f + 17f * Math.sin(a).toFloat())) }
    drawPath(path(32f, 19f, 32f, 32f, 41f, 37f), Clay, style = line(4f)); drawCircle(Ink, 3f, Offset(32f, 32f))
}
