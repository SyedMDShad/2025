package bd.shad.cam

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Hands this app's data to CCTV (bd.shad.cctv), which this app is now part of.
 * Only the app with that name AND its own signing certificate gets an answer; everybody else is refused.
 */
class HandoverProvider : ContentProvider() {
    private val friend = "bd.shad.cctv"
    private val cert = "37a3fbcc54f556e3e98ac1fcb2e27ecb1c10a75329b44ed98051eefe76d2a8c8"

    private fun guard(): Context {
        val ctx = context ?: throw SecurityException("Not ready")
        val sha = cert.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val ok = callingPackage == friend && ctx.packageManager.hasSigningCertificate(friend, sha, PackageManager.CERT_INPUT_SHA256)
        if (!ok) throw SecurityException("Not allowed")
        return ctx
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = guard()
        if (method != "get") return null
        Prefs.init(ctx); Data.init(ctx)
        val prefs = JSONObject()
        for ((k, v) in ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).all) when (v) {
            is Boolean -> prefs.put(k, JSONArray().put("b").put(v))
            is Int -> prefs.put(k, JSONArray().put("i").put(v))
            is Long -> prefs.put(k, JSONArray().put("l").put(v))
            is String -> prefs.put(k, JSONArray().put("s").put(v))
        }
        val files = JSONArray()
        fun add(kind: String, l: List<File>) = l.forEach { files.put(JSONObject().put("n", kind + "/" + it.name).put("s", it.length()).put("t", it.lastModified())) }
        add("clips", Clips.list(ctx).map { it.file })
        add("events", (Data.eventsDir.listFiles() ?: emptyArray()).filter { it.isFile })
        val o = JSONObject().put("prefs", prefs)
            .put("cameras", JSONArray().apply { Data.cams.forEach { put(it.json()) } })
            .put("events", JSONArray().apply { Data.events.forEach { put(it.json()) } })
            .put("files", files)
        return Bundle().apply { putString("data", o.toString()) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = guard()
        Data.init(ctx)
        val (kind, name) = uri.pathSegments.let { require(it.size == 2 && mode == "r"); it[0] to it[1] }
        val dir = when (kind) { "clips" -> Clips.dir(ctx); "events" -> Data.eventsDir; else -> throw SecurityException("Not allowed") }
        // only a file that is really in that folder, never a path out of it
        val f = (dir.listFiles() ?: emptyArray()).firstOrNull { it.isFile && it.name == name } ?: throw java.io.FileNotFoundException(name)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
