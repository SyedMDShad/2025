package com.shad.photosearch

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** The way to the web for a link the owner gives, and only for that. The app as a whole trusts no website but those in res/xml/net.xml, so its libraries stay shut in; here the phone's own list of trusted certificates is used by hand, with the full check of each site. */
object Web {
    const val AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    /** the page on which the link was found; many sites give the film only to somebody who comes from there */
    @Volatile var from = ""
    private val safe by lazy { val all = KeyStore.getInstance("AndroidCAStore").apply { load(null) }; val own = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }; for (n in all.aliases()) if (n.startsWith("system:")) own.setCertificateEntry(n, all.getCertificate(n)); val t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(own) }; SSLContext.getInstance("TLS").apply { init(null, t.trustManagers, null) }.socketFactory }
    fun open(u: String, headers: Map<String, String> = emptyMap(), way: String = "GET"): HttpURLConnection { var at = u; for (hop in 0..9) { val x = URL(at); if (x.protocol != "http" && x.protocol != "https") throw java.io.IOException("This is not a web address"); val c = x.openConnection() as HttpURLConnection; if (c is HttpsURLConnection) c.sslSocketFactory = safe
            c.connectTimeout = 15_000; c.readTimeout = 25_000; c.instanceFollowRedirects = false; c.requestMethod = way; c.setRequestProperty("User-Agent", AGENT); c.setRequestProperty("Accept-Encoding", "identity"); if (from.isNotEmpty()) c.setRequestProperty("Referer", from); for ((k, v) in headers) c.setRequestProperty(k, v)
            val k = c.responseCode; if (k in 300..399 && k != 304) { val to = c.getHeaderField("Location"); c.disconnect(); at = URL(x, to ?: throw java.io.IOException("The site sends nowhere")).toString() } else return c }
        throw java.io.IOException("The site sends in a circle") }
}

/** reads a film from the web for the player, also from its middle */
@OptIn(UnstableApi::class)
class WebSource : BaseDataSource(true), HttpDataSource {
    private var c: HttpURLConnection? = null; private var i: InputStream? = null; private var left = C.LENGTH_UNSET.toLong(); private var begun = false; private val extra = HashMap<String, String>()
    override fun open(s: DataSpec): Long { transferInitializing(s); val h = HashMap(extra); h.putAll(s.httpRequestHeaders); if (s.position > 0 || s.length != C.LENGTH_UNSET.toLong()) h["Range"] = "bytes=${s.position}-" + if (s.length != C.LENGTH_UNSET.toLong()) "${s.position + s.length - 1}" else ""
        val x = try { Web.open(s.uri.toString(), h) } catch (e: java.io.IOException) { throw HttpDataSource.HttpDataSourceException.createForIOException(e, s, HttpDataSource.HttpDataSourceException.TYPE_OPEN) }; c = x; val k = x.responseCode
        if (k !in 200..299) { val e = if (k == 416) DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) else null; val f = x.headerFields.filterKeys { it != null }; x.disconnect(); c = null; throw HttpDataSource.InvalidResponseCodeException(k, x.responseMessage, e, f, s, ByteArray(0)) }
        val inn = x.inputStream; i = inn; if (k == 200 && s.position > 0) { var n = s.position; val b = ByteArray(16384); while (n > 0) { val r = inn.read(b, 0, minOf(n, b.size.toLong()).toInt()); if (r < 0) throw HttpDataSource.HttpDataSourceException(s, PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE, HttpDataSource.HttpDataSourceException.TYPE_OPEN); n -= r } }
        val all = x.contentLengthLong; left = if (s.length != C.LENGTH_UNSET.toLong()) s.length else if (all < 0) C.LENGTH_UNSET.toLong() else if (k == 200) all - s.position else all; begun = true; transferStarted(s); return left }
    override fun read(b: ByteArray, o: Int, n: Int): Int { if (n == 0) return 0; if (left == 0L) return C.RESULT_END_OF_INPUT; val m = if (left < 0) n else minOf(left, n.toLong()).toInt(); val r = try { i!!.read(b, o, m) } catch (e: java.io.IOException) { throw HttpDataSource.HttpDataSourceException.createForIOException(e, DataSpec(getUri() ?: Uri.EMPTY), HttpDataSource.HttpDataSourceException.TYPE_READ) }; if (r < 0) return C.RESULT_END_OF_INPUT; if (left > 0) left -= r; bytesTransferred(r); return r }
    override fun getUri(): Uri? = c?.url?.toString()?.let { Uri.parse(it) }
    override fun getResponseHeaders(): Map<String, List<String>> = c?.headerFields?.filterKeys { it != null } ?: emptyMap()
    override fun getResponseCode() = try { c?.responseCode ?: -1 } catch (_: Exception) { -1 }
    override fun setRequestProperty(name: String, value: String) { extra[name] = value }
    override fun clearRequestProperty(name: String) { extra -= name }
    override fun clearAllRequestProperties() = extra.clear()
    override fun close() { try { c?.disconnect() } catch (_: Exception) { }; try { i?.close() } catch (_: Exception) { }; c = null; i = null; if (begun) { begun = false; transferEnded() } }
    object Maker : DataSource.Factory { override fun createDataSource(): DataSource = WebSource() }
}

