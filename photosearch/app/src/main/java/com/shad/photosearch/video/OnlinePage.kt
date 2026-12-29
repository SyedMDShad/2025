package com.shad.photosearch

import android.content.ClipboardManager
import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.net.URL

/** the player as a tool of its own: a link, a file, and what was played before */
class OnlinePage(private val a: MainActivity) : Screen {
    override val title = "Video player"; override val tag = "player"; private val box = vbox(a); override val view: View = scroll(a, box); private var text = ""
    override fun start() { box.removeAllViews(); val f = edit(a, "Link of a video", text).apply { inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO; setSingleLine(); setOnEditorActionListener { v, _, _ -> run(v.text.toString()); true } }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Play a link")); addView(f); addView(tiles(a, Ui.button(a, "Paste", false) { val c = a.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(a)?.toString() ?: ""; val u = Links.address(c); if (u == null) a.toast("There is no link to paste") else { f.setText(u); run(u) } }, Ui.button(a, "Play") { run(f.text.toString()) }).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 8) })
            addView(Ui.label(a, "Video files, m3u8 streams, channel lists, Google Drive and Dropbox links, and pages that show a video. From a browser: Share, then Gallery. YouTube gives its videos only to its own app.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.2f); setPadding(0, Ui.dp(a, 6), 0, 0) }) })
        box.addView(Ui.card(a).apply { addView(linkRow(a, "folder", "Open a video of this phone", "") { Pick.one(a, "video/*") { u -> a.startActivity(Intent(a, ViewerActivity::class.java).setDataAndType(u, "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }) })
        val l = Links.old(); if (l.isNotEmpty()) box.addView(Ui.card(a).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(a, 12); addView(Ui.title(a, "Played before")); for (x in l) { val w = Watch.of(Watch.key(x.url, 0)); addView(linkRow(a, "play", x.name, listOf(try { URL(x.url).host.removePrefix("www.") } catch (_: Exception) { "" }, if (w != null && w.pos > 10_000 && w.dur > 0) "${Media.clock(w.dur - w.pos)} left" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")) { Links.play(a, x) }.apply { setOnLongClickListener { Sheet(a, x.name).apply { row("clone", "Copy the link") { copyText(a, x.url) }; row("close", "Take out of this list") { Links.drop(x); start() } }.show(); true } }) } }) }
    private fun run(t: String) { text = t.trim(); a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(box.windowToken, 0); if (text.isEmpty()) a.toast("Paste a link first") else Links.start(a, text) }
}
