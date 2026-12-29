package com.shad.photosearch

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.shad.syed.core.Api
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File

/** Files of other apps: Gallery stands in their lists, shows what it can do, and hands everything on. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class ArriveTest {
    private val c get() = RuntimeEnvironment.getApplication()
    @Before fun begin() { Api.init(c); Api.sp.edit().clear().commit() }
    private fun rest(k: Int = 12) = repeat(k) { Thread.sleep(25); shadowOf(Looper.getMainLooper()).idle() }
    private fun give(u: String, b: ByteArray): Uri { val x = Uri.parse(u); repeat(4) { shadowOf(c.contentResolver).registerInputStreamSupplier(x) { b.inputStream() } }; return x }
    private fun box(v: View, name: String): View? { if (v.hasOnClickListeners() && (v.contentDescription ?: (v as? android.widget.TextView)?.text)?.toString()?.startsWith(name) == true) return v; if (v is ViewGroup) for (i in 0 until v.childCount) box(v.getChildAt(i), name)?.let { return it }; return null }
    private fun touch(name: String) { val v = box(ShadowDialog.getLatestDialog().window!!.decorView, name); assertNotNull("$name is there", v); v!!.performClick(); rest() }
    private fun came(i: Intent) = Robolectric.buildActivity(ShareInActivity::class.java, i).setup().also { rest() }
    private fun takes(i: Intent) = c.packageManager.queryIntentActivities(i, 0).map { it.activityInfo.name.substringAfterLast('.') }

    /** the share list and "Open with" of every other app */
    @Test fun standsInTheLists() { for (t in listOf("image/jpeg", "video/mp4", "audio/mpeg", "application/pdf", "text/plain", "application/zip", "application/octet-stream")) for (w in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) assertTrue("$w $t", "ShareInActivity" in takes(Intent(w).setType(t)))
        for ((t, p) in listOf("image/heic" to "ViewerActivity", "video/x-matroska" to "ViewerActivity", "audio/ogg" to "SongActivity", "application/pdf" to "FileActivity", "text/html" to "FileActivity", "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "FileActivity")) assertTrue("open $t", p in takes(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://150@media/external/file/7"), t))) }
    @Test fun knowsTheKind() { shadowOf(android.webkit.MimeTypeMap.getSingleton()).addExtensionMimeTypeMapping("mp4", "video/mp4"); val u = Uri.parse("content://other/1"); assertTrue(Arrive.of(c, u, "image/png").image); assertTrue("a star says nothing, the name does", Arrive.of(c, Uri.parse("content://other/clip.mp4"), "*/*").video); assertEquals("image/*", SendOut.kind(listOf("image/png", "image/jpeg"))); assertEquals("*/*", SendOut.kind(listOf("image/png", "video/mp4"))); assertEquals("video/mp4", SendOut.kind(listOf("video/mp4", "video/mp4")))
        assertEquals(2, Arrive.uris(Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(u, u))).size) }
    /** View, back, and the sheet is there again; Secure Folder opens the phone's own list with a copy, at once and without a word */
    @Test fun viewAndSend() { val b = ByteArray(300_000) { (it % 251).toByte() }; val u = give("content://150@media/external/images/media/9", b); val h = came(Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, u)); val a = h.get()
        for (n in listOf("View", "Edit", "Save", "Nearby", "Google Photos", "Drive", "Secure Folder Only for Samsung users", "Other apps")) assertNotNull(n, box(ShadowDialog.getLatestDialog().window!!.decorView, n)); assertNull(box(ShadowDialog.getLatestDialog().window!!.decorView, "Play"))
        touch("View"); val i = shadowOf(a).nextStartedActivity; assertEquals(ViewerActivity::class.java.name, i.component!!.className); assertEquals(u, i.data); assertFalse(a.isFinishing); h.pause().resume(); rest(); assertTrue(ShadowDialog.getLatestDialog().isShowing)
        touch("Secure Folder"); rest(20); val s = shadowOf(a).nextStartedActivity; assertEquals(Intent.ACTION_CHOOSER, s.action); @Suppress("DEPRECATION") val t = s.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!; assertEquals(Intent.ACTION_SEND, t.action); assertTrue(File(c.cacheDir, "shared").walk().filter { it.isFile }.any { it.readBytes().contentEquals(b) }); h.pause().resume(); assertTrue("back in the other app", a.isFinishing) }
    @Test fun aSoundPlays() { val h = came(Intent(Intent.ACTION_SEND).setType("audio/mpeg").putExtra(Intent.EXTRA_STREAM, Uri.parse("content://other/s"))); touch("Play"); assertEquals(SongActivity::class.java.name, shadowOf(h.get()).nextStartedActivity.component!!.className) }
    @Test fun aLinkGoesToThePlayer() { val h = came(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "look https://example.com/a.mp4")); assertEquals(LinkActivity::class.java.name, shadowOf(h.get()).nextStartedActivity.component!!.className); assertTrue(h.get().isFinishing) }
    /** any number goes: 1,200 files in three parts, none twice and none lost */
    @Test fun noLimit() { val a = Robolectric.buildActivity(Activity::class.java).setup().get(); a.setTheme(R.style.Main); val l = (1..1200).map { Uri.parse("content://x/$it") }; SendOut.go(a, l, "image/*"); val got = ArrayList<Uri>()
        while (true) { val s = shadowOf(a).nextStartedActivity ?: break; @Suppress("DEPRECATION") got += s.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)!!; if (got.size < 1200) { rest(2); touch("Next") } }; assertEquals(l, got); assertFalse(SendOut.more) }
    /** the owner's own meters must not get lost when a file is replaced */
    @Test fun ownMetersAreThere() = assertEquals(2, Power.meters.size)
}
