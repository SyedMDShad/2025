package bd.shad.sports

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import org.json.JSONObject

/**
 * Hands this app's data to Live Sports & TV (bd.shad.live), which this app is now part of.
 * Only the app with that name AND its own signing certificate gets an answer; everybody else is refused.
 */
class HandoverProvider : ContentProvider() {
    private val friend = "bd.shad.live"
    private val cert = "d0f896200b2fa51d18d43cfde30d6deb0be6054e3f115d782fc8c5c072d6fdd9"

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
        val p = ctx.getSharedPreferences("sports", Context.MODE_PRIVATE)
        return when (method) {
            "get" -> {
                val o = JSONObject()
                o.put("favourites", p.getString("favourites", null) ?: "[]")
                for (k in listOf("a_start", "a_goals", "a_wkts", "a_result", "a_bar", "women_youth")) if (p.contains(k)) o.put(k, p.getBoolean(k, true))
                Bundle().apply { putString("data", o.toString()) }
            }
            // The other app has everything saved: it alerts from now on, this one stays quiet. Nothing is deleted here.
            "done" -> {
                p.edit().putBoolean("moved", true).commit()
                Store.init(ctx); Planner.cancelAlarm(ctx)
                Bundle().apply { putBoolean("ok", true) }
            }
            else -> null
        }
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
