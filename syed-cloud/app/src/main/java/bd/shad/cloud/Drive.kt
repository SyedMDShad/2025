package bd.shad.cloud

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import kotlin.coroutines.resume

class GdAccount(
    val id: String,
    val email: String,
    var refresh: String,
    var access: String = "",
    var expires: Long = 0,
    var folder: String = "",
    var indexId: String = "",
    var limit: Long = 0,
    var usage: Long = 0,
    var quotaAt: Long = 0,
    var broken: Boolean = false,
) {
    val free get() = if (limit <= 0) Long.MAX_VALUE / 4 else maxOf(0, limit - usage)
    fun json() = JSONObject().put("id", id).put("email", email).put("refresh", refresh).put("access", access).put("expires", expires)
        .put("folder", folder).put("indexId", indexId).put("limit", limit).put("usage", usage).put("quotaAt", quotaAt).put("broken", broken)
    companion object {
        fun from(o: JSONObject) = GdAccount(o.getString("id"), o.getString("email"), o.getString("refresh"), o.optString("access"),
            o.optLong("expires"), o.optString("folder"), o.optString("indexId"), o.optLong("limit"), o.optLong("usage"),
            o.optLong("quotaAt"), o.optBoolean("broken"))
    }
}

class GdHttp(val code: Int, val body: ByteArray, val headers: Map<String, List<String>>) {
    val text get() = String(body)
    fun json() = JSONObject(text.ifBlank { "{}" })
    fun header(k: String) = headers.entries.firstOrNull { it.key.equals(k, true) }?.value?.firstOrNull()
}

/** Google Drive, many accounts as one pool. Uses only the "files made by this app" permission. */
object Drive {
    private const val AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN = "https://oauth2.googleapis.com/token"
    private const val API = "https://www.googleapis.com/drive/v3"
    private const val UP = "https://www.googleapis.com/upload/drive/v3"
    const val FOLDER = "SYED Cloud"
    const val SCOPE = "openid email https://www.googleapis.com/auth/drive.file"

    var accounts by mutableStateOf<List<GdAccount>>(emptyList())
        private set
    var busy by mutableStateOf("")
    private val file get() = File(Bus.app.filesDir, "gd_accounts.bin")

    fun init() {
        accounts = runCatching { Secure.read(file)?.let { t -> JSONArray(t).let { a -> List(a.length()) { GdAccount.from(a.getJSONObject(it)) } } } }.getOrNull() ?: emptyList()
    }

    @Synchronized fun save() { Secure.write(file, JSONArray().apply { accounts.forEach { put(it.json()) } }.toString()); accounts = accounts.toList() }

    fun hasClient() = Prefs.gClientId.isNotBlank()
    fun account(id: String) = accounts.firstOrNull { it.id == id }

    val totalLimit get() = accounts.sumOf { it.limit }
    val totalUsage get() = accounts.sumOf { it.usage }

    fun remove(id: String) { accounts = accounts.filter { it.id != id }; save() }

