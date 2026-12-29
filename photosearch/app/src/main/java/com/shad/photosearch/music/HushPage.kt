package com.shad.photosearch

import android.net.Uri
import android.os.Environment
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import kotlin.math.max

/** Clean voice: records with the noise taken out, or takes it out of something that is already there. */
class HushPage(private val a: MainActivity) : Screen {
    override val title = "Clean voice"; override val tag = "hush"; private val box = vbox(a); override val view: View = scroll(a, box); private var force = Api.sp.getInt("hush", 1).coerceIn(0, 2)
    override fun start() { box.removeAllViews()
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Record a clean voice")); addView(Ui.label(a, "The microphone listens the way it does in a call: the voice stays, the room gets quiet.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 12)) }); val on = Capture.running && Capture.kind == "voice"
            addView(Ui.button(a, if (on) "Stop" else "Start recording") { if (on) Capture.stop(a) else Capture.begin(a, "voice"); box.postDelayed({ if (a.page === this@HushPage) start() }, 700) }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2) }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Clean what you already have")); addView(Ui.label(a, "Takes hiss, fans and traffic out of a sound or a video. A new file is made, the first one stays.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 6)) })
            addView(flow(a).apply { for ((i, s) in listOf("Gentle", "Normal", "Strong").withIndex()) addView(Ui.chip(a, s, i == force) { force = i; Api.sp.edit().putInt("hush", i).apply(); start() }) })
            addView(tiles(a, tile(a, "audio", "A sound", true) { SongSheet.pick(a) { s -> clean(s.uri, s.name, false) } }, tile(a, "video", "A video", false) { Pick.one(a, "video/*") { u -> clean(u, "Video", true) } })) }) }
    private fun clean(u: Uri, name: String, film: Boolean) { val app = a.applicationContext; var off = false; val s = Sheet(a, "Cleaning", name); val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent) }; s.box.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(a, 10)).apply { bottomMargin = Ui.dp(a, 12) }); s.box.addView(Ui.button(a, "Stop", false) { off = true }); s.d.setCancelable(false); s.show(); var told = 0L
        val to = Safe.free(publicDir(if (film) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC, "Clean voice"), Safe.cleanName(name).take(80).ifEmpty { "Sound" } + " clean " + Tools.stamp() + if (film) ".mp4" else ".m4a"); val tmp = File(app.cacheDir, "hush.mp4")
        bg { val why = try { HushFile.run(app, u, tmp, listOf(0.6f, 1f, 1.7f)[force], { off }) { v -> val t = System.currentTimeMillis(); if (t - told > 120) { told = t; ui { bar.progress = (v * 1000).toInt() } } }; tmp.copyTo(to, true); Safe.rescan(app, to); null } catch (e: Throwable) { android.util.Log.w("SyedGallery", "hush", e); if (off) "" else "This file could not be cleaned" } finally { tmp.delete() }
            ui { s.close(); if (a.isDestroyed) return@ui; if (why == null) { Lib.load(app, true); Sheet(a, "It is clean", "${to.name} is in the folder ${to.parentFile?.name}.").apply { row("play", "Play it") { Capture.play(a, to) }; row("send", "Share") { Docs.share(a, to) } }.show() } else if (why.isNotEmpty()) a.toast(why) } } }
}
