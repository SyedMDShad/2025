package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Choosing pictures for the tools of this app, or for another app that asks for one. */
class PickActivity : Host(), Chooser {
    companion object { /** the choice for a page of this app: any number, more than Android can carry from page to page */ @Volatile var many: List<Media>? = null }
    private var limit = 1; /** what the other app takes */ private var pics = true; private var films = true; private var sounds = false; private lateinit var list: P; override val choosing get() = limit != 1
    override fun home(): Screen { limit = if (intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)) intent.getIntExtra("max", 0) else 1; val t = (intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList() ?: listOf(intent.type ?: intent.data?.let { contentResolver.getType(it) } ?: "*/*")).map { it.lowercase() }; val any = t.any { it.startsWith("*") }
        fun takes(k: String) = any || t.any { it.startsWith("$k/") || it.endsWith("/$k") }
        pics = takes("image"); films = takes("video"); sounds = callingPackage != packageName && (takes("audio") || t.any { "ogg" in it }); if (!pics && !films) { if (sounds) return PickSound(this, limit) { out(it) }; pics = true; films = true }; list = P(); return list }
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); if (callingPackage != packageName) intent.removeExtra("album"); super.onCreate(b); if (!Lib.allowed(this)) askPerms(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO) { Lib.load(this, true) } else Lib.load(this) }
    private fun give(l: List<Media>) { if (l.isEmpty()) { toast("Choose a picture first"); return }; if (intent.getBooleanExtra("inside", false) && callingPackage == packageName) { many = l; setResult(Activity.RESULT_OK); finish(); return }; out(l.map { it.uri }) }
    private fun out(l: List<android.net.Uri>) { val i = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.data = l[0]; if (l.size > 1) i.clipData = ClipData.newRawUri("", l[0]).apply { for (u in l.drop(1)) addItem(ClipData.Item(u)) }; setResult(Activity.RESULT_OK, i); finish() }
    private inner class P : Screen { val box = vbox(this@PickActivity); override val view: View = box; override val title = if (limit == 1) "Choose one" else "Choose"; private var album = intent.getStringExtra("album") ?: "all"; private var big = false; private val chip = hbox(this@PickActivity)
        val grid: Grid = Grid(this@PickActivity, false) { l, i, _ -> give(listOf(l[i])) }; private val ear: () -> Unit = { draw() }
        init { grid.limit = limit; grid.canChoose = limit != 1; if (limit != 1) { grid.choose(true); grid.onChoose = { headline(title, if (grid.chosen.isEmpty()) "Touch the ones you want" else "${grid.chosen.size} chosen") } }
            val m = Ui.dp(this@PickActivity, 14); box.addView(chip, LinearLayout.LayoutParams(-1, -2).apply { setMargins(m, 0, m, Ui.dp(this@PickActivity, 6)) }); box.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f)) }
        fun draw() { val k = Lib.album(album) ?: Lib.album("all")!!; grid.set(k.items.filter { if (it.video) films else pics }.let { x -> if (big) x.sortedByDescending { it.size } else x }, if (Lib.ready) "Nothing here" else "Looking for your pictures…"); chip.removeAllViews()
            chip.addView(Ui.chip(this@PickActivity, k.name + "  ⌄", true) { Sheet(this@PickActivity, "Albums").apply { row("image", "All photos") { album = "all"; draw() }; row("heart", "Favorites") { album = "favorites"; draw() }; for (x in Lib.albums) if (!x.locked) row("folder", x.name, x.items.size.toString()) { album = x.key; draw() } }.show() }); chip.addView(Ui.chip(this@PickActivity, "Biggest", big) { big = !big; draw() }); if (sounds) chip.addView(Ui.chip(this@PickActivity, "Sounds", false) { open("", PickSound(this@PickActivity, limit) { out(it) }) }) }
        override fun head(box: LinearLayout) { box.addView(IconBtn(this@PickActivity, "close", "Cancel") { setResult(RESULT_CANCELED); finish() }); if (limit != 1) box.addView(IconBtn(this@PickActivity, "check", "Done", Ui.accent) { give(grid.chosen.toList()) }) }
        override fun start() { Lib.listen(ear); draw() }; override fun stop() = Lib.unlisten(ear) }
}