    // ---- Sign-in: Google's page opens in the browser and comes back to the app over this phone's own address. ----
    private fun b64url(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    suspend fun signIn(act: Activity): GdAccount = withContext(Dispatchers.IO) {
        if (!hasClient()) throw IllegalStateException("Add the Google client ID in Settings first")
        val verifier = b64url(Crypto.random(48))
        val challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = b64url(Crypto.random(16))
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 0
            val redirect = "http://127.0.0.1:${server.localPort}"
            val url = "$AUTH?client_id=${enc(Prefs.gClientId.trim())}&redirect_uri=${enc(redirect)}&response_type=code" +
                "&scope=${enc(SCOPE)}&code_challenge=$challenge&code_challenge_method=S256&state=$state" +
                "&access_type=offline&prompt=${enc("consent select_account")}"
            withContext(Dispatchers.Main) {
                runCatching { CustomTabsIntent.Builder().build().launchUrl(act, Uri.parse(url)) }
                    .onFailure { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            busy = "Waiting for Google sign-in…"
            val params = try { waitForCode(server) } finally { busy = "" }
            // Close the sign-in tab and bring SYED Cloud back.
            withContext(Dispatchers.Main) {
                act.startActivity(Intent(act, act.javaClass).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            params["error"]?.let { throw IOException(if (it == "access_denied") "Google sign-in was cancelled" else "Google said: $it") }
            if (params["state"] != state) throw IOException("The sign-in answer didn't match. Please try again.")
            val code = params["code"] ?: throw IOException("Google sent no sign-in code")
            busy = "Connecting the account…"
            try {
                val tok = form(TOKEN, mapOf("code" to code, "client_id" to Prefs.gClientId.trim(), "client_secret" to Prefs.gClientSecret.trim(),
                    "redirect_uri" to redirect, "grant_type" to "authorization_code", "code_verifier" to verifier))
                if (tok.code != 200) throw IOException("Google refused the sign-in: " + (tok.json().optString("error_description").ifBlank { tok.json().optString("error") }))
                val j = tok.json()
                val refresh = j.optString("refresh_token")
                if (refresh.isBlank()) throw IOException("Google sent no lasting sign-in. Remove SYED Cloud from the account's third-party access and try again.")
                val email = emailFrom(j.optString("id_token")).ifBlank { "account" }
                val id = "g_" + MessageDigest.getInstance("SHA-256").digest(email.lowercase().toByteArray()).joinToString("") { "%02x".format(it) }.take(10)
                val acc = account(id)?.also { it.refresh = refresh; it.broken = false } ?: GdAccount(id, email, refresh)
                acc.access = j.getString("access_token"); acc.expires = System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000
                ensureFolder(acc); quota(acc, true)
                accounts = accounts.filter { it.id != id } + acc
                save()
                acc
            } finally { busy = "" }
        }
    }

    private suspend fun waitForCode(server: ServerSocket): Map<String, String> = suspendCancellableCoroutine { cont ->
        val t = Thread {
            try {
                while (true) {
                    val s = server.accept()
                    s.soTimeout = 10_000
                    val line = s.getInputStream().bufferedReader().readLine() ?: ""
                    val path = line.split(" ").getOrNull(1) ?: ""
                    val q = path.substringAfter('?', "")
                    val ok = q.contains("code=") || q.contains("error=")
                    val html = if (ok) "<html><body style='font-family:sans-serif;text-align:center;padding-top:60px;background:#0A0F1F;color:#E9ECFF'>" +
                        "<h2>Done</h2><p>You can go back to SYED Cloud.</p></body></html>" else ""
                    val resp = (if (ok) "HTTP/1.1 200 OK" else "HTTP/1.1 404 Not Found") +
                        "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.toByteArray().size}\r\nConnection: close\r\n\r\n$html"
                    s.getOutputStream().apply { write(resp.toByteArray()); flush() }
                    s.close()
                    if (ok) {
                        val m = q.split("&").mapNotNull { kv -> kv.split("=", limit = 2).takeIf { it.size == 2 }?.let { URLDecoder.decode(it[0], "UTF-8") to URLDecoder.decode(it[1], "UTF-8") } }.toMap()
                        if (cont.isActive) cont.resume(m)
                        return@Thread
                    }
                }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(mapOf("error" to "closed"))
            }
        }
        t.isDaemon = true; t.start()
        cont.invokeOnCancellation { runCatching { server.close() } }
    }

    private fun emailFrom(idToken: String): String = runCatching {
        JSONObject(String(Base64.getUrlDecoder().decode(idToken.split(".")[1]))).optString("email")
    }.getOrDefault("")

    // ---- HTTP ----
    private fun form(url: String, f: Map<String, String>): GdHttp =
        http("POST", url, null, f.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }.toByteArray(), "application/x-www-form-urlencoded")

    fun http(method: String, url: String, token: String?, body: ByteArray? = null, type: String? = null,
             headers: Map<String, String> = emptyMap(), file: File? = null, fileOffset: Long = 0, fileLen: Long = 0,
             onSent: ((Long) -> Unit)? = null, sink: File? = null, sinkAppend: Boolean = false, onGot: ((Long) -> Unit)? = null): GdHttp {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method; c.instanceFollowRedirects = method == "GET"
        c.connectTimeout = 30_000; c.readTimeout = 120_000
        token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        type?.let { c.setRequestProperty("Content-Type", it) }
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        try {
            if (file != null) {
                c.doOutput = true; c.setFixedLengthStreamingMode(fileLen)
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(fileOffset)
                    c.outputStream.use { o ->
                        val buf = ByteArray(256 * 1024); var left = fileLen; var sent = 0L
                        while (left > 0) {
                            val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break
                            o.write(buf, 0, n); left -= n; sent += n; onSent?.invoke(sent)
                        }
                    }
                }
            } else if (body != null) {
                c.doOutput = true; c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            } else if (method == "PUT" || method == "POST" || method == "PATCH") {
                c.doOutput = true; c.setFixedLengthStreamingMode(0); c.outputStream.close()
            }
            val code = c.responseCode
            val hs = c.headerFields.filterKeys { it != null }
            if (sink != null && code in 200..299) {
                java.io.FileOutputStream(sink, sinkAppend).use { o ->
                    c.inputStream.use { i ->
                        val buf = ByteArray(256 * 1024); var got = 0L
                        while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); got += n; onGot?.invoke(got) }
                    }
                }
                return GdHttp(code, ByteArray(0), hs)
            }
            val st = if (code >= 400) c.errorStream else c.inputStream
            return GdHttp(code, st?.use { it.readBytes() } ?: ByteArray(0), hs)
        } finally { c.disconnect() }
    }

