package bd.shad.map.find

import java.text.Normalizer

/**
 * Search keys for place names, exactly as data/textkey.py makes them for the places file (textkey_cases.tsv tests both).
 * [key] keeps the consonants of a word as they sound, so গৌরনদী, Gournadi and Gaurnadi are the same.
 */
object TextKey {
    private const val VIRAMA = '\u09cd'
    private const val NUKTA = '\u09bc'
    private const val RI = '\u09c3'
    private val BN = HashMap<Char, String>().apply {
        for ((chars, out) in listOf(
            "কখ" to "k", "গঘ" to "g", "ঙং" to "ng", "চছ" to "c", "জঝয" to "j", "ঞনণ" to "n", "টঠতথৎ" to "t",
            "ডঢদধ" to "d", "প" to "p", "ফ" to "f", "বভ" to "b", "ম" to "m", "র" to "r", "ল" to "l",
            "শষস" to "s", "হ" to "h", "অআইঈউঊঋএঐওঔ" to "a"
        )) for (c in chars) put(c, out)
    }
    private val PAIRS = listOf(
        "ksh" to "k", "kkh" to "k", "chh" to "c", "ch" to "c", "sh" to "s", "th" to "t", "dh" to "d", "kh" to "k",
        "gh" to "g", "bh" to "b", "ph" to "f", "jh" to "j", "rh" to "r", "nkh" to "nk", "nk" to "ngk", "xm" to "km", "ck" to "k"
    )

    fun norm(s: String): String {
        val out = StringBuilder()
        for (ch in Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT)) {
            val o = ch.code
            when {
                o in 0x09E6..0x09EF -> out.append((o - 0x09E6 + 48).toChar())
                ch in "\u200c\u200d'\u2019`." -> Unit
                o in 0xC0..0x24F && Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)[0] in 'a'..'z' ->
                    out.append(Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)[0])
                ch in 'a'..'z' || ch in '0'..'9' || o in 0x0980..0x09E3 -> out.append(ch)
                else -> out.append(' ')
            }
        }
        return out.toString().split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun key(w: String): String {
        if (w.any { it in '0'..'9' }) return w
        val k = if (w.any { it >= '\u0980' }) bangla(w) else latin(w)
        val out = StringBuilder()
        for (c in k) if (out.isEmpty() || out.last() != c) out.append(c)
        if (out.length > 1 && out.last() == 'h') out.setLength(out.length - 1)
        return out.toString()
    }

    private fun bangla(w: String): String {
        val r = StringBuilder()
        var parts = 0
        var i = 0
        while (i < w.length) {
            val ch = w[i]
            val next = w.getOrNull(i + 1)
            val sound = BN[ch]
            if (ch == RI) {
                r.append('r')
                parts++
            } else if (sound != null) {
                val after = i > 0 && w[i - 1] == VIRAMA
                if (next == NUKTA) {
                    if (ch != 'য') r.append('r')
                    parts++
                    i++
                } else if (after && ch == 'য') Unit
                else if (after && ch == 'ব' && !(i > 1 && w[i - 2] == 'ম')) Unit
                else if (after && ch == 'ষ' && i > 1 && w[i - 2] == 'ক') Unit
                else if (sound == "a") {
                    if (parts == 0 && i == 0) {
                        r.append('a')
                        parts++
                    }
                } else {
                    r.append(sound)
                    parts++
                }
            }
            i++
        }
        return r.toString()
    }

    private fun latin(w: String): String {
        val r = StringBuilder()
        var i = 0
        while (i < w.length) {
            val pair = PAIRS.firstOrNull { w.startsWith(it.first, i) }
            if (pair != null) {
                r.append(pair.second)
                i += pair.first.length
                continue
            }
            val next = w.getOrNull(i + 1)
            when (val c = w[i]) {
                'a', 'e', 'i', 'o', 'u', 'w', 'y' -> if (i == 0) r.append('a')
                'c' -> r.append(if (next == 'e' || next == 'i') 's' else 'k')
                'z' -> r.append('j')
                'q' -> r.append('k')
                'x' -> r.append("ks")
                'v' -> r.append('b')
                else -> r.append(c)
            }
            i++
        }
        return r.toString()
    }
}
