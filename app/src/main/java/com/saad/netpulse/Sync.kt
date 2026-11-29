package com.saad.netpulse

import android.content.Context
import android.os.Build
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sync through a private GitHub repo you own. Each device writes data/<device>.json,
 * every device reads all files. The PC agent and the web dashboard use the same format.
 */
object Sync {
    fun deviceName(ctx: Context): String {
        val n = Prefs.s(ctx, "device", "")
        return if (n.isNotBlank()) n.trim() else (Build.MODEL ?: "phone")
    }

    fun fileName(ctx: Context): String = deviceName(ctx).replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json"

    fun buildJson(ctx: Context): String {
        val o = JSONObject()
        o.put("device", deviceName(ctx))
        o.put("kind", "phone")
        o.put("updated", System.currentTimeMillis())
        val d = JSONObject()
        Db.get(ctx).daily().forEach { d.put(it.day, JSONArray().put(it.m).put(it.w)) }
        o.put("daily", d)
        return o.toString()
    }

    /** Merge a device file. intoLocal=true restores this phone's own history after a reinstall. */
    fun mergeJson(ctx: Context, text: String, intoLocal: Boolean): Int {
        val o = JSONObject(text)
        val dev = o.optString("device", "unknown")
        val kind = o.optString("kind", "phone")
        val d = o.optJSONObject("daily") ?: return 0
        val db = Db.get(ctx)
        var n = 0
        val it = d.keys()
        while (it.hasNext()) {
            val day = it.next()
            val a = d.optJSONArray(day) ?: continue
            val m = a.optLong(0)
            val w = a.optLong(1)
            if (intoLocal) db.upsertDay(day, m, w) else db.upsertRemote(dev, kind, day, m, w)
            n++
        }
        return n
    }

    fun toCsv(ctx: Context): String {
        val sb = StringBuilder("day,mobile_bytes,wifi_bytes,total_bytes\n")
        Db.get(ctx).daily().forEach { sb.append("${it.day},${it.m},${it.w},${it.total}\n") }
        return sb.toString()
    }

    private fun call(method: String, url: String, token: String, body: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 25000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "NetPulse")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val s = if (code < 400) c.inputStream else c.errorStream
        val txt = s?.bufferedReader()?.use { it.readText() } ?: ""
        return code to txt
    }

    private fun token(ctx: Context): String? = Prefs.s(ctx, "syncToken").trim().ifEmpty { null }

    /** Finds (or creates, private) the user's netpulse-data repo from the token alone. */
    private fun ensureRepo(ctx: Context, tok: String): String {
        val saved = Prefs.s(ctx, "syncRepo").trim()
        if (saved.contains("/")) return saved
        val (uc, ub) = call("GET", "https://api.github.com/user", tok, null)
        if (uc != 200) throw RuntimeException("Token rejected ($uc)")
        val login = JSONObject(ub).getString("login")
        val repo = "$login/netpulse-data"
        val (rc, _) = call("GET", "https://api.github.com/repos/$repo", tok, null)
        if (rc == 404) {
            val b = JSONObject()
            b.put("name", "netpulse-data")
            b.put("private", true)
            b.put("auto_init", true)
            b.put("description", "NetPulse usage data (private)")
            val (cc, cb) = call("POST", "https://api.github.com/user/repos", tok, b.toString())
            if (cc !in 200..201) throw RuntimeException("Could not create repo ($cc): ${cb.take(120)}")
        } else if (rc != 200) {
            throw RuntimeException("Repo check failed ($rc)")
        }
        Prefs.put(ctx, "syncRepo", repo)
        return repo
    }

    fun push(ctx: Context): String {
        val tok = token(ctx) ?: return L.t("Paste your GitHub token first", "আগে GitHub token দিন")
        return try {
            val repo = ensureRepo(ctx, tok)
            val path = "data/${fileName(ctx)}"
            val url = "https://api.github.com/repos/$repo/contents/$path"
            val (gc, gb) = call("GET", url, tok, null)
            val sha = if (gc == 200) JSONObject(gb).optString("sha") else null
            if (gc == 200) {
                // never overwrite newer remote history with an emptier local copy (e.g. right after a reinstall)
                try {
                    val enc = JSONObject(gb).optString("content").replace("\n", "")
                    if (enc.isNotEmpty()) mergeJson(ctx, String(Base64.decode(enc, Base64.DEFAULT)), true)
                } catch (t: Throwable) {
                }
            }
            val b = JSONObject()
            b.put("message", "sync ${deviceName(ctx)}")
            b.put("content", Base64.encodeToString(buildJson(ctx).toByteArray(), Base64.NO_WRAP))
            if (!sha.isNullOrEmpty()) b.put("sha", sha)
            val (pc, pb) = call("PUT", url, tok, b.toString())
            if (pc in 200..201) {
                Prefs.put(ctx, "lastPush", System.currentTimeMillis())
                "OK: pushed to $repo"
            } else "Push failed ($pc): ${pb.take(160)}"
        } catch (t: Throwable) {
            "Push error: ${t.message}"
        }
    }

    fun pull(ctx: Context): String {
        val tok = token(ctx) ?: return L.t("Paste your GitHub token first", "আগে GitHub token দিন")
        return try {
            val repo = ensureRepo(ctx, tok)
            val (lc, lb) = call("GET", "https://api.github.com/repos/$repo/contents/data", tok, null)
            if (lc == 404) return "No data yet (push first)"
            if (lc != 200) return "Pull failed ($lc): ${lb.take(160)}"
            val arr = JSONArray(lb)
            var files = 0
            var rows = 0
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                val name = f.optString("name")
                if (!name.endsWith(".json")) continue
                val (fc, fb) = call("GET", f.optString("url"), tok, null)
                if (fc != 200) continue
                val enc = JSONObject(fb).optString("content").replace("\n", "")
                if (enc.isEmpty()) continue
                val text = String(Base64.decode(enc, Base64.DEFAULT))
                rows += mergeJson(ctx, text, name == fileName(ctx))
                files++
            }
            "OK: $files file(s), $rows day rows"
        } catch (t: Throwable) {
            "Pull error: ${t.message}"
        }
    }

    fun syncAll(ctx: Context): String {
        val a = pull(ctx)
        val b = push(ctx)
        return "$a | $b"
    }
}
