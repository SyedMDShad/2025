package com.shad.photosearch

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** What the camera pack holds, and getting or removing it. */
@SuppressLint("SetTextI18n")
class PackPage(private val a: Host) : Screen {
    override val title = "Camera pack"; override val tag = "pack"; private val box = vbox(a); override val view: View = scroll(a, box); private val foot = vbox(a); private var shown = -9; private var bar: ProgressBar? = null; private var part: android.widget.TextView? = null; private var say: android.widget.TextView? = null; private val ear: () -> Unit = { draw() }
    init { box.clipChildren = false; box.clipToPadding = false; val m = Ui.dp(a, 8)
        box.addView(Ui.card(a).apply { for (l in listOf(listOf("f" to "Lilac Mist", "f" to "Miami Pop", "f" to "Sakura", "f" to "Apricot"), listOf("s" to "Fox", "s" to "Rose band", "s" to "Crescent band", "s" to "Heart glasses"))) addView(LinearLayout(a).apply { for ((k, n) in l) addView(object : ImageView(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(Pack.face(a, k, n)); rounded(this, 16); contentDescription = n }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(m / 2, m / 2, m / 2, m / 2) }) })
            addView(LinearLayout(a).apply { setPadding(0, m, 0, 0); for ((k, n) in listOf("looks" to "filters", "stickers" to "stickers", "makeup" to "makeup looks")) addView(vbox(a).apply { addView(Ui.label(a, "${Pack.count(a, k)}", 25f, Ui.text).apply { typeface = Ui.head; gravity = Gravity.CENTER }); addView(Ui.label(a, n, 13f, Ui.muted).apply { gravity = Gravity.CENTER }) }, LinearLayout.LayoutParams(0, -2, 1f)) }); addView(small(a, "All in one file")) })
        foot.clipChildren = false; foot.clipToPadding = false; box.addView(foot) }
    override fun start() { Pack.ready(a); Pack.ears += ear; shown = -9; draw() }
    override fun stop() { Pack.ears -= ear }
    private fun line(t: String) = Ui.label(a, t, 14f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 14)) }
    private fun draw() { val s = Pack.state; if (s != shown) { shown = s; foot.removeAllViews(); bar = null; part = null; say = null
            when (s) { Pack.READY -> foot.addView(Ui.card(a).apply { addView(hbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 12)); addView(FrameLayout(a).apply { background = Ui.roundBg(a, AppTheme.look?.good ?: 0xFF1D7F62.toInt(), 99, 0); addView(IconView(a, "check", Color.WHITE, 18), FrameLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)).apply { marginEnd = Ui.dp(a, 12) }); addView(vbox(a).apply { addView(Ui.label(a, "On this phone", 17f, Ui.text, true).apply { typeface = Ui.head }); addView(Ui.label(a, Pack.words(Pack.SIZE), 13f, Ui.muted)) }) })
                    addView(line("Everything is ready in the camera, also without internet.")); addView(Ui.button(a, "Remove", false) { Sheet(a, "Remove the camera pack?", "It can be downloaded again.").apply { buttons("Remove", true) { Pack.remove(a); true } }.show() }, LinearLayout.LayoutParams(-1, -2)); addView(small(a, "What came with the app, and your photos, stay")) })
                Pack.COMING, Pack.PAUSED -> foot.addView(Ui.card(a).apply { addView(hbox(a).apply { addView(Ui.label(a, if (s == Pack.COMING) "Downloading" else "Paused", 18f, Ui.text, true).apply { typeface = Ui.head }, LinearLayout.LayoutParams(0, -2, 1f)); part = Ui.label(a, "", 16f, Ui.accent, true); addView(part) })
                    bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10)).apply { setMargins(0, Ui.dp(a, 12), 0, Ui.dp(a, 10)) }); say = Ui.label(a, "", 13.5f, Ui.muted); addView(say)
                    addView(pair(a, "Cancel", if (s == Pack.COMING) "Pause" else "Go on", first = { Pack.cancel(a) }, second = { if (s == Pack.COMING) Pack.pause() else Pack.start(a) })) }).also { foot.addView(small(a, "You can leave this page. It goes on where it stopped if the internet drops.")) }
                else -> { foot.addView(Ui.card(a).apply { addView(Ui.label(a, Pack.words(Pack.SIZE), 19f, Ui.text, true).apply { typeface = Ui.head; setPadding(0, 0, 0, Ui.dp(a, 6)) }); addView(line("One time. After that it works without internet and stays when Gallery is updated.")); say = Ui.label(a, "", 13.5f, Ui.warn).apply { setPadding(0, 0, 0, Ui.dp(a, 10)) }; addView(say); addView(Ui.button(a, "Download") { Pack.start(a) }, LinearLayout.LayoutParams(-1, -2)) }); foot.addView(switchCard(a, "Only on Wi-Fi", Opt.bool("pack_wifi", false)) { Opt.set("pack_wifi", it) }) } } }
        val k = Pack.got * 1000 / Pack.SIZE; bar?.progress = k.toInt(); part?.text = "${k / 10}%"; say?.let { it.text = if (Pack.bad.isNotEmpty()) Pack.bad else if (s == Pack.NONE) "" else "${Pack.words(Pack.got)} of ${Pack.words(Pack.SIZE)}"; it.visibility = if (it.text.isEmpty()) View.GONE else View.VISIBLE } }
}
