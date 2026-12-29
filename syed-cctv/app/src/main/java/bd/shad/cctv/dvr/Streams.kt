package bd.shad.cctv

import java.io.InputStream

class LimitedIn(private val i: InputStream, private var left: Long) : InputStream() {
    override fun read(): Int { if (left <= 0) return -1; val b = i.read(); if (b >= 0) left--; return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (left <= 0) return -1
        val n = i.read(b, off, minOf(len.toLong(), left).toInt())
        if (n > 0) left -= n
        return n
    }
}

class ChunkedIn(private val i: InputStream) : InputStream() {
    private var left = 0L
    private var done = false

    private fun line(): String {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) { done = true; return sb.toString() }
            if (b == '\n'.code) return sb.toString().trim()
            sb.append(b.toChar())
        }
    }

    private fun next(): Boolean {
        if (done) return false
        if (left > 0) return true
        var l = line()
        if (l.isEmpty() && !done) l = line()
        val n = l.substringBefore(';').trim().toLongOrNull(16) ?: run { done = true; return false }
        if (n == 0L) { done = true; return false }
        left = n
        return true
    }

    override fun read(): Int { if (!next()) return -1; val b = i.read(); if (b < 0) { done = true; return -1 }; left--; return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (!next()) return -1
        val n = i.read(b, off, minOf(len.toLong(), left).toInt())
        if (n < 0) { done = true; return -1 }
        left -= n
        return n
    }
}
