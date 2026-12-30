package com.shad.photosearch

import android.content.Context
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Soundtracks for the video studio, by mood. All of them were made for this app by photosearch/pack/tunes/make.py, so nobody else has a right to them. Each is fetched once from our own place on GitHub and stays. */
object Tunes { class One(val group: String, val id: String, val name: String, val ms: Long, val size: Long, val sum: String)
    private const val FROM = "https://raw.githubusercontent.com/SyedMDShad/2025/95a9bf4f8468c7b01cbb7394c540b38dd685d516/photosearch/pack/tunes/"
    val ALL = listOf(
        One("Happy", "sunny", "Sunny road", 51428, 759095, "a622c2fa48276afefb0f3e33bb0760dad598914ab74fffbcacdc68fb4e5276a2"),
        One("Happy", "picnic", "Picnic", 54193, 800478, "1a38c9f82e7d6809c19978696bd487d86e6685b479b6a46da86e7d98022a7f5c"),
        One("Calm", "morning", "First light", 53333, 757563, "42413166c84d2bed10d134680a6fecf21f3e8573bb632a7502d49eadaca2a76c"),
        One("Calm", "still", "Still water", 56000, 796207, "26699bbef9bf75c0a06062a61d498f4f9a2f61052001cdaeb496689c1b60bac4"),
        One("Hopeful", "rise", "Rising up", 60000, 855310, "31ee3fe2ad3274c42fd159333e9e92ea1065b84f6b1d90e68391ef77ec165f63"),
        One("Hopeful", "road", "Long road", 55384, 799260, "20ae94b2e99061eaf52f48b29d3923ccc9d5b1d1bf9baa0e4b269bca86046249"),
        One("Story", "tale", "Old tale", 41538, 592038, "e578216d1b43b6a60acb8fd6b04c499f391c26756d048ba27a1838ba06c6cdbd"),
        One("Story", "secret", "Secret", 54857, 779590, "547efb643ced3933b78b8dc363d4efc0dc688c7591d221093be57af0111dee37"),
        One("Sad", "rainy", "Window", 60000, 852390, "6b4401bb5f2158ea13aa366e8c2b62b6614e88848f59f2fbf6104eb2108f813d"),
        One("Sad", "letter", "Last letter", 57931, 823123, "4561efcf4a5bd635fbb1eec0be431d865177fc6abc22fc2fd49ea0908fa38c11"),
        One("Energetic", "go", "Full speed", 60000, 884300, "1a41f2b820f78b06da7bdfb407a98979490c73652bc531513993f5afb70239bd"),
        One("Energetic", "drums", "Drums only", 57600, 824546, "665522105c5b927d63ba1e1be2a69f4545e695258adf8a8e90ed671c56044408"),
        One("Nature, no music", "rain", "Rain", 50000, 711062, "fd6bed0ae84708492de101a9613eae47fa605597544b6e5e695ea617ef611e55"),
        One("Nature, no music", "sea", "Sea", 50000, 711004, "52b4937bc1d8402905465059abfcb97e451d1fe4214a1bbc890414ab83309944"),
        One("Nature, no music", "wind", "Wind", 50000, 710504, "a73c43b5344a2e20f8accb6d334e4649c5ddba59146dec3d97dcdbd1cf72e9e9"),
        One("Nature, no music", "stream", "Stream", 50000, 710890, "85ee7d62b00255157b199165d0641e84a33e9743887b291f8073f048ec839c9e"),
        One("Nature, no music", "birds", "Birds", 50000, 714205, "1a9c7dc7d32550ee6556abf08e9df995acf9071108c5eca234458ef2d1d4981c"),
        One("Nature, no music", "night", "Night", 50000, 714660, "664a109b8773a475eab97cafb5402794cefa7f575ec934b09a9d37c36da57fff"))
    fun file(c: Context, o: One) = File(File(c.filesDir, "m/tunes"), "${o.id}.m4a")
    fun has(c: Context, o: One) = file(c, o).length() == o.size
    @Volatile private var coming = emptySet<String>()
    /** one after the other; [step] is told on the page after each, with what went wrong or nothing */
    fun get(c: Context, l: List<One>, step: (String) -> Unit) { val app = c.applicationContext; val want = l.filter { !has(app, it) && it.id !in coming }; if (want.isEmpty()) { step(""); return }; coming = coming + want.map { it.id }; bg { var bad = ""; for (o in want) { if (bad.isEmpty()) bad = try { fetch(app, o); "" } catch (e: Exception) { android.util.Log.w("SyedGallery", "tune", e); if (e is java.io.IOException) "The internet stopped. Touch it again to go on." else e.message ?: "It could not be fetched" }; coming = coming - o.id; val t = bad; ui { step(t) } } } }
    private fun fetch(c: Context, o: One) { val f = file(c, o); f.parentFile!!.mkdirs(); if (f.parentFile!!.usableSpace < (50L shl 20)) error("The phone is almost full"); val t = File(f.path + ".new"); val h = URL(FROM + o.id + ".m4a").openConnection() as HttpURLConnection; h.connectTimeout = 20_000; h.readTimeout = 30_000; val d = MessageDigest.getInstance("SHA-256")
        try { if (h.responseCode != 200) error("The file could not be reached (${h.responseCode}). Try again later."); var n = 0L; h.inputStream.use { i -> t.outputStream().use { q -> val b = ByteArray(1 shl 15); while (true) { val k = i.read(b); if (k < 0) break; n += k; if (n > o.size) break; q.write(b, 0, k); d.update(b, 0, k) } } }; if (n < o.size) throw java.io.IOException("short"); if (n != o.size || d.digest().joinToString("") { "%02x".format(it) } != o.sum) error("The file came in wrong. Try again."); if (!t.renameTo(f)) error("There is not enough space on the phone") } finally { h.disconnect(); t.delete() } }