/** Finds the film behind a link: the file itself, a stream, a list of channels, or a page with a film in it. */
object Links {
    class Film(val name: String, val url: String, val mime: String = "", val page: String = "")
    const val HLS = "application/x-mpegURL"; const val DASH = "application/dash+xml"
    private val ENDS = "mp4|m4v|mkv|webm|mov|avi|ts|flv|3gp|mpg|mpeg|ogv|m3u8|mpd|mp3|m4a|aac|flac|wav|ogg|opus"
    /** the first web address in a text, also without https in front */
    fun address(s: String): String? { Regex("(?i)https?://[^\\s\"'<>]+").find(s)?.let { return it.value.trimEnd('.', ',', ')', ';') }; val t = s.trim(); return if (Regex("(?i)^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/\\S*)?$").matches(t)) "https://$t" else null }
    fun mime(u: String, type: String = ""): String { val p = u.substringBefore('?').substringBefore('#').lowercase(); val t = type.lowercase(); return when { "mpegurl" in t || p.endsWith(".m3u8") -> HLS; "dash+xml" in t || p.endsWith(".mpd") -> DASH; else -> "" } }
    fun title(u: String): String = try { java.net.URLDecoder.decode(u.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').replace("+", "%2B"), "UTF-8").ifEmpty { URL(u).host } } catch (_: Exception) { "Online video" }
    /** the file behind the share page of Google Drive or Dropbox */
    fun direct(u: String): String { Regex("drive\\.google\\.com/(?:file/d/|open\\?id=|uc\\?.*?id=)([\\w-]{10,})").find(u)?.let { return "https://drive.usercontent.google.com/download?id=${it.groupValues[1]}&export=download&confirm=t" }; if (Regex("^https?://(www\\.)?dropbox\\.com/").containsMatchIn(u)) return if ("dl=0" in u) u.replace("dl=0", "dl=1") else if ("dl=1" in u) u else u + (if ('?' in u) "&" else "?") + "dl=1"; return u }
    private val SHUT = listOf("youtube.com" to "YouTube", "youtu.be" to "YouTube", "netflix.com" to "Netflix", "primevideo.com" to "Prime Video", "disneyplus.com" to "Disney+", "hoichoi.tv" to "Hoichoi", "chorki.com" to "Chorki")
    private fun clean(s: String) = s.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&").replace("&#x2F;", "/").trim()
    /** a list of channels as many sites give them */
    fun channels(t: String, base: String): List<Film> { val out = ArrayList<Film>(); var name = ""; for (r in t.split('\n')) { val x = r.trim(); if (x.startsWith("#EXTINF")) name = x.substringAfterLast(',', "").trim() else if (x.isNotEmpty() && !x.startsWith("#")) { val u = try { URL(URL(base), x).toString() } catch (_: Exception) { continue }; out += Film(name.ifEmpty { title(u) }, u, mime(u)); name = "" } }; return out }
    /** the films a page holds */
    fun inPage(h: String, base: String): List<Film> { fun g(r: String) = Regex(r, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val name = (g("<meta[^>]+(?:property|name)=[\"']og:title[\"'][^>]*content=[\"']([^\"']+)").find(h)?.groupValues?.get(1) ?: g("<title[^>]*>(.*?)</title>").find(h)?.groupValues?.get(1) ?: "").let { clean(it).replace("&#39;", "'").replace("&quot;", "\"") }.trim().take(120)
        val l = LinkedHashSet<String>(); fun add(x: String) { val c = clean(x); if (c.isEmpty() || c.startsWith("blob:") || c.startsWith("data:")) return; try { val u = URL(URL(base), c).toString(); if (u.startsWith("http")) l += u } catch (_: Exception) { } }
        for (m in g("<meta[^>]+(?:property|name)=[\"'](?:og:video(?::secure_url|:url)?|twitter:player:stream)[\"'][^>]*content=[\"']([^\"']+)").findAll(h)) { val v = m.groupValues[1]; if (Regex("(?i)\\.($ENDS)(\\?|$)").containsMatchIn(clean(v))) add(v) }
        for (m in g("<(?:video|source)[^>]+src=[\"']([^\"']+)").findAll(h)) if (!Regex("(?i)\\.(jpe?g|png|webp|avif|gif|svg)(\\?|$)").containsMatchIn(m.groupValues[1])) add(m.groupValues[1]); for (m in g("\"contentUrl\"\\s*:\\s*\"([^\"]+)").findAll(h)) if (Regex("(?i)\\.($ENDS)(\\?|$)").containsMatchIn(clean(m.groupValues[1]))) add(m.groupValues[1])
        for (m in g("https?:(?:\\\\?/){2}[^\\s\"'<>()]+?\\.(?:mp4|m3u8|webm|mkv|mpd)(?:\\?[^\\s\"'<>()\\\\]*)?").findAll(h)) add(m.value)
        // the same film as mp4 and as webm or ogg is one film
        val seen = HashSet<String>(); l.removeAll { u -> val e = Regex("(?i)\\.(mp4|m4v|webm|ogv|ogg)(?=\\?|$)").find(u); e != null && !seen.add(u.substring(0, e.range.first)) }
        return l.take(40).mapIndexed { i, u -> Film(if (l.size == 1) name.ifEmpty { title(u) } else title(u).let { t -> if (t.length > 4) t else "${name.ifEmpty { "Video" }} ${i + 1}" }, u, mime(u), base) } }
    private fun frames(h: String, base: String) = Regex("(?i)<iframe[^>]+src=[\"']([^\"']+)").findAll(h).mapNotNull { try { URL(URL(base), clean(it.groupValues[1])).toString() } catch (_: Exception) { null } }.filter { it.startsWith("http") }.take(4).toList()
    /** what can be played behind this address; throws with words for the owner */
    fun look(link: String, deep: Int = 0, page: String = ""): List<Film> { val host = try { URL(link).host.lowercase().removePrefix("www.").removePrefix("m.") } catch (_: Exception) { error("This is not a web address") }; SHUT.firstOrNull { host == it.first || host.endsWith("." + it.first) }?.let { error("${it.second} gives its videos only to its own app. Give the link of a video file or of a page that shows the video itself.") }
        val u = direct(link); Web.from = page; val c = try { Web.open(u, mapOf("Range" to "bytes=0-1500000")) } catch (e: java.net.UnknownHostException) { error("This site was not found. Is the internet on?") } catch (e: java.net.SocketTimeoutException) { error("The site does not answer") } catch (e: javax.net.ssl.SSLException) { error("The site has no safe connection") }
        try { val k = c.responseCode; val at = c.url.toString(); if (k == 416) return listOf(Film(title(u), u, mime(at), page)); if (k !in 200..299) error(when (k) { 404, 410 -> "There is nothing at this address any more"; 401, 403 -> "The site does not let other players in"; else -> "The site answered with $k" }); val t = (c.contentType ?: "").lowercase(); val named = Regex("(?i)filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(c.getHeaderField("Content-Disposition") ?: "")?.groupValues?.get(1)?.let { try { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") } catch (_: Exception) { it } }
            val name = named ?: title(link).let { x -> if ('.' in x || title(at).length < 5) x else title(at) }; if (mime(at, t) == DASH) return listOf(Film(name, u, DASH, page)); if ((t.startsWith("video/") || t.startsWith("audio/")) && "mpegurl" !in t && !Regex("(?i)\\.m3u8?$").containsMatchIn(at.substringBefore('?'))) return listOf(Film(name, u, "", page))
            val o = ByteArrayOutputStream(); c.inputStream.use { i -> val b = ByteArray(16384); while (o.size() < 1_500_000) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > 4000 && !t.startsWith("text") && "mpegurl" !in t && "xml" !in t && "json" !in t && "html" !in t && !String(o.toByteArray(), 0, 7).startsWith("#EXT")) break } }; val raw = o.toByteArray(); val s = String(raw, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
            if (s.startsWith("#EXTM3U")) return if ("#EXT-X-" in s && ("#EXT-X-STREAM-INF" in s || "#EXT-X-TARGETDURATION" in s)) listOf(Film(name, u, HLS, page)) else channels(s, at).ifEmpty { error("This list is empty") }
            if (s.startsWith("<MPD") || s.startsWith("<?xml") && "<MPD" in s.take(3000)) return listOf(Film(name, u, DASH, page))
            if ("html" !in t && !s.startsWith("<")) return listOf(Film(name, u, "", page))
            val l = inPage(s, at); if (l.isNotEmpty()) return l; if (deep < 1) for (f in frames(s, at)) try { val x = look(f, deep + 1, at); if (x.isNotEmpty()) return x } catch (_: Exception) { }
            error("No video was found on this page. Some sites show it only in their own player.") } finally { c.disconnect() } }

