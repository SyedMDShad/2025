package bd.shad.movein

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * This app is now a part of a bigger SYED app. This gives everything saved here to that one app, and to no other:
 * the caller must be on the list below by its package AND by the certificate that signed it.
 */
class HandOver : ContentProvider() {
    companion object {
        /** things a plain copy can't carry (values locked with this phone's key store): name to text */
        var extra: ((Context) -> Map<String, String>)? = { c -> c.filesDir.walkTopDown().maxDepth(1).filter { it.isFile && it.length() < 4_000_000 }.mapNotNull { f -> bd.shad.cloud.Secure.read(f)?.let { f.name to it } }.toMap() }
        private const val PLUS_KEY = "9775de76b25268d34d38df0eca30758a3f5204b8035842a42b71eeb0a1cbf795"
        private val ALLOWED = mapOf(
            "bd.shad.phonecare" to PLUS_KEY, "bd.shad.privacy" to PLUS_KEY,
            "bd.shad.map" to "53b108772574f2453e7196ade7e46946fd89ea0ddf57d312a1339112eda7d85f",
            "bd.shad.islam" to "2c9c2ce8c31b9a58092cef3a99d93ba2f21c5a21243442c4b54667ef41a7c670",
            "bd.shad.live" to "d0f896200b2fa51d18d43cfde30d6deb0be6054e3f115d782fc8c5c072d6fdd9",
            "bd.shad.cctv" to "37a3fbcc54f556e3e98ac1fcb2e27ecb1c10a75329b44ed98051eefe76d2a8c8",
            "bd.shad.health" to "f680a069299e91878f7773255bfae59f0d76f9f1976851258dc716b1ade8d804",
            "bd.shad.tax" to "64579defbdfdf413d61f74c80b94f607dc84b094c5afc88ceb98f53041e041ce",
            "bd.shad.build" to "ee68c50f131d0d9343abf5f41d8af25e2d36b17f35550d3ee70e9cc828ea210d",
            "com.shad.photosearch" to "8725c77905addf36da31418950aaadcbd1ed124440bf341a277b13d6dbfb1d7d")
        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }

    private fun check() {
        val ctx = context ?: throw SecurityException("Not ready")
        val who = callingPackage ?: throw SecurityException("Not allowed")
        val want = ALLOWED[who] ?: throw SecurityException("Not allowed")
        val pm = ctx.packageManager
        @Suppress("DEPRECATION") val signers = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(who, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
            else pm.getPackageInfo(who, PackageManager.GET_SIGNATURES).signatures
        if (signers == null || signers.size != 1 || hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())) != want) throw SecurityException("Not allowed")
    }

    private fun prefs(ctx: Context): Map<String, String> {
        val out = sortedMapOf<String, String>()
        val dir = File(ctx.applicationInfo.dataDir, "shared_prefs")
        for (f in dir.listFiles().orEmpty()) { if (!f.name.endsWith(".xml")) continue
            val n = f.name.removeSuffix(".xml"); out[n] = json(ctx.getSharedPreferences(n, 0)) }
        return out
    }
    private fun json(sp: SharedPreferences): String {
        val o = JSONObject()
        for ((k, v) in sp.all.toSortedMap()) { if (v == null) continue
            val t = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is Set<*> -> "set"; else -> "s" }
            o.put(k, JSONObject().put("t", t).put("v", when (v) { is Set<*> -> JSONArray(v.map { it.toString() }.sorted()); is Long -> v.toString(); is Float -> v.toDouble(); else -> v }))
        }
        return o.toString()
    }
    private fun files(ctx: Context): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        fun add(root: File?, mark: String) { root?.walkTopDown()?.filter { it.isFile }?.forEach { out += (mark + it.relativeTo(root).path) to it } }
        add(ctx.filesDir, "f/"); add(ctx.getExternalFilesDir(null), "x/")
        return out.filter { !it.first.startsWith("f/profileInstalled") }.sortedBy { it.first }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        check(); val ctx = context ?: return null
        if (method != "mark") return null
        val md = MessageDigest.getInstance("SHA-256"); var size = 0L; var count = 0
        for ((n, f) in files(ctx)) { md.update("$n|${f.length()}|${f.lastModified()}\n".toByteArray()); size += f.length(); count++ }
        for ((n, j) in prefs(ctx)) md.update("$n|$j\n".toByteArray())
        return Bundle().apply { putString("mark", hex(md.digest())); putLong("size", size); putInt("files", count) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        check(); if (mode != "r") throw SecurityException("Read only")
        val ctx = context ?: return null
        val pipe = ParcelFileDescriptor.createPipe()
        Thread {
            // if anything goes wrong the last entry is missing, and the other side then keeps nothing of it
            try { ZipOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).buffered(1 shl 16)).use { z ->
                z.setLevel(1); var n = 0
                fun text(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray()); z.closeEntry(); n++ }
                for ((p, j) in prefs(ctx)) text("p/$p", j)
                extra?.invoke(ctx)?.forEach { (k, v) -> text("k/$k", v) }
                for ((name, f) in files(ctx)) { z.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(z, 1 shl 16) }; z.closeEntry(); n++ }
                z.putNextEntry(ZipEntry("end")); z.write(n.toString().toByteArray()); z.closeEntry()
            } } catch (_: Throwable) { } finally { try { pipe[1].close() } catch (_: Exception) { } }
        }.start()
        return pipe[0]
    }

    override fun onCreate() = true
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = "application/zip"
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
