package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.shad.syed.core.*
import java.io.File

/** Hands files to Google Drive's own upload page: there the owner picks the account and the folder, or makes a new one, and Drive uploads in the background. This app needs no password for it and never sees the Drive. */
object Drive {
    const val APP = "com.google.android.apps.docs"; const val MOST = 100
    class One(val name: String, val size: Long, val uri: Uri, val mime: String) { val key get() = Watch.key(name, size) }
    fun of(c: Context, m: Media) = One(m.name, m.size, Act.shareUri(c, m), m.mime.ifEmpty { if (m.video) "video/*" else "image/*" })
    fun of(s: Song) = One(File(s.path).name.ifEmpty { s.name }, s.size, s.uri, Docs.mime(File(s.path)).takeIf { it.startsWith("audio") } ?: "audio/*")
    fun of(c: Context, f: File) = One(f.name, f.length(), Docs.uri(c, f), Docs.mime(f))
    fun there(c: Context) = try { c.packageManager.getPackageInfo(APP, 0); true } catch (_: Exception) { false }
    fun send(a: Activity, l: List<One>): Boolean { if (l.isEmpty()) return false; val some = l.take(MOST); val u = ArrayList(some.map { it.uri }); val kind = some.map { it.mime.substringBefore('/') }.distinct(); val t = if (some.size == 1) some[0].mime else if (kind.size == 1) kind[0] + "/*" else "*/*"
        val i = (if (some.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]).putExtra(Intent.EXTRA_SUBJECT, some[0].name).putExtra(Intent.EXTRA_TITLE, some[0].name) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u)).setType(t).setPackage(APP).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri(null, u[0]).apply { for (x in u.drop(1)) addItem(ClipData.Item(x)) }
        return try { a.startActivity(i); note(a, some); true } catch (e: Exception) { android.util.Log.w("SyedGallery", "drive", e); android.widget.Toast.makeText(a, if (there(a)) "Google Drive does not take this file" else "Google Drive is not on this phone", android.widget.Toast.LENGTH_LONG).show(); false } }
    fun media(a: Activity, l: List<Media>) = send(a, l.map { of(a, it) }).also { if (it && l.size > MOST) android.widget.Toast.makeText(a, "The first $MOST go now, then do the others", android.widget.Toast.LENGTH_LONG).show() }

    // what was handed over already, so that nothing goes twice by mistake
    private var gone: HashSet<String>? = null
    @Synchronized private fun all(c: Context): HashSet<String> = gone ?: HashSet<String>().also { s -> try { File(c.filesDir, "drive.txt").forEachLine { x -> if (x.isNotEmpty()) s += x } } catch (_: Exception) { }; gone = s }
    @Synchronized fun sent(c: Context, x: One) = x.key in all(c)
    @Synchronized private fun note(c: Context, l: List<One>) { last = l; val s = all(c); val n = l.map { it.key }.filter { s.add(it) }; if (n.isNotEmpty()) try { File(c.filesDir, "drive.txt").appendText(n.joinToString("\n", postfix = "\n")) } catch (_: Exception) { } }
    @Volatile var last: List<One> = emptyList(); private set
    @Synchronized fun again(c: Context, l: List<One>) { last = emptyList(); val s = all(c); l.forEach { s -= it.key }; try { File(c.filesDir, "drive.txt").writeText(s.joinToString("\n", postfix = "\n")) } catch (_: Exception) { } }
}