    // ── what was played before ──
    fun old(): List<Film> = try { val a = JSONArray(Api.sp.getString("links", "[]")); (0 until a.length()).map { val o = a.getJSONObject(it); Film(o.getString("n"), o.getString("u"), o.optString("m"), o.optString("p")) } } catch (_: Exception) { emptyList() }
    private fun keep(l: List<Film>) = Api.sp.edit().putString("links", JSONArray().also { a -> for (x in l.take(60)) a.put(JSONObject().put("n", x.name).put("u", x.url).put("m", x.mime).put("p", x.page)) }.toString()).apply()
    fun drop(x: Film) = keep(old().filter { it.url != x.url })
    fun play(a: Activity, x: Film) { keep(listOf(x) + old().filter { it.url != x.url }); a.startActivity(Intent(a, VideoActivity::class.java).setDataAndType(Uri.parse(x.url), x.mime.ifEmpty { "video/*" }).putExtra("name", x.name).putExtra("online", true).putExtra("page", x.page)) }
    /** looks what is behind the text, asks when there is more than one, and plays */
    fun start(a: Activity, text: String, over: () -> Unit = {}) { val u = address(text); if (u == null) { android.widget.Toast.makeText(a, "There is no link in it", android.widget.Toast.LENGTH_SHORT).show(); over(); return }
        val s = Sheet(a, "Looking for the video", URL(u).host); var off = false; s.box.addView(android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true; indeterminateTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }, LinearLayout.LayoutParams(-1, Ui.dp(a, 10))); s.d.setOnDismissListener { if (!off) { off = true; over() } }; s.show()
        bg { var bad = ""; val l = try { look(u) } catch (e: IllegalStateException) { bad = e.message ?: ""; emptyList() } catch (e: Throwable) { android.util.Log.w("SyedGallery", "link", e); bad = "The site does not answer as it should"; emptyList() }
            ui { if (off || a.isFinishing) return@ui; off = true; s.close(); if (l.size == 1) { play(a, l[0]); over() } else if (l.isEmpty()) Sheet(a, "This link cannot be played", bad).apply { d.setOnDismissListener { over() } }.show() else choose(a, l, over) } } }
    private fun choose(a: Activity, l: List<Film>, over: () -> Unit) { val s = Sheet(a, "Which one?", n(l.size, "video") + " behind this link"); val list = vbox(a); fun draw(q: String) { list.removeAllViews(); for (x in l.filter { q.isEmpty() || it.name.contains(q, true) }.take(150)) list.addView(linkRow(a, "play", x.name, if (x.mime == HLS) "Stream" else "") { play(a, x); s.close() }) }
        if (l.size > 12) s.box.addView(edit(a, "Search").apply { addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable) = draw(e.toString().trim()); override fun beforeTextChanged(c: CharSequence?, i: Int, j: Int, k: Int) {}; override fun onTextChanged(c: CharSequence?, i: Int, j: Int, k: Int) {} }) }); s.box.addView(list); draw(""); s.d.setOnDismissListener { over() }; s.show() }
}