    @Synchronized private fun token(a: GdAccount, force: Boolean = false): String {
        if (!force && a.access.isNotBlank() && a.expires > System.currentTimeMillis() + 60_000) return a.access
        val r = form(TOKEN, mapOf("client_id" to Prefs.gClientId.trim(), "client_secret" to Prefs.gClientSecret.trim(),
            "refresh_token" to a.refresh, "grant_type" to "refresh_token"))
        if (r.code != 200) {
            if (r.json().optString("error") == "invalid_grant") { a.broken = true; save() }
            throw IOException("${a.email}: Google needs you to sign in again (" + r.json().optString("error") + ")")
        }
        val j = r.json()
        a.access = j.getString("access_token"); a.expires = System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000
        if (a.broken) a.broken = false
        save()
        return a.access
    }

    /** One Drive call with a fresh sign-in token, trying again after short network or server trouble. */
    fun call(a: GdAccount, method: String, url: String, body: ByteArray? = null, type: String? = null, headers: Map<String, String> = emptyMap()): GdHttp {
        var tries = 0; var force = false
        while (true) {
            val r = try { http(method, url, token(a, force), body, type, headers) } catch (e: IOException) {
                if (++tries >= 5) throw e; Thread.sleep(1000L * tries * tries); continue
            }
            if (r.code == 401 && !force) { force = true; continue }
            if ((r.code == 429 || r.code >= 500 || (r.code == 403 && r.text.contains("rateLimit"))) && ++tries < 6) { Thread.sleep(1000L * tries * tries); continue }
            return r
        }
    }

    private fun check(r: GdHttp, what: String): GdHttp {
        if (r.code !in 200..299) {
            val msg = runCatching { r.json().getJSONObject("error").optString("message") }.getOrNull() ?: r.text.take(200)
            throw IOException("Google Drive could not $what (${r.code}): $msg")
        }
        return r
    }

