package com.shad.photosearch

import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** What shows under All on the first page. Nothing is moved or deleted here. */
class HomePage(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Photos page"; override val tag = "home"; private val ear: () -> Unit = { if (box.childCount == 0) draw() }
    private fun card() = Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); box.addView(this) }
    private fun draw() { box.removeAllViews(); box.addView(Ui.label(a, "What is off here stays in Albums, in search and on the phone.", 13f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(Ui.dp(a, 6), 0, Ui.dp(a, 6), Ui.dp(a, 12)) })
        card().apply { addView(optRow(a, "All videos", "", SwitchView(a, Opt.homeVideos) { Opt.homeVideos = it })); addView(optRow(a, "All screenshots", "", SwitchView(a, Opt.homeShots) { Opt.homeShots = it })) }
        val l = Lib.albums.filter { !it.locked }.sortedByDescending { it.items.size }; if (l.isEmpty()) return
        card().apply { for (x in l) addView(hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)); addView(cover(a, x.items.firstOrNull(), 48)); addView(vbox(a).apply { addView(Ui.label(a, x.name, 15f, Ui.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(Ui.label(a, "%,d".format(java.util.Locale.ENGLISH, x.items.size), 12f, Ui.muted).apply { setPadding(0, Ui.dp(a, 3), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(a, 10) }); addView(SwitchView(a, !Opt.quiet(x.key)) { on -> if (on == Opt.quiet(x.key)) Opt.quietFlip(x.key) }) }) } }
    override fun start() { Lib.listen(ear); if (box.childCount < 3) draw() }
    override fun stop() = Lib.unlisten(ear)
}

class ToolsTab(private val a: MainActivity) : Screen {
    private val box = vbox(a); override val view: View = scroll(a, box).apply { setPadding(paddingLeft - Ui.dp(a, 4), paddingTop, paddingRight - Ui.dp(a, 4), 0); low = Ui.dp(a, 104) /* the floating bar and a little air */ }; override val title = "Tools"
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "search", "Search") { a.open("Search", SearchPage(a)) }); box.addView(NamedBtn(a, "gear", "Settings") { a.open("Settings", SettingsPage(a)) }) }
    override fun start() { box.removeAllViews(); box.addView(toolGroups(a)); a.headline(title) }
}
