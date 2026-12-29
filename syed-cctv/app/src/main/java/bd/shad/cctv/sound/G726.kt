package bd.shad.cctv

/** G.726 at 2, 3 or 4 bits a sample (16 to 32 kbit/s), after the ITU description. Codes are packed low bits first, as recorders send them. */
class G726(private val bits: Int) {
    private class T(val dql: IntArray, val w: IntArray, val f: IntArray)
    private fun mir(vararg h: Int) = h + h.reversedArray()
    private val t = when (bits) {
        2 -> T(mir(116, 365), mir(-704, 14048), mir(0, 0xE00))
        3 -> T(mir(-2048, 135, 273, 373), mir(-128, 960, 4384, 18624), mir(0, 0x200, 0x400, 0xE00))
        else -> T(mir(-2048, 4, 135, 213, 273, 323, 373, 425), IntArray(16) { mir(-12, 18, 41, 64, 112, 198, 355, 1122)[it] shl 5 }, mir(0, 0, 0, 0x200, 0x200, 0x200, 0x600, 0xE00))
    }
    private var yl = 34816; private var yu = 544; private var dms = 0; private var dml = 0; private var ap = 0
    private val a = IntArray(2); private val b = IntArray(6); private val pk = IntArray(2)
    private val dq = IntArray(6) { 32 }; private val sr = IntArray(2) { 32 }; private var td = 0
    private var acc = 0; private var have = 0

    fun decode(d: ByteArray): ShortArray {
        val out = ShortArray((have + d.size * 8) / bits); var n = 0
        for (x in d) {
            acc = acc or ((x.toInt() and 0xFF) shl have); have += 8
            while (have >= bits) { out[n++] = one(acc and ((1 shl bits) - 1)); acc = acc ushr bits; have -= bits }
        }
        return if (n == out.size) out else out.copyOf(n)
    }

    private fun quan(v: Int): Int { var i = 0; while (i < 15 && v >= (1 shl i)) i++; return i }

    private fun fmult(an: Int, srn: Int): Int {
        val m0 = if (an > 0) an else (-an) and 0x1FFF
        val e0 = quan(m0) - 6
        val m = if (m0 == 0) 32 else if (e0 >= 0) m0 shr e0 else m0 shl -e0
        val e = e0 + ((srn shr 6) and 0xF) - 13
        val w = (m * (srn and 63) + 0x30) shr 4
        val r = if (e >= 0) (w shl e) and 0x7FFF else w shr -e
        return if ((an xor srn) < 0) -r else r
    }

    private fun one(code: Int): Short {
        var z = 0; for (i in 0..5) z += fmult(b[i] shr 2, dq[i])
        val sezi = z.toShort().toInt(); val sez = sezi shr 1
        val se = (sezi + fmult(a[1] shr 2, sr[1]) + fmult(a[0] shr 2, sr[0])).toShort().toInt() shr 1
        var y = yu
        if (ap < 256) { y = yl shr 6; val dif = yu - y; val al = ap shr 2; if (dif > 0) y += (dif * al) shr 6 else if (dif < 0) y += (dif * al + 0x3F) shr 6 }
        val neg = code and (1 shl (bits - 1)) != 0
        val dql = t.dql[code] + (y shr 2)
        val d = if (dql < 0) (if (neg) -0x8000 else 0) else { val ex = (dql shr 7) and 15; val mt = 128 + (dql and 127); val v = (mt shl 7) shr (14 - ex); if (neg) v - 0x8000 else v }
        val s = (if (d < 0) se - (d and 0x7FFF) else se + d).toShort().toInt()
        update(y, t.w[code], t.f[code], d, s, (s - se + sez).toShort().toInt())
        return (s shl 2).coerceIn(-32768, 32767).toShort()
    }

    private fun update(y: Int, wi: Int, fi: Int, d: Int, s: Int, dqsez: Int) {
        val pk0 = if (dqsez < 0) 1 else 0
        val mag = d and 0x7FFF
        val yi = yl shr 15; val yf = (yl shr 10) and 0x1F
        val th = if (yi > 9) 31 shl 10 else (32 + yf) shl yi
        val tr = td != 0 && mag > (th + (th shr 1)) shr 1
        yu = (y + ((wi - y) shr 5)).coerceIn(544, 5120)
        yl += yu + ((-yl) shr 6)
        var a2p = 0
        if (tr) { a.fill(0); b.fill(0) }
        else {
            val pks1 = pk0 xor pk[0]
            a2p = a[1] - (a[1] shr 7)
            if (dqsez != 0) {
                val fa1 = if (pks1 != 0) a[0] else -a[0]
                a2p += if (fa1 < -8191) -0x100 else if (fa1 > 8191) 0xFF else fa1 shr 5
                a2p = if (pk0 xor pk[1] != 0) { if (a2p <= -12160) -12288 else if (a2p >= 12416) 12288 else a2p - 0x80 }
                      else { if (a2p <= -12416) -12288 else if (a2p >= 12160) 12288 else a2p + 0x80 }
            }
            a[1] = a2p
            a[0] -= a[0] shr 8
            if (dqsez != 0) { if (pks1 == 0) a[0] += 192 else a[0] -= 192 }
            val lim = 15360 - a2p
            a[0] = a[0].coerceIn(-lim, lim)
            for (i in 0..5) {
                b[i] -= b[i] shr 8
                if (mag != 0) { if ((d xor dq[i]) >= 0) b[i] += 128 else b[i] -= 128 }
            }
        }
        for (i in 5 downTo 1) dq[i] = dq[i - 1]
        dq[0] = if (mag == 0) (if (d >= 0) 0x20 else 0x20 - 0x400) else { val e = quan(mag); (e shl 6) + ((mag shl 6) shr e) - (if (d >= 0) 0 else 0x400) }
        sr[1] = sr[0]
        sr[0] = if (s == 0) 0x20 else if (s > 0) { val e = quan(s); (e shl 6) + ((s shl 6) shr e) } else if (s > -32768) { val m = -s; val e = quan(m); (e shl 6) + ((m shl 6) shr e) - 0x400 } else 0x20 - 0x400
        pk[1] = pk[0]; pk[0] = pk0
        td = if (tr) 0 else if (a2p < -11776) 1 else 0
        dms += (fi - dms) shr 5
        dml += ((fi shl 2) - dml) shr 7
        ap += if (tr) 256 - ap else if (y < 1536 || td == 1 || kotlin.math.abs((dms shl 2) - dml) >= (dml shr 3)) (0x200 - ap) shr 4 else (-ap) shr 4
    }
}