    fun ensureFolder(a: GdAccount) {
        if (a.folder.isNotBlank()) {
            val r = call(a, "GET", "$API/files/${a.folder}?fields=id,trashed")
            if (r.code == 200 && !r.json().optBoolean("trashed")) return
        }
        val q = enc("name='$FOLDER' and mimeType='application/vnd.google-apps.folder' and trashed=false")
        val found = check(call(a, "GET", "$API/files?q=$q&fields=files(id)&spaces=drive"), "look for its folder").json().optJSONArray("files")
        a.folder = if (found != null && found.length() > 0) found.getJSONObject(0).getString("id") else {
            val meta = JSONObject().put("name", FOLDER).put("mimeType", "application/vnd.google-apps.folder")
            check(call(a, "POST", "$API/files?fields=id", meta.toString().toByteArray(), "application/json; charset=UTF-8"), "make its folder").json().getString("id")
        }
        a.indexId = ""
        save()
    }

    fun quota(a: GdAccount, force: Boolean = false) {
        if (!force && System.currentTimeMillis() - a.quotaAt < 30_000) return
        val j = check(call(a, "GET", "$API/about?fields=storageQuota"), "read the free space").json().getJSONObject("storageQuota")
        a.limit = j.optString("limit").toLongOrNull() ?: 0L
        a.usage = j.optString("usage").toLongOrNull() ?: 0L
        a.quotaAt = System.currentTimeMillis()
        save()
    }

    suspend fun refreshAll() = withContext(Dispatchers.IO) { accounts.forEach { a -> runCatching { quota(a, true) } } }

    /** Uploads a file in 8 MB steps; a dropped connection carries on from the last step. Returns the Drive file id. */
    fun upload(a: GdAccount, f: File, name: String, mime: String, progress: (Long) -> Unit, existingId: String = ""): String {
        if (a.folder.isBlank()) ensureFolder(a)
        val total = f.length()
        val meta = if (existingId.isBlank()) JSONObject().put("name", name).put("parents", JSONArray().put(a.folder)) else JSONObject()
        val start = call(a, if (existingId.isBlank()) "POST" else "PATCH",
            if (existingId.isBlank()) "$UP/files?uploadType=resumable&fields=id" else "$UP/files/$existingId?uploadType=resumable&fields=id",
            meta.toString().toByteArray(), "application/json; charset=UTF-8",
            mapOf("X-Upload-Content-Type" to mime.ifBlank { "application/octet-stream" }, "X-Upload-Content-Length" to total.toString()))
        check(start, "start the upload")
        val loc = start.header("Location") ?: throw IOException("Google Drive gave no upload address")
        val step = 8L * 1024 * 1024
        var off = 0L; var fails = 0
        while (true) {
            val len = minOf(step, total - off)
            val range = if (total == 0L) "bytes */0" else "bytes $off-${off + len - 1}/$total"
            val r = try {
                http("PUT", loc, token(a), headers = mapOf("Content-Range" to range), file = f, fileOffset = off, fileLen = len,
                    onSent = { progress(off + it) })
            } catch (e: IOException) {
                if (++fails > 8) throw e
                Thread.sleep(1500L * fails)
                // Ask Drive how much it already has.
                val s = runCatching { http("PUT", loc, token(a), headers = mapOf("Content-Range" to "bytes */$total")) }.getOrNull()
                if (s != null && s.code in 200..201) return s.json().getString("id")
                off = s?.header("Range")?.substringAfter("-")?.toLongOrNull()?.plus(1) ?: if (s?.code == 308) 0 else off
                continue
            }
            when {
                r.code in 200..201 -> { progress(total); quotaAdd(a, total); return r.json().getString("id") }
                r.code == 308 -> { off = r.header("Range")?.substringAfter("-")?.toLongOrNull()?.plus(1) ?: (off + len); fails = 0 }
                r.code >= 500 || r.code == 429 -> { if (++fails > 8) check(r, "upload"); Thread.sleep(1500L * fails) }
                else -> check(r, "upload")
            }
        }
    }

