package com.shad.photosearch

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream

/** What happens to the original when an edited picture is saved. The owner sees it every time, before it is saved. */
object Saving {
    const val COPY = "Saved as a copy. The original is not changed."
    private fun own(u: Uri): Media? = if (u.authority == "media") u.lastPathSegment?.toLongOrNull()?.let { Lib.byId(it) }?.takeIf { !it.video && File(it.path).isFile } else null
    /** [then] gets the picture that is replaced, or null for a copy */
    fun ask(a: Activity, src: Uri, then: (Media?) -> Unit) { val m = own(src); val s = Sheet(a, "Save", m?.name ?: "")
        fun card(icon: String, name: String, sub: String, on: Boolean, f: () -> Unit): View = hbox(a).apply { val q = Ui.dp(a, 16); setPadding(q, Ui.dp(a, 15), q, Ui.dp(a, 15)); background = if (on) Ui.fillBg(a, 22) else Ui.choiceBg(a, 22); val c = if (on) Ui.onFill else Ui.text; addView(IconView(a, icon, c, 24), LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24)).apply { marginEnd = q })
            addView(vbox(a).apply { addView(Ui.label(a, name, 16f, c, true)); addView(Ui.label(a, sub, 12.5f, if (on) c else Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 4), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 10) }; isFocusable = true; Ui.pressable(this); setOnClickListener { s.close(); f() } }
        s.box.addView(card("clone", "Save a copy", "The original stays exactly as it is", true) { then(null) })
        if (m != null) s.box.addView(card("restore", "Replace the original", "It keeps its name. The old picture goes to the bin for 30 days", false) { Act.ready(a) { then(m) } }); s.show() }

    /** the picture of the phone behind this address, or null */
    fun source(c: Context, u: Uri): Media? = own(u) ?: (if (u.authority == "media") u.lastPathSegment?.toLongOrNull() else null)?.let { id -> Media.load(c.contentResolver, false).firstOrNull { it.id == id && !it.video } }
    private fun png(m: Media) = m.name.endsWith(".png", true)
    /** a copy beside the others of this app, with the name of the original in its own */
    fun copy(c: Context, m: Media?, b: Bitmap): Uri { if (m == null) return Tools.saveImage(c, b, "Edited", false); val dir = File(Safe.storage, "Pictures/${Tools.FOLDER}"); if (!Safe.allowed()) return Tools.saveImage(c, b, m.name.substringBeforeLast('.') + "_edited", png(m)); dir.mkdirs()
        val f = Safe.free(dir, m.name.substringBeforeLast('.') + "_edited" + if (png(m)) ".png" else ".jpg"); try { FileOutputStream(f).use { if (!b.compress(if (png(m)) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)) error("The picture could not be written") } } catch (e: Throwable) { f.delete(); throw e }; Safe.rescan(c, f); return Safe.uriOf(c, f, false) ?: Uri.fromFile(f) }

    /** The new picture takes the name, the folder and the date of the old one. First it is written and checked, only then the old one goes to the bin. */
    fun replace(c: Context, m: Media, b: Bitmap): Uri { val old = File(m.path); val dir = old.parentFile!!; val time = old.lastModified(); val tmp = File(dir, ".edit-${System.nanoTime()}" + if (png(m)) ".png" else ".jpg")
        try { FileOutputStream(tmp).use { if (!b.compress(if (png(m)) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)) error("The picture could not be written"); it.fd.sync() }; keep(old, tmp, m.taken)
            if (Safe.trash(c, listOf(m)) { }.done != 1) error("The original could not be moved to the bin")
            val to = Safe.free(dir, if (png(m)) old.name else old.nameWithoutExtension + ".jpg"); if (!tmp.renameTo(to)) { Safe.restore(c, listOf(m)) { }; error("The new picture could not take its place") }
            to.setLastModified(time); Safe.rescan(c, to); return Safe.uriOf(c, to, false) ?: Uri.fromFile(to) } finally { tmp.delete() } }
    private val TAGS = arrayOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF)
    /** date, camera and place go over to the new file, so it stays at its day */
    private fun keep(from: File, to: File, taken: Long) { try { val n = ExifInterface(to.path); val o = try { ExifInterface(from.path) } catch (_: Exception) { null }; for (t in TAGS) o?.getAttribute(t)?.let { n.setAttribute(t, it) }
            if (n.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrBlank() && taken > 0) n.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(taken))); n.saveAttributes() } catch (_: Exception) { } }
}
