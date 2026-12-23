package bd.shad.cctv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.DocumentsContract
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Uploads finished clips to the owner's Google Drive, into a "SYED CCTV" folder. Only the "drive.file" permission
 * is asked: the app can see and change only the files it made itself, nothing else in the Drive.
 * The phone copy is removed only after Drive reports the same size and checksum.
 */
object Drive {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("cctv_drive", Context.MODE_PRIVATE)

    fun connected(ctx: Context) = prefs(ctx).getBoolean("connected", false)
    fun wifiOnly(ctx: Context) = prefs(ctx).getBoolean("wifi_only", true)
    fun setWifiOnly(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wifi_only", on).apply()
    /** "phone" or "drive": where new downloads go unless picked otherwise. */
    fun defaultDest(ctx: Context) = prefs(ctx).getString("dest", "phone") ?: "phone"
    fun setDefaultDest(ctx: Context, d: String) = prefs(ctx).edit().putString("dest", d).apply()

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /**
     * From a screen: asks Google for the permission. Returns null when granted at once, or an intent to start
     * (Google's own consent screen) when the owner has to say yes. Throws with Google's reason on failure.
     */
    fun connect(activity: Activity): android.app.PendingIntent? {
        val r = Tasks.await(Identity.getAuthorizationClient(activity).authorize(request()), 30, TimeUnit.SECONDS)
        if (r.hasResolution()) return r.pendingIntent
        if (r.accessToken != null) prefs(activity).edit().putBoolean("connected", true).apply()
        return null
    }

    fun finishConnect(ctx: Context, data: Intent?): Boolean {
        val r: AuthorizationResult = runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(data) }.getOrNull() ?: return false
        val ok = r.accessToken != null
        prefs(ctx).edit().putBoolean("connected", ok).apply()
        return ok
    }

    fun disconnect(ctx: Context) = prefs(ctx).edit().putBoolean("connected", false).remove("folder").apply()