    fun pick(a: Host, then: (Tune) -> Unit) { val s = Sheet(a, "Soundtracks", "Made for this app. Each is downloaded once and then works without internet."); val list = vbox(a); val err = Ui.label(a, "", 13f, Ui.bad); s.box.addView(err); s.box.addView(list); var p: ExoPlayer? = null; var now = ""
        fun hear(o: One) { if (now == o.id) { p?.pause(); now = ""; return }; now = o.id; val x = p ?: ExoPlayer.Builder(a).build().also { p = it }; x.setMediaItem(MediaItem.fromUri(Uri.fromFile(file(a, o)))); x.prepare(); x.play() }
        fun draw() { list.removeAllViews(); val rest = ALL.filter { !has(a, it) }; if (rest.isNotEmpty()) list.addView(Ui.button(a, if (coming.isNotEmpty()) "Downloading, ${coming.size} to go" else "Download all, ${Tools.size(rest.sumOf { it.size })}", false) { err.text = ""; get(a, ALL) { err.text = it; draw() }; draw() })
            for ((g, l) in ALL.groupBy { it.group }) { list.addView(partHead(a, g)); for (o in l) { val here = has(a, o); list.addView(hbox(a).apply { setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4)); val round = FrameLayout(a).apply { background = Ui.roundBg(a, Look.alpha(Ui.text, 0x12), 99, 0); addView(IconView(a, if (!here) "download" else if (now == o.id) "pause" else "play", Ui.text, 19), FrameLayout.LayoutParams(Ui.dp(a, 19), Ui.dp(a, 19), Gravity.CENTER)); contentDescription = (if (!here) "Download " else if (now == o.id) "Stop " else "Listen to ") + o.name; isFocusable = true; Ui.pressable(this); setOnClickListener { err.text = ""; if (here) hear(o) else get(a, listOf(o)) { e -> err.text = e; if (e.isEmpty() && s.d.isShowing) hear(o); draw() }; draw() } }; addView(round, LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44)))
                addView(vbox(a).apply { setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0); addView(Ui.label(a, o.name, 15f, Ui.text, true)); addView(Ui.label(a, if (o.id in coming) "Downloading…" else Media.clock(o.ms) + if (here) "" else "  ·  " + Tools.size(o.size), 12.5f, Ui.muted)) }, LinearLayout.LayoutParams(0, -2, 1f)); if (here) addView(Ui.chip(a, "Use", false) { s.close(); then(Tune(Uri.fromFile(file(a, o)).toString(), o.name, o.ms)) }) }) } } }
        s.d.setOnDismissListener { p?.release(); p = null }; draw(); s.show() }
}
