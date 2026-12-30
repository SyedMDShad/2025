package com.shad.photosearch

import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Everything the owner can choose about the page Sensitive. */
class SensOpt(private val a: MainActivity) : Screen, Hidden {
    override val title = "Sensitive settings"; private val box = vbox(a); override val view: View = scroll(a, box); private var wide = false
    private fun part(name: String, vararg v: View) { box.addView(partHead(a, name).apply { setPadding(Ui.dp(a, 6), Ui.dp(a, 4), 0, Ui.dp(a, 10)) }); box.addView(Ui.card(a).apply { val p = Ui.dp(a, 16); setPadding(p, Ui.dp(a, 6), p, Ui.dp(a, 6)); for (x in v) addView(x) }) }
    private fun sw(name: String, sub: String, on: Boolean, f: (Boolean) -> Unit) = optRow(a, name, sub, SwitchView(a, on) { f(it) })
    private fun chips(l: List<String>, now: Int, sub: String, f: (Int) -> Unit) = vbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 8)); addView(flow(a).apply { l.forEachIndexed { i, s -> addView(Ui.chip(a, s, i == now) { if (i != now) { f(i); draw() } }) } }); if (sub.isNotEmpty()) addView(Ui.label(a, sub, 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 6), 0, 0) }) }
    override fun start() { if (Sens.shut(a)) return; draw() }
    private fun then(i: Int) { Sens.then = i; Sens.load(a) { Lib.sort(); Sens.gather(a) } }

    internal fun draw() { val y = (view as Roll).scrollY; box.removeAllViews()
        part("What to look for", *Sens.KINDS.map { k -> sw(k.name, "", Sens.looksFor(k)) { Sens.looksFor(k, it); Sens.load(a) } }.toTypedArray())
        part("When to scan", chips(listOf("By hand", "By itself"), if (Sens.auto) 1 else 0, if (Sens.auto) "Only while charging, with the screen off. After the first full scan it looks at new files only, so the battery is not used up." else "Only when you touch Scan now.") { Sens.auto = it == 1; SensJob.plan(a.applicationContext) },
            chips(Sens.HEATS.map { if (it == Sens.ANY) "No limit" else "$it °C" }, Sens.HEATS.indexOf(Sens.heat), HEAT) { Sens.heat = Sens.HEATS[it] })
        part("What to do with what is found", *listOf("Only list them" to "They stay where they are", "Hide from Photos" to "Seen only on this page, not in Photos, Albums and search", "Move to a folder" to "Into Pictures, Sensitive, and hidden from Photos. Other apps can still see that folder").mapIndexed { i, (t, s) -> optRow(a, t, s, IconView(a, "check", if (Sens.then == i) Ui.accent else 0, 22)).apply { isFocusable = true; Ui.pressable(this); contentDescription = t + if (Sens.then == i) ", chosen" else ""; setOnClickListener { if (Sens.then != i) { if (i == Sens.MOVE) Act.ready(a) { then(i); draw() } else { then(i); draw() } } } } }.toTypedArray(),
            Ui.label(a, "\"Not sure\" always waits for you.", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 10)) })
        part("How strict", chips(listOf("Low", "Medium", "High"), Sens.strict, "High finds more, but makes more mistakes. No new scan is needed.") { Sens.strict = it; Sens.load(a) })
        val all = sw("All folders", if (Sens.everywhere) "" else "Off: only the ones chosen below", Sens.everywhere) { Sens.everywhere = it; if (!it && Sens.folders.isEmpty()) Sens.folders = Lib.albums.filter { x -> CHAT.any { w -> x.name.contains(w, true) } }.map { x -> x.key }.toSet(); draw() }
        part("Where to look", *(if (Sens.everywhere) arrayOf(all) else arrayOf(all, folders())))
        part("Keep it closed", sw("Open with PIN or finger", "The same PIN as Private", Sens.pin) { on -> Lock.guard(a) { Sens.pin = on; draw() } }, sw("Blur the pictures", "While marking, hold one to see it clearly", Sens.fog) { Sens.fog = it }, sw("Tell me when something is found", "After a scan by itself. A quiet notice, no picture in it", Sens.tell) { Sens.tell = it; if (it) a.askPerms(android.Manifest.permission.POST_NOTIFICATIONS) { } })
        part("Mistakes", linkRow(a, "select", "Marked \"Not sensitive\"", if (Sens.not.isEmpty()) "None yet" else "${n(Sens.not.size)}, never picked again") { a.open("Not sensitive", SensGroup(a, Sens.NOT)) })
        box.addView(Ui.card(a).apply { addView(hbox(a).apply { addView(iconTile(a, "shield", Boxes.ink("Photo"), 44)); addView(vbox(a).apply { addView(Ui.label(a, "Never deletes by itself", 15f, Ui.text, true)); addView(Ui.label(a, "Only you can delete. It can take a harmless picture for a bad one, and it can miss one.", 12.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, Ui.dp(a, 5), 0, 0) }) }, LinearLayout.LayoutParams(0, -2, 1f)) }) })
        view.post { view.scrollTo(0, y) } }
    private fun folders(): View { val on = Sens.folders; val l = Lib.albums.filter { it.dir != null && !it.locked }.sortedWith(compareByDescending<Album> { it.key in on }.thenByDescending { x -> FIRST.any { x.name.contains(it, true) } }.thenByDescending { it.items.size }); val few = if (wide) l else l.take(maxOf(8, on.size))
        return vbox(a).apply { setPadding(0, 0, 0, Ui.dp(a, 8)); addView(flow(a).apply { for (x in few) addView(Ui.chip(a, x.name, x.key in on) { Sens.folders = if (x.key in on) on - x.key else on + x.key; draw() }); if (few.size < l.size) addView(Ui.chip(a, "More folders", false) { wide = true; draw() }) })
            val c = l.filter { it.key in on }; addView(Ui.label(a, "${n(c.size, "folder")}, ${"%,d".format(java.util.Locale.ENGLISH, c.sumOf { it.items.size })} photos and videos", 12.5f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, 0) }) } }
    companion object {
        private const val HEAT = "How warm the phone may get while a scan by hand goes on. Then it rests until it is a degree cooler. With no limit it goes on however warm it gets: that uses the battery faster, and the phone may still slow itself down."
        /** the same choice from the page with the scan */
        fun heats(a: MainActivity, then: () -> Unit) { val s = Sheet(a, "Rest when it is warmer than", HEAT); s.box.addView(flow(a).apply { for (t in Sens.HEATS) addView(Ui.chip(a, Sens.heatName(t), t == Sens.heat) { Sens.heat = t; s.close(); then() }) }); s.show() }
        private val CHAT = listOf("whatsapp", "telegram", "messenger", "download"); private val FIRST = CHAT + listOf("camera", "screenshots") }
}
