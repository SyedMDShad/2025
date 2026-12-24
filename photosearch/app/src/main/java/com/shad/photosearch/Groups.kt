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

    private val MED = listOf("prescription", "patient", "hospital", "clinic", "diagnostic", "pathology", "tablet", "capsule", "syrup", "dosage", "mbbs", "fcps", "haemoglobin", "hemoglobin", "blood group", "specimen", "ultrasonogram", "x-ray", "ecg", "radiology", "serum", "creatinine", "glucose", "medical college", "রোগী", "হাসপাতাল", "ডাক্তার", "ক্লিনিক", "ডায়াগনস্টিক", "প্রেসক্রিপশন", "চিকিৎস", "ঔষধ", "ওষুধ", "রক্তের", "ট্যাবলেট")
    private val PAPER = listOf("certificate", "invoice", "application", "agreement", "receipt", "statement", "memo", "ref:", "ref no", "signature", "to whom it may concern", "subject:", "dear sir", "examination", "registration no", "account no", "government of", "স্বাক্ষর", "বরাবর", "বিষয়", "তারিখ", "সনদ", "আবেদন", "রসিদ", "ঠিকানা", "মাদ্রাসা", "বিদ্যালয়", "প্রতিষ্ঠান", "জনাব")
    /** [t]: small letters, one space between words */
    fun sort(t: String): List<String> { val out = ArrayList<String>(); fun has(vararg w: String) = w.any { it in t }
        fun many(l: List<String>) = l.count { it in t }
        val person = has("date of birth", "জন্ম তারিখ", "blood group", "father", "পিতা", "mother", "মাতা")
        if (Regex("p<[a-z]{3}[a-z<]{5}").containsMatchIn(t) || has("passport", "পাসপোর্ট") && has("nationality", "place of birth", "date of expiry", "issuing authority", "personal no", "জাতীয়তা")) out += "g:passport"
        else if (has("national id", "জাতীয় পরিচয়", "nid no", "nid card") && person || has("people's republic of bangladesh", "গণপ্রজাতন্ত্রী বাংলাদেশ") && has("id no", "nid", "আইডি") && person) out += "g:nid"
        if (many(MED) >= 2) out += "g:medical"
        val words = t.split(" ").count { it.length > 1 }; if (out.isEmpty() && words >= 25 && (many(PAPER) >= 2 || words >= 130)) out += "g:docs"
        return out }
    /** goes through the words that are there; no picture is opened for it */
    fun look(c: Context) { val app = c.applicationContext; Notes.line.execute { try { val d = Db.get(app); val now = "${d.count("en<>0 AND gone=0")}#${d.count("bn<>0 AND gone=0")}#${d.count("code=2 AND gone=0")}#${Lib.version0}"; if (now == stamp || !Lib.ready) return@execute
            val shots = Lib.open().filter { Lib.shot(it) || it.video }.map { it.id }.toSet(); val o = HashMap<String, HashSet<Long>>()
            d.words { uri, text -> val id = uri.substringAfterLast('/').toLongOrNull(); if (id != null && id !in shots) for (k in sort(Db.norm(text))) o.getOrPut(k) { HashSet() } += id }
            for (u in d.withCode()) u.substringAfterLast('/').toLongOrNull()?.let { o.getOrPut("g:codes") { HashSet() } += it }; stamp = now; if (o != found) { found = o; Lib.sort() } } catch (_: Exception) { } } }
}

/** the groups as small pictures in one row; a group without pictures does not show */
fun groupRow(a: MainActivity): View? { val l = Groups.ALL.map { it to (Lib.album(it.key)?.items ?: emptyList()) }.filter { it.second.isNotEmpty() }; val who = People.shown().firstOrNull()?.first; if (l.isEmpty() && who == null && !People.on) return null
    return vbox(a).apply { addView(Ui.label(a, "Sorted by itself", 18f, Ui.text, true).apply { typeface = Ui.head; setPadding(Ui.dp(a, 6), Ui.dp(a, 16), 0, Ui.dp(a, 10)) }); addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(LinearLayout(a).apply { addView(vbox(a).apply { setPadding(Ui.dp(a, 5), 0, Ui.dp(a, 5), 0); addView(if (who == null) iconTile(a, "people", Ui.accent, 104).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 } else People.round(a, who.face, 104)); addView(Ui.label(a, "People", 13f, Ui.text, true).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0) }); addView(Ui.label(a, if (who == null) "By face" else "%,d".format(java.util.Locale.ENGLISH, People.shown().size), 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { a.open("People", PeoplePage(a)) } })
        for ((g, x) in l) addView(vbox(a).apply { setPadding(Ui.dp(a, 5), 0, Ui.dp(a, 5), 0); val hide = g.key == "g:nid" || g.key == "g:passport" || g.key == "g:medical"
        // papers with private things on them show only their sign here, never the picture itself
        addView(if (hide) iconTile(a, g.icon, Ui.accent, 104).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 } else cover(a, x[0], 104, 22).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = 0 }); addView(Ui.label(a, g.name, 13f, Ui.text, true).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 8), 0, 0); maxLines = 1 }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, x.size), 12f, Ui.muted).apply { setPadding(Ui.dp(a, 3), Ui.dp(a, 3), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { a.open(g.name, AlbumPage(a, g.key, g.name)) } }) }) }) } }

fun groupMenu(a: MainActivity, key: String) { val g = Groups.of(key) ?: return; val l = Lib.album(key)?.items ?: emptyList(); Sheet(a, g.name, "${n(l.size)}, ${Lib.size(l)}").apply {
    if (key == "g:cctv") row("folder", "Add or remove folders") { val s = Sheet(a, "CCTV folders"); for (x in Lib.albums.filter { !it.locked }) s.box.addView(optRow(a, x.name, "${x.items.size}", SwitchView(a, Groups.cctv(x.key.toLong())) { on -> if (on != Groups.cctv(x.key.toLong())) Groups.cctvFlip(x.key) })); s.show() }
    if (g.words) row("lock", "Hide all in Private", "Only you see them, behind your PIN") { if (l.isNotEmpty()) Sheet(a, "Hide ${n(l.size)}?", "Look through the group first. A picture can be in it by mistake.").apply { buttons("Hide all") { Act.hide(a, l) { if (a.depth > 1) a.pop() }; true } }.show() }
    row("info", if (g.words) "Found by the words in the picture" else if (key == "g:codes") "Found while the phone charges" else "Found by its folder", "Wrong one? Select it, More, Take out of this group") { } }.show() }
