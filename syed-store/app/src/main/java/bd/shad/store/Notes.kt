package bd.shad.store

/** Turns GitHub release text into plain "what's new" lines. Pure Kotlin, no Android. */
object Notes {
    private val drop = listOf(
        "developed by", "shad.linux", "+880", "same signing key", "installs over",
        "co-authored-by", "claude-session", "generated with", "full changelog", "android app."
    )
    private val bareLink = Regex("""^(?:•\s*)?<?https?://\S+>?$""", RegexOption.IGNORE_CASE)
    private val heading = Regex("""^#+\s*""")
    private val bullet = Regex("""^[-*]\s+""")
    private val number = Regex("""(?<![\w.])v?(\d+(?:\.\d+)+)(?![\w.]*\w)""", RegexOption.IGNORE_CASE)
    private val versionOnly = Regex("""^[\s:·|–—-]*(?:version\s*)?v?\d+(?:\.\d+)*[\s.:·|–—-]*$""", RegexOption.IGNORE_CASE)

    fun clean(body: String, appName: String): String {
        val out = ArrayList<String>()
        var first = true
        for (raw in body.lines()) {
            val line = raw.trim()
                .replace(bullet, "• ")
                .replace(heading, "")
                .replace("**", "").replace("#", "").replace("`", "")
                .trim()
            if (line.isEmpty() || line == "•") {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
                continue
            }
            val isFirst = first
            first = false
            if (isFirst && isTitle(line, appName)) continue
            val low = line.lowercase()
            if (drop.any { it in low } || bareLink.matches(line)) continue
            out.add(line)
        }
        return out.joinToString("\n").trim()
    }

    fun version(title: String, body: String, build: Int): String {
        find(title)?.let { return it }
        val line = body.lines().firstOrNull { it.isNotBlank() }.orEmpty()
        if (line.length < 48) find(line.replace("*", "").replace("#", "").replace("`", ""))?.let { return it }
        return if (build < 100000) "1.0.$build" else ""
    }

    private fun find(s: String): String? = number.find(s)?.groupValues?.get(1)

    private fun isTitle(line: String, appName: String): Boolean {
        val name = appName.trim()
        if (name.isEmpty() || !line.startsWith(name, ignoreCase = true)) return false
        return versionOnly.matches(line.substring(name.length))
    }
}