/** a link that another app hands over: Share, or Open with */
class LinkActivity : Activity() { private var went = false
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); if (b != null) { finish(); return }; val t = intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""; window.decorView.post { Links.start(this, t) { if (!went) { went = true; finish() } } } } }

/** the player as a tool of its own: a link, a file, and what was begun */
class OnlinePage(private val a: MainActivity) : Screen {
    override val title = "Video player"; override val tag = "player"; private val box = vbox(a); override val view: View = scroll(a, box); private val go = GoOn(a); private var text = ""
    override fun start() { box.removeAllViews(); val f = edit(a, "Link of a video", text).apply { inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO; setSingleLine(); setOnEditorActionListener { v, _, _ -> run(v.text.toString()); true } }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Play a link")); addView(f); addView(tiles(a, Ui.button(a, "Paste", false) { val c = a.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(a)?.toString() ?: ""; val u = Links.address(c); if (u == null) a.toast("There is no link to paste") else { f.setText(u); run(u) } }, Ui.button(a, "Play") { run(f.text.toString()) }).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 8) })
            addView(Ui.label(a, "Video files, m3u8 streams, channel lists, Google Drive and Dropbox links, and pages that show a video. From a browser: Share, then Gallery. YouTube gives its videos only to its own app.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f); setPadding(0, Ui.dp(a, 6), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(linkRow(a, "folder", "Open a video of this phone", "") { Pick.one(a, "video/*") { u -> a.startActivity(Intent(a, ViewerActivity::class.java).setDataAndType(u, "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }) })
        (go.parent as? android.view.ViewGroup)?.removeView(go); box.addView(go); go.draw(); val l = Links.old(); if (l.isNotEmpty()) box.addView(Ui.card(a).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 12); addView(Ui.title(a, "Played before")); for (x in l) { val w = Watch.of(Watch.key(x.url, 0)); addView(linkRow(a, "play", x.name, listOf(try { URL(x.url).host.removePrefix("www.") } catch (_: Exception) { "" }, if (w != null && w.pos > 10_000 && w.dur > 0) "${Media.clock(w.dur - w.pos)} left" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")) { Links.play(a, x) }.apply { setOnLongClickListener { Sheet(a, x.name).apply { row("clone", "Copy the link") { copyText(a, x.url) }; row("close", "Take out of this list") { Links.drop(x); start() } }.show(); true } }) } }) }
    private fun run(t: String) { text = t.trim(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(box.windowToken, 0); if (text.isEmpty()) a.toast("Paste a link first") else Links.start(a, text) }
}
