package bd.shad.store

class Entry(
    val id: String, val no: Int, val name: String, val about: String, val cat: String,
    val words: String, val publishedAt: String, val installed: Boolean, val update: Boolean
)

enum class Sort { NUMBER, NEWEST, NAME }
enum class Show { ALL, UPDATES, ON_PHONE, NOT_YET }

/** Search, filter and sort for the app list. No Android in here, so plain tests cover it. */
object Finder {
    private const val NONE = Int.MAX_VALUE
    private val NUMBER_QUERY = Regex("^(?:no |no|number )?([0-9]{1,6})$")

    fun find(all: List<Entry>, query: String, sort: Sort, show: Show, cat: String?): List<Entry> {
        val kept = all.filter { e ->
            (cat == null || e.cat == cat) && when (show) {
                Show.ALL -> true
                Show.UPDATES -> e.update
                Show.ON_PHONE -> e.installed
                Show.NOT_YET -> !e.installed
            }
        }.sortedWith(order(sort))

        val q = fold(query)
        if (q.isEmpty()) return kept

        val number = NUMBER_QUERY.find(q)?.groupValues?.get(1)?.toInt()
        if (number != null) {
            val hits = kept.filter { it.no > 0 && it.no.toString().startsWith(number.toString()) }
            // With no such number, fall through: the digits may be part of a name.
            if (hits.isNotEmpty()) return hits.sortedBy { if (it.no == number) 0 else 1 }
        }

        // sortedBy is stable, so equal ranks keep the chosen sort.
        return kept.map { it to rank(it, q) }
            .filter { it.second != NONE }
            .sortedBy { it.second }
            .map { it.first }
    }

    fun fold(s: String): String {
        val out = StringBuilder(s.length)
        for (c in s.lowercase()) {
            when {
                c in '\u09E6'..'\u09EF' -> out.append('0' + (c - '\u09E6'))
                c.isLetterOrDigit() || isMark(c) -> out.append(c)
                out.isNotEmpty() && out.last() != ' ' -> out.append(' ')
            }
        }
        return out.toString().trim()
    }

    /** Bengali vowel signs are marks, not letters; they must stay in the word. */
    private fun isMark(c: Char) =
        c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK

    private fun shortName(e: Entry) = fold(e.name).removePrefix("syed ")

    private fun order(sort: Sort): Comparator<Entry> {
        val byNumber = compareBy<Entry>({ if (it.no == 0) NONE else it.no }, { shortName(it) })
        return when (sort) {
            Sort.NUMBER -> byNumber
            Sort.NEWEST -> compareByDescending<Entry> { it.publishedAt }.then(byNumber)
            Sort.NAME -> compareBy<Entry> { shortName(it) }.then(byNumber)
        }
    }

    private fun rank(e: Entry, q: String): Int {
        val name = shortName(e)
        val full = fold(e.name)
        val words = fold(e.words)
        val cat = fold(e.cat)
        val about = fold(e.about)
        val nameWords = name.split(' ')

        fun one(w: String): Int = when {
            name.startsWith(w) -> 0
            nameWords.any { it.startsWith(w) } -> 1
            full.contains(w) -> 2
            words.contains(w) -> 3
            cat.contains(w) -> 4
            about.contains(w) -> 5
            w.length >= 4 && nameWords.any { oneMistake(w, it) } -> 6
            else -> NONE
        }

        val phrase = q.removePrefix("syed ")
        if (name.startsWith(phrase)) return 0
        // The app is only as good a match as its weakest word.
        return phrase.split(' ').maxOf { one(it) }
    }

    /** True when a and b differ by at most one added, missing or wrong letter. */
    private fun oneMistake(a: String, b: String): Boolean {
        if (a.length > b.length) return oneMistake(b, a)
        if (b.length - a.length > 1) return false
        var i = 0
        while (i < a.length && a[i] == b[i]) i++
        if (i == a.length) return true
        return if (a.length == b.length) a.substring(i + 1) == b.substring(i + 1)
        else a.substring(i) == b.substring(i + 1)
    }
}
