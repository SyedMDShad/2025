package com.shad.photosearch

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/**
 * Pictures that find their place by themselves: some by their folder, some by the words that the app has read in them already.
 * Nothing is moved on the phone, and what the owner decides about a picture always wins.
 */
object Groups {
    class G(val key: String, val name: String, val icon: String, /** by the words inside */ val words: Boolean)
    val ALL = listOf(G("g:docs", "Documents", "doc", true), G("g:nid", "National ID", "notiflog", true), G("g:passport", "Passport", "vault", true), G("g:medical", "Medical", "plus", true), G("g:codes", "QR and barcodes", "code", false), G("g:cctv", "CCTV", "video", false), G("g:records", "Screen recordings", "recorder", false))
    fun of(k: String) = ALL.firstOrNull { it.key == k }
    private val sp get() = Api.sp
    private fun ids(k: String): Set<Long> = (sp.getStringSet(k, null) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()
    private fun put(k: String, s: Set<Long>) = sp.edit().putStringSet(k, s.map { it.toString() }.toSet()).apply()
    fun move(l: List<Media>, key: String, into: Boolean) { val i = l.map { it.id }.toSet(); if (into) { put("in$key", ids("in$key") + i); put("out$key", ids("out$key") - i) } else { put("out$key", ids("out$key") + i); put("in$key", ids("in$key") - i) }; Lib.sort() }
    /** folders the owner added to CCTV */
    fun cctv(b: Long) = b.toString() in (sp.getStringSet("cctv_dirs", null) ?: emptySet())
    fun cctvFlip(b: String) { val s = (sp.getStringSet("cctv_dirs", null) ?: emptySet()).toMutableSet(); if (!s.remove(b)) s += b; sp.edit().putStringSet("cctv_dirs", s).apply(); Lib.sort() }
    private val CAM = listOf("cctv", "hik-connect", "hikconnect", "hik connect", "hikvision", "ezviz", "ivms"); private val REC = listOf("screen recording", "screenrecord", "screen record", "screen_record", "screenrecorder")

    @Volatile private var found: Map<String, Set<Long>> = emptyMap(); private var stamp = ""
    fun list(key: String, all: List<Media>): List<Media> { val plus = ids("in$key"); val minus = ids("out$key"); val f = found[key] ?: emptySet()
        return all.filter { m -> m.id !in minus && (m.id in plus || when (key) { "g:cctv" -> cctv(m.bucket) || m.folder.lowercase().let { p -> CAM.any { it in p } }; "g:records" -> m.video && (m.folder.lowercase().let { p -> REC.any { it in p } } || m.name.startsWith("screen_recording", true) || m.name.startsWith("screenrecord", true)); else -> m.id in f }) } }

    /** Latin words must stand alone ("ecg" is not in "decgh"); Bengali ones may carry an ending */
    private class Words(vararg l: String) { /* written the way the read text is kept, or letters like য় never match */ private val w = l.map { Db.norm(it) }; private val latin = w.filter { it[0] < '\u0980' }.map { it to Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])") }; private val other = w.filter { it[0] >= '\u0980' }
        fun many(t: String) = latin.count { (k, r) -> k in t && r.containsMatchIn(t) } + other.count { it in t }; fun any(t: String) = other.any { it in t } || latin.any { (k, r) -> k in t && r.containsMatchIn(t) } }
    private val MED = Words("prescription", "patient", "hospital", "clinic", "diagnostic", "pathology", "tablet", "tablets", "capsule", "capsules", "syrup", "dosage", "mbbs", "fcps", "haemoglobin", "hemoglobin", "blood group", "specimen", "ultrasonogram", "x-ray", "ecg", "radiology", "serum", "creatinine", "glucose", "medical college", "রোগী", "হাসপাতাল", "ডাক্তার", "ক্লিনিক", "ডায়াগনস্টিক", "প্রেসক্রিপশন", "চিকিৎস", "ঔষধ", "ওষুধ", "রক্তের", "ট্যাবলেট")
    private val PAPER = Words("certificate", "invoice", "application", "agreement", "receipt", "statement", "memo", "ref no", "signature", "to whom it may concern", "subject", "dear sir", "sincerely", "examination", "registration no", "account no", "account number", "government of", "authorized", "authorised", "dated", "total amount", "quantity", "applicant", "roll no", "terms and conditions", "page", "chapter", "স্বাক্ষর", "বরাবর", "বিষয়", "তারিখ", "সনদ", "আবেদন", "রসিদ", "ঠিকানা", "রেজি", "ক্রমিক", "মোট", "টাকা", "পরীক্ষা", "নিবেদক", "প্রতিষ্ঠান", "জনাব", "অধ্যায়", "পৃষ্ঠা")
    private val BORN = Words("date of birth", "জন্ম তারিখ", "blood group", "father", "পিতা", "mother", "মাতা"); private val PASS = Words("passport", "পাসপোর্ট"); private val PASS2 = Words("nationality", "place of birth", "date of expiry", "issuing authority", "personal no", "জাতীয়তা"); private val NID = Words("national id", "জাতীয় পরিচয়", "nid no", "nid card"); private val LAND = Words("people's republic of bangladesh", "গণপ্রজাতন্ত্রী বাংলাদেশ"); private val ID = Words("id no", "nid", "আইডি"); private val MRZ = Regex("p<[a-z]{3}[a-z<]{5}")
    /** Words that somebody wrote. A reader that looks at leaves or a carpet also gives "words", but they are short, broken and full of signs. */
    fun real(t: String): Pair<Int, Int> { var good = 0; var all = 0; for (w in t.split(' ')) { if (w.isEmpty()) continue; all++; val x = w.trim { !it.isLetter() && it.code !in 0x0980..0x09FF }; if (x.length !in 3..18) continue
            val latin = x.all { it in 'a'..'z' || it == '\'' || it == '-' } && x.any { it in "aeiouy" } && (2 until x.length).none { x[it] == x[it - 1] && x[it] == x[it - 2] }; val bengali = x.all { it.code in 0x0980..0x09FF } && x.count { it.isLetter() } >= 2; if (latin || bengali) good++ }; return good to all }
    /** [t]: small letters, one space between words. Documents are only proposed here; whether the picture is paper is looked up after it. */
    fun sort(t: String): List<String> { val out = ArrayList<String>(); val person = BORN.any(t)
        if (MRZ.containsMatchIn(t) || PASS.any(t) && PASS2.any(t)) out += "g:passport" else if (NID.any(t) && person || LAND.any(t) && ID.any(t) && person) out += "g:nid"
        if (MED.many(t) >= 2) out += "g:medical"
        if (out.isEmpty()) { val (good, all) = real(t); if (good >= 30 && good * 2 >= all) { val p = PAPER.many(t); if (p >= 3 || p >= 2 && good >= 55 || p >= 1 && good >= 110) out += "g:docs" } }
        return out }
    /** the picture has to look like paper as well, and must not be a photo of somebody */
    fun isPaper(share: Int, face: Float) = share >= 52 && face < 0.045f
    /** Goes through the words that are there. A picture that could be a document is looked at once, small, and the answer is kept. */
    fun look(c: Context) { val app = c.applicationContext; Paper.line.execute { try { val d = Db.get(app); val now = "${d.count("en<>0 AND gone=0")}#${d.count("bn<>0 AND gone=0")}#${d.count("code=2 AND gone=0")}#${Lib.version0}"; if (now == stamp || !Lib.ready) return@execute
            val by = HashMap<Long, Media>(); for (m in Lib.open()) if (!m.video && !Lib.shot(m)) by[m.id] = m; val o = HashMap<String, HashSet<Long>>(); val ask = ArrayList<Media>()
            d.words { uri, text -> val m = uri.substringAfterLast('/').toLongOrNull()?.let { by[it] }; if (m != null) for (k in sort(Db.norm(text))) if (k == "g:docs") ask += m else o.getOrPut(k) { HashSet() } += m.id }
            for (u in d.withCode()) u.substringAfterLast('/').toLongOrNull()?.let { o.getOrPut("g:codes") { HashSet() } += it }
            val face = People.biggest(app); val docs = HashSet<Long>(); fun put() { val n = HashMap<String, Set<Long>>(o); n["g:docs"] = HashSet(docs); if (n != found) { found = n; Lib.sort() } }
            val later = ArrayList<Media>(); for (m in ask) { val s = Paper.known(app, m); if (s == null) later += m else if (isPaper(s, face[m.id] ?: 0f)) docs += m.id }; put()
            for ((i, m) in later.withIndex()) { if (isPaper(Paper.look(app, m), face[m.id] ?: 0f)) docs += m.id; if (i % 400 == 399) { Paper.save(app); put() } }; Paper.save(app); put(); stamp = now } catch (_: Exception) { } } }
}

