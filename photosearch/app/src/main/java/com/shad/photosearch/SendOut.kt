package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.net.Uri

/** Hands files to the phone's own share list, or to one app. Any number: Android carries about 500 in one go, so more than that go in parts, one touch each. */
object SendOut {
    const val MOST = 500
    /** the words of the box for Samsung's Secure Folder. It is reached through the phone's share list; no app can open it by itself */
    const val SECURE = "Secure Folder"; const val SAMSUNG = "Only for Samsung users"
    /** the question for the next part stands open */
    var more = false; private set
    fun intent(l: List<Uri>, mime: String): Intent = (if (l.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, l[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(l)))
        .setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", l[0]).apply { for (x in l.drop(1)) addItem(ClipData.Item(x)) } }
    /** the share list without Gallery itself in it */
    fun chooser(a: Activity, i: Intent): Intent = Intent.createChooser(i, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(a, ShareInActivity::class.java)))
    /** one kind for all of them: a real one, or image, video, or anything */
    fun kind(l: List<String>): String { val d = l.distinct(); if (d.size == 1) return d[0].ifEmpty { "*/*" }; val h = d.map { it.substringBefore('/') }.distinct(); return if (h.size == 1 && h[0].isNotEmpty() && h[0] != "*") h[0] + "/*" else "*/*" }
    /** [app]: goes straight there and not to the list; [no]: what is said when nothing takes them */
    fun go(a: Activity, l: List<Uri>, mime: String, app: String? = null, no: String = "No app can take ${if (l.size == 1) "it" else "these"}", from: Int = 0) { val part = l.drop(from).take(MOST); if (part.isEmpty()) return
        try { val i = intent(part, mime); a.startActivity(if (app != null) i.setPackage(app) else chooser(a, i)) } catch (_: Exception) { android.widget.Toast.makeText(a, no, android.widget.Toast.LENGTH_LONG).show(); return }
        val end = from + part.size; if (end < l.size) { var next = false; Sheet(a, "$end of ${l.size} are handed over", "The phone takes $MOST at a time.").apply { buttons("Next ${minOf(MOST, l.size - end)}") { next = true; more = false; go(a, l, mime, app, no, end); true }; more = true; d.setOnDismissListener { if (!next) { more = false; if (a is ShareInActivity) a.finish() } } }.show() } }
}
