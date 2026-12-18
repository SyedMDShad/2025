package bd.shad.islam

/** A website whose Bangla fatwa answers SYED Islam can search and show (always with a link back to it). */
data class FSource(
    val id: String,
    val name: String,
    /** Who answers there, shown under every answer from this source. */
    val by: String,
    val host: String,
    /** Only pages whose path holds this are answers (so menus and other pages are left out). */
    val pathMark: String,
    /** What the search engine is asked to stay inside. */
    val siteFilter: String,
    val hanafi: Boolean,
    val defaultOn: Boolean,
    val home: String
) {
    fun owns(url: String): Boolean {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        val h = (u.host ?: return false).lowercase().removePrefix("www.").removePrefix("m.")
        if (h != host) return false
        val p = u.rawPath ?: ""
        return p.contains(pathMark)
    }
}

object FSources {
    val ALL = listOf(
        FSource(
            "mb", "Muslim Bangla Masail", "Muslim Bangla fatwa department, answered by Hanafi muftis",
            "muslimbangla.com", "/masail/", "muslimbangla.com", hanafi = true, defaultOn = true,
            home = "https://muslimbangla.com/masails"
        ),
        FSource(
            "ak", "Monthly Al-Kawsar", "Markazud Dawah Al-Islamia, Dhaka (Hanafi scholars)",
            "alkawsar.com", "/article/", "alkawsar.com", hanafi = true, defaultOn = true,
            home = "https://www.alkawsar.com/bn/"
        ),
        FSource(
            "iq", "IslamQA Bangla", "Shaykh Muhammad Salih al-Munajjid (not Hanafi; may differ from Hanafi rulings)",
            "islamqa.info", "/bn/answers/", "islamqa.info", hanafi = false, defaultOn = false,
            home = "https://islamqa.info/bn"
        )
    )

    fun byId(id: String): FSource? = ALL.firstOrNull { it.id == id }
    fun forUrl(url: String): FSource? = ALL.firstOrNull { it.owns(url) }
}

/** One search result: a title and a short piece of text, pointing to the original page. */
data class FHit(val title: String, val url: String, val snippet: String, val sourceId: String)

/** An answer as read from its original page: title and its paragraphs, kept on the phone once opened. */
data class FAnswer(
    val url: String,
    val title: String,
    val paras: List<String>,
    val sourceId: String,
    val fetchedAt: Long
) {
    fun shareText(): String {
        val src = FSources.byId(sourceId)
        return buildString {
            append(title).append("\n\n")
            append(paras.joinToString("\n\n"))
            append("\n\nSource: ").append(src?.name ?: "Original page").append("\n").append(url)
            append("\n\nShared from SYED Islam")
        }
    }
}

/** A row in Saved or History. */
data class FEntry(val url: String, val title: String, val sourceId: String, val time: Long)

data class FCategory(val label: String, val bangla: String, val query: String)

object FCategories {
    val ALL = listOf(
        FCategory("Faith & Aqidah", "ঈমান ও আকীদা", "ঈমান আকীদা"),
        FCategory("Purity & Wudu", "পবিত্রতা ও অযু", "অযু গোসল পবিত্রতা"),
        FCategory("Salah", "নামায", "নামায"),
        FCategory("Jumu'ah & Eid", "জুমা ও ঈদ", "জুমা ঈদের নামায"),
        FCategory("Fasting", "রোযা", "রোযা"),
        FCategory("Zakat & Sadaqah", "যাকাত ও সদকা", "যাকাত"),
        FCategory("Hajj & Umrah", "হজ্জ ও উমরা", "হজ্জ উমরা"),
        FCategory("Qurbani", "কুরবানী", "কুরবানী"),
        FCategory("Marriage", "বিবাহ", "বিবাহ নিকাহ"),
        FCategory("Divorce", "তালাক", "তালাক"),
        FCategory("Family & Parents", "পরিবার ও পিতা-মাতা", "পিতা মাতার হক"),
        FCategory("Women", "নারী", "মহিলাদের মাসআলা হায়েয"),
        FCategory("Trade & Dealings", "ব্যবসা ও লেনদেন", "ব্যবসা লেনদেন"),
        FCategory("Interest & Banking", "সুদ ও ব্যাংক", "সুদ ব্যাংক"),
        FCategory("Inheritance", "মীরাস", "মীরাস সম্পত্তি বণ্টন"),
        FCategory("Halal & Haram", "হালাল ও হারাম", "হালাল হারাম খাবার"),
        FCategory("Dress & Purdah", "পোশাক ও পর্দা", "পর্দা পোশাক"),
        FCategory("Janazah", "জানাযা ও দাফন", "জানাযা দাফন"),
        FCategory("Masjid & Madrasa", "মসজিদ ও মাদরাসা", "মসজিদ মাদরাসা"),
        FCategory("Quran & Dua", "কুরআন ও দুআ", "কুরআন তিলাওয়াত দুআ"),
        FCategory("Oaths & Vows", "কসম ও মান্নত", "কসম মান্নত"),
        FCategory("Modern issues", "আধুনিক মাসআলা", "মোবাইল ইন্টারনেট ছবি ভিডিও")
    )
}