/** a sign in place of a picture, as big as the pictures beside it */
private fun sign(a: MainActivity, icon: String): View = if (Boxy.on) android.widget.FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 104), Ui.dp(a, 104)); background = Ui.glass(a, 22); addView(IconView(a, icon, Boxy.ink(icon), 44), android.widget.FrameLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44), android.view.Gravity.CENTER)) } else iconTile(a, icon, Ui.accent, 104).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }

/** the groups as small pictures in one row; a group without pictures does not show */
fun groupRow(a: MainActivity): View? { val l = Groups.ALL.map { it to (Lib.album(it.key)?.items ?: emptyList()) }.filter { it.second.isNotEmpty() }; val folk = People.shown().map { it.first }; val who = folk.firstOrNull(); if (l.isEmpty() && who == null && !People.on) return null
    return vbox(a).apply { addView(Ui.label(a, "Sorted by itself", 18f, Ui.text, true).apply { typeface = Ui.head; setPadding(Ui.dp(a, 6), Ui.dp(a, 16), 0, Ui.dp(a, 10)) }); addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(LinearLayout(a).apply { addView(vbox(a).apply { setPadding(Ui.dp(a, 5), 0, Ui.dp(a, 5), 0); addView(if (who == null) sign(a, "people") else People.nine(a, folk, 104)); addView(Ui.label(a, "People", 13f, Ui.text, true).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }); addView(Ui.label(a, if (who == null) "By face" else "%,d".format(java.util.Locale.ENGLISH, folk.size), 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { a.open("People", PeoplePage(a)) } })
        for ((g, x) in l) addView(vbox(a).apply { setPadding(Ui.dp(a, 5), 0, Ui.dp(a, 5), 0); val hide = g.key == "g:nid" || g.key == "g:passport" || g.key == "g:medical"
        // papers with private things on them show only their sign here, never the picture itself
        addView(if (hide) sign(a, g.icon) else cover(a, x[0], 104, 22).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }); addView(Ui.label(a, g.name, 13f, Ui.text, true).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0); maxLines = 1 }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, x.size), 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(g.name, AlbumPage(a, g.key, g.name)) } }) }) }) } }

fun groupMenu(a: MainActivity, key: String) { val g = Groups.of(key) ?: return; val l = Lib.album(key)?.items ?: emptyList(); Sheet(a, g.name, "${n(l.size)}, ${Lib.size(l)}").apply {
    if (key == "g:cctv") row("folder", "Add or remove folders") { val s = Sheet(a, "CCTV folders"); for (x in Lib.albums.filter { !it.locked }) s.box.addView(optRow(a, x.name, "${x.items.size}", SwitchView(a, Groups.cctv(x.key.toLong())) { on -> if (on != Groups.cctv(x.key.toLong())) Groups.cctvFlip(x.key) })); s.show() }
    if (g.words) row("lock", "Hide all in Private", "Only you see them, behind your PIN") { if (l.isNotEmpty()) Sheet(a, "Hide ${n(l.size)}?", "Look through the group first. A picture can be in it by mistake.").apply { buttons("Hide all") { Act.hide(a, l) { if (a.depth > 1) a.pop() }; true } }.show() }
    row("info", if (g.words) "Found by the words in the picture" else if (key == "g:codes") "Found while the phone charges" else "Found by its folder", "Wrong one? Select it, More, Take out of this group") { } }.show() }
