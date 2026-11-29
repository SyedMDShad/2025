package com.saad.netpulse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

data class Bk(val label: String, val m: Long, val w: Long, val key: String = "") {
    val total: Long get() = m + w
}

@Composable
fun StackedBars(data: List<Bk>, modifier: Modifier = Modifier, fmt: (Long) -> String = { fmtBytes(it) }, small: ((Long) -> String)? = { fmtShort(it) }) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current.density
    Box(modifier.fillMaxWidth().height(170.dp)) {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            if (data.isEmpty()) return@Canvas
            val maxV = (data.maxOf { it.total }).coerceAtLeast(1L).toFloat()
            val bottom = size.height - 18f * density
            val top = 14f * density
            val h = bottom - top
            val slot = size.width / data.size
            val bw = slot * 0.68f
            val paint = android.graphics.Paint().apply {
                color = android.graphics.Color.argb(
                    (textColor.alpha * 255).toInt(), (textColor.red * 255).toInt(),
                    (textColor.green * 255).toInt(), (textColor.blue * 255).toInt()
                )
                textSize = 10f * density
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
            }
            val step = if (data.size > 24) 5 else if (data.size > 12) 2 else 1
            data.forEachIndexed { i, b ->
                val x = i * slot + (slot - bw) / 2f
                val wh = h * (b.w / maxV)
                val mh = h * (b.m / maxV)
                drawRect(WifiColor, Offset(x, bottom - wh), Size(bw, wh))
                drawRect(MobileColor, Offset(x, bottom - wh - mh), Size(bw, mh))
                if (i % step == 0) drawContext.canvas.nativeCanvas.drawText(b.label, x + bw / 2f, size.height - 3f * density, paint)
                if (small != null) {
                    val inner = android.graphics.Paint(paint).apply {
                        textSize = 9f * density
                        color = android.graphics.Color.WHITE
                        textAlign = android.graphics.Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    val nc = drawContext.canvas.nativeCanvas
                    fun seg(v: Long, segH: Float, segBottom: Float) {
                        if (v <= 0L) return
                        val t = small(v)
                        val tw = inner.measureText(t)
                        val cx = x + bw / 2f
                        if (data.size <= 12 && tw <= bw - 2f && segH >= 12f * density) {
                            nc.drawText(t, cx, segBottom - segH / 2f + inner.textSize / 3f, inner)
                        } else if (data.size > 12 && tw <= segH - 4f * density && bw >= 10f * density) {
                            nc.save()
                            nc.rotate(-90f, cx, segBottom - segH / 2f)
                            nc.drawText(t, cx, segBottom - segH / 2f + inner.textSize / 3f, inner)
                            nc.restore()
                        }
                    }
                    seg(b.w, wh, bottom)
                    seg(b.m, mh, bottom - wh)
                }
            }
            paint.textAlign = android.graphics.Paint.Align.LEFT
            drawContext.canvas.nativeCanvas.drawText(fmt(maxV.toLong()), 2f, top - 3f * density, paint)
        }
    }
}

@Composable
fun LineChart(values: List<Int>, color: Color, modifier: Modifier = Modifier, minV: Int = -130, maxV: Int = -60) {
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    Canvas(modifier.fillMaxWidth().height(110.dp)) {
        for (k in 0..3) {
            val y = size.height * k / 3f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        }
        if (values.size < 2) return@Canvas
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1).toFloat()
            val f = ((v - minV).toFloat() / (maxV - minV)).coerceIn(0f, 1f)
            val y = size.height * (1f - f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f))
    }
}