    /** A fresh access token without any screen, or null if the owner must connect again in Settings. */
    private fun token(ctx: Context): String? {
        val r = runCatching { Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request()), 30, TimeUnit.SECONDS) }.getOrNull() ?: return null
        if (r.hasResolution()) { prefs(ctx).edit().putBoolean("connected", false).apply(); return null }
        return r.accessToken
    }

    fun networkOk(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        if (wifiOnly(ctx)) return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return true
    }

    private fun http(url: String, method: String, tok: String, body: ByteArray? = null, ctype: String? = null,
                     extra: Map<String, String> = emptyMap()): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.instanceFollowRedirects = false // Drive's "308 resume incomplete" is not a redirect
        c.connectTimeout = 20000; c.readTimeout = 60000
        c.setRequestProperty("Authorization", "Bearer $tok")
        extra.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            if (ctype != null) c.setRequestProperty("Content-Type", ctype)
            c.setFixedLengthStreamingMode(body.size)
            c.outputStream.use { it.write(body) }
        }
        return c
    }

    private fun text(c: HttpURLConnection): String =
        runCatching { (if (c.responseCode >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: "" }.getOrDefault("")

    /** The "SYED CCTV" folder this app made in the Drive. */
    private fun folder(ctx: Context, tok: String): String {
        prefs(ctx).getString("folder", null)?.let { return it }
        val q = Uri.encode("name='SYED CCTV' and mimeType='application/vnd.google-apps.folder' and trashed=false")
        val l = http("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)", "GET", tok)
        val found = runCatching { JSONObject(text(l)).getJSONArray("files").getJSONObject(0).getString("id") }.getOrNull()
        val id = found ?: run {
            val c = http("https://www.googleapis.com/drive/v3/files?fields=id", "POST", tok,
                JSONObject().put("name", "SYED CCTV").put("mimeType", "application/vnd.google-apps.folder").toString().toByteArray(),
                "application/json; charset=UTF-8")
            if (c.responseCode !in 200..299) throw IOException("Drive refused to make the folder (${c.responseCode})")
            JSONObject(text(c)).getString("id")
        }
        prefs(ctx).edit().putString("folder", id).apply()
        return id
    }

    class Waiting(msg: String) : Exception(msg)

    /**
     * Uploads one finished clip. Resumes an earlier upload if one was started. After Drive confirms the same size and
     * MD5 checksum, the phone copy is deleted. Returns the Drive file id.
     */
    fun upload(ctx: Context, j: Job, onProgress: (Long, Long) -> Unit, stop: () -> Boolean): String {
        if (!connected(ctx)) throw Waiting("Connect Google Drive in Settings to upload")
        if (!networkOk(ctx)) throw Waiting(if (wifiOnly(ctx)) "Waiting for Wi-Fi to upload" else "Waiting for internet to upload")
        val tok = token(ctx) ?: throw Waiting("Connect Google Drive again in Settings")
        val uri = Uri.parse(j.uri)
        val cr = ctx.contentResolver
        val total = cr.openAssetFileDescriptor(uri, "r")?.use { it.length }?.takeIf { it > 0 }
            ?: cr.openInputStream(uri)?.use { s -> var n = 0L; val b = ByteArray(1 shl 16); while (true) { val k = s.read(b); if (k < 0) break; n += k }; n }
            ?: throw IOException("The saved clip is missing on the phone")
        val mime = if (j.file.endsWith(".mp4")) "video/mp4" else "video/mp2p"
        var session = j.upSession
        var offset = 0L
        if (session.isNotEmpty()) {
            // Ask Drive how much it already has.
            val c = http(session, "PUT", tok, ByteArray(0), null, mapOf("Content-Range" to "bytes */$total"))
            when (c.responseCode) {
                308 -> offset = c.getHeaderField("Range")?.substringAfter("-")?.toLongOrNull()?.plus(1) ?: 0L
                200, 201 -> return finish(ctx, tok, JSONObject(text(c)).getString("id"), j, total, uri)
                else -> session = ""
            }
        }
        if (session.isEmpty()) {
            val meta = JSONObject().put("name", j.file).put("parents", org.json.JSONArray().put(folder(ctx, tok))).toString().toByteArray()
            val c = http("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id", "POST", tok, meta,
                "application/json; charset=UTF-8", mapOf("X-Upload-Content-Type" to mime, "X-Upload-Content-Length" to "$total"))
            if (c.responseCode !in 200..299) throw IOException("Drive refused the upload (${c.responseCode})")
            session = c.getHeaderField("Location") ?: throw IOException("Drive gave no upload address")
            Downloads.update(j.id) { it.copy(upSession = session) }
            offset = 0
        }
        val chunk = 8 shl 20
        val buf = ByteArray(chunk)
        cr.openInputStream(uri)?.use { inp ->
            var skipped = 0L
            while (skipped < offset) { val k = inp.skip(offset - skipped); if (k <= 0) { if (inp.read() < 0) break; skipped++ } else skipped += k }
            var pos = offset
            while (pos < total) {
                if (stop()) throw Waiting("Upload paused")
                var n = 0
                while (n < chunk) { val k = inp.read(buf, n, chunk - n); if (k < 0) break; n += k }
                if (n <= 0) throw IOException("The saved clip ended early")
                val end = pos + n - 1
                val c = http(session, "PUT", tok, buf.copyOf(n), mime, mapOf("Content-Range" to "bytes $pos-$end/$total"))
                when (c.responseCode) {
                    308 -> { pos = c.getHeaderField("Range")?.substringAfter("-")?.toLongOrNull()?.plus(1) ?: (end + 1)
                             if (pos != end + 1) { inp.close(); return upload(ctx, j.copy(upSession = session), onProgress, stop) } }
                    200, 201 -> return finish(ctx, tok, JSONObject(text(c)).getString("id"), j, total, uri)
                    401 -> throw Waiting("Connect Google Drive again in Settings")
                    else -> throw IOException("Drive stopped the upload (${c.responseCode})")
                }
                onProgress(pos, total)
            }
        } ?: throw IOException("The saved clip is missing on the phone")
        throw IOException("Drive did not confirm the upload")
    }

    private fun finish(ctx: Context, tok: String, id: String, j: Job, total: Long, uri: Uri): String {
        val c = http("https://www.googleapis.com/drive/v3/files/$id?fields=size,md5Checksum", "GET", tok)
        val o = JSONObject(text(c))
        val size = o.optString("size").toLongOrNull() ?: -1
        val md5 = o.optString("md5Checksum")
        val local = md5Of(ctx, uri)
        if (size != total || !md5.equals(local, true)) throw IOException("Drive's copy doesn't match the phone's; it will be sent again")
        // Same file on Drive: free the phone's space.
        runCatching {
            if (DocumentsContract.isDocumentUri(ctx, uri)) DocumentsContract.deleteDocument(ctx.contentResolver, uri)
            else ctx.contentResolver.delete(uri, null, null)
        }
        return id
    }

    private fun md5Of(ctx: Context, uri: Uri): String {
        val md = MessageDigest.getInstance("MD5")
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val b = ByteArray(1 shl 20)
            while (true) { val k = s.read(b); if (k < 0) break; md.update(b, 0, k) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** The phone's own share sheet, straight to the Google Drive app: works before Drive is connected here. */
    fun shareToDriveApp(ctx: Context, uri: Uri, mp4: Boolean) {
        val i = Intent(Intent.ACTION_SEND).setType(if (mp4) "video/mp4" else "video/*").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val drive = Intent(i).setPackage("com.google.android.apps.docs")
        runCatching { ctx.startActivity(drive) }.onFailure { runCatching { ctx.startActivity(Intent.createChooser(i, "Save to Drive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}
