package bd.shad.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONObject
import java.io.File

/**
 * The real icon of every app, also of those that are not on the phone. The Store comes with the icons it was built with;
 * newer ones are small files on GitHub that are fetched only when they changed.
 */
object Icons {
    private const val BASE = "https://raw.githubusercontent.com/SyedMDShad/2025/store-icons/"
    private lateinit var app: Context
    private val dir get() = File(app.filesDir, "icons").apply { mkdirs() }
    private var own: Map<String, String> = emptyMap()
    /** Goes up when a picture may have changed. */
    var version by mutableIntStateOf(0); private set

    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (own.isEmpty()) own = runCatching {
            val o = JSONObject(app.assets.open("icons/icons.json").bufferedReader().use { it.readText() }).getJSONObject("icons")
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    fun changed() { version++ }

    private val kept = HashMap<String, Bitmap>()
    /** From memory when it was drawn before, so a long list scrolls without reading files again. */
    fun get(a: CatalogApp, code: Long?): Bitmap? { val k = "${a.id}|$code|$version"; return kept[k] ?: load(a, code != null)?.also { if (kept.size > 200) kept.clear(); kept[k] = it } }

    /** Blocking, and never a reason for a check to fail. */
    fun fetch(ctx: Context) {
        runCatching {
            init(ctx)
            val list = JSONObject(Net.get(BASE + "icons.json").body).getJSONObject("icons")
            for (id in list.keys()) {
                if (!id.matches(Regex("[a-z0-9]+"))) continue
                val h = list.getJSONObject(id).optString("h").filter { it.isLetterOrDigit() }
                if (h.isEmpty()) continue
                val f = File(dir, "$id-$h.webp")
                if (own[id] == h || f.exists()) continue
                val data = Net.bytes("$BASE$id.webp")
                if (BitmapFactory.decodeByteArray(data, 0, data.size) == null) continue
                val tmp = File(dir, "$id.tmp"); tmp.writeBytes(data)
                if (tmp.renameTo(f)) dir.listFiles()?.forEach { if (it.name.startsWith("$id-") && it != f) it.delete() }
            }
        }.onFailure { Log.i(LOG, "icons not read: ${it.message}") }
    }

    /** What is on the phone shows its own icon, everything else the published one. Null = none is known. */
    private fun load(a: CatalogApp, installed: Boolean): Bitmap? {
        if (installed) runCatching { app.packageManager.getApplicationIcon(a.pkg).toBitmap(192, 192) }.getOrNull()?.let { return it }
        dir.listFiles()?.firstOrNull { it.name.startsWith(a.id + "-") }?.let { f -> BitmapFactory.decodeFile(f.path)?.let { return it } }
        return runCatching { app.assets.open("icons/${a.id}.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }
}