    private fun quotaAdd(a: GdAccount, n: Long) { a.usage += n; save() }

    /** Downloads a Drive file to [dest], carrying on from where a dropped connection stopped. */
    fun download(a: GdAccount, id: String, dest: File, size: Long, progress: (Long) -> Unit) {
        dest.delete()
        var fails = 0
        while (true) {
            val have = if (dest.exists()) dest.length() else 0L
            if (size in 1..have) return
            try {
                val r = http("GET", "$API/files/$id?alt=media", token(a), headers = if (have > 0) mapOf("Range" to "bytes=$have-") else emptyMap(),
                    sink = dest, sinkAppend = have > 0, onGot = { progress(have + it) })
                if (r.code == 401) { token(a, true); continue }
                if (r.code == 404) throw IOException("A piece of this file is missing from ${a.email}")
                if (r.code !in 200..299) { if (++fails > 6) check(r, "download"); Thread.sleep(1500L * fails); continue }
                if (size <= 0 || dest.length() >= size) return
            } catch (e: IOException) {
                if (e.message?.contains("missing") == true || ++fails > 8) throw e
                Thread.sleep(1500L * fails)
            }
        }
    }

    fun delete(a: GdAccount, id: String) {
        val r = call(a, "DELETE", "$API/files/$id")
        if (r.code !in 200..299 && r.code != 404) check(r, "delete a file")
    }

    fun findIndex(a: GdAccount): String {
        if (a.folder.isBlank()) ensureFolder(a)
        val q = enc("name='index.syc' and '${a.folder}' in parents and trashed=false")
        val arr = check(call(a, "GET", "$API/files?q=$q&fields=files(id,modifiedTime)&orderBy=modifiedTime%20desc"), "look for the file list").json().optJSONArray("files")
        return if (arr != null && arr.length() > 0) arr.getJSONObject(0).getString("id") else ""
    }
}

/** One Google account as a piece store. ref = Drive file id. */
class GdStore(private val a: GdAccount) : PartStore, IndexHome {
    override val id get() = a.id
    override val label get() = a.email

    override suspend fun put(file: File, name: String, mime: String, progress: (Long) -> Unit): String =
        runInterruptible(Dispatchers.IO) { Drive.upload(a, file, name, mime, progress) }

    override suspend fun get(ref: String, size: Long, dest: File, progress: (Long) -> Unit) =
        runInterruptible(Dispatchers.IO) { Drive.download(a, ref, dest, size, progress) }

    override suspend fun delete(refs: List<String>) = withContext(Dispatchers.IO) {
        refs.forEach { r -> runCatching { Drive.delete(a, r) }.onFailure { Log.w("SyedCloud", "gd delete", it) } }
        runCatching { Drive.quota(a, true) }; Unit
    }

    override suspend fun freeBytes(): Long = withContext(Dispatchers.IO) {
        if (a.broken) return@withContext 0L
        runCatching { Drive.quota(a) }
        a.free
    }

    override suspend fun saveIndex(bytes: ByteArray, dir: File) = withContext(Dispatchers.IO) {
        val f = File(dir, "index_${a.id}.syc").apply { writeBytes(bytes) }
        try {
            if (a.indexId.isBlank()) a.indexId = Drive.findIndex(a)
            a.indexId = try { Drive.upload(a, f, "index.syc", "application/octet-stream", {}, a.indexId) } catch (e: IOException) {
                if (a.indexId.isNotBlank()) Drive.upload(a, f, "index.syc", "application/octet-stream", {}) else throw e
            }
            Drive.save()
        } finally { f.delete() }
    }

    override suspend fun loadIndex(dir: File): ByteArray? = withContext(Dispatchers.IO) {
        val id = Drive.findIndex(a).ifBlank { return@withContext null }
        val f = File(dir, "index_in_${a.id}.syc")
        try { Drive.download(a, id, f, 0) {}; a.indexId = id; f.readBytes() } finally { f.delete() }
    }
}
