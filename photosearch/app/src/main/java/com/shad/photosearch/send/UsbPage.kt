package com.shad.photosearch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File

class UsbPage(private val a: MainActivity) : Screen {
    companion object { /** chosen on another page, waiting to be copied to the drive */ var give: List<Media>? = null }
    /** only this page has them; opened the next time it is empty-handed again */
    private var hand: List<Media>? = give.also { give = null }
    override val title = "Pen drive"; override val tag = "usb"; private val cap = vbox(a); private val list = LowList(a, Ui.dp(a, 10)); private val foot = vbox(a); private var vol: StorageVolume? = null; private var tree: Uri? = null; private val way = ArrayList<Pair<String, String>>(); private var l: List<Stick> = emptyList(); private val chosen = LinkedHashSet<Stick>(); private var busy = false
    override val view: View = vbox(a).apply { val m = Ui.dp(a, 16); cap.setPadding(m, 0, m, 0); cap.clipChildren = false; cap.clipToPadding = false; clipChildren = false; list.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), 0); list.clipToPadding = false; list.overScrollMode = View.OVER_SCROLL_NEVER; list.layoutManager = GridLayoutManager(a, 4); addView(cap); addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); foot.setPadding(m, Ui.dp(a, 4), m, a.bottomInset + Ui.dp(a, 10)); foot.clipChildren = false; foot.clipToPadding = false; addView(foot) }
    private class H(v: View, val pic: ImageView, val sign: IconView, val name: android.widget.TextView, val play: View, val mark: Mark) : RecyclerView.ViewHolder(v)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { val pic = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }; rounded(pic, 16); val sign = IconView(a, "folder", Boxy.ink("image"), 30); val name = Ui.label(a, "", 11f, Ui.text).apply { gravity = Gravity.CENTER; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }; val play = IconView(a, "play", 0xFFFFFFFF.toInt(), 22); val mark = Mark(a); val g = Ui.dp(a, 4)
            val v = object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { setPadding(g, g, g, g); layoutParams = RecyclerView.LayoutParams(-1, -2); addView(pic, FrameLayout.LayoutParams(-1, -1)); addView(sign, FrameLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30), Gravity.CENTER_HORIZONTAL).apply { topMargin = Ui.dp(a, 14) }); addView(name, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(g, 0, g, g) }); addView(play, FrameLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22), Gravity.CENTER)); addView(mark, FrameLayout.LayoutParams(-1, -1)); isFocusable = true }
            return H(v, pic, sign, name, play, mark).also { h -> v.setOnClickListener { l.getOrNull(h.bindingAdapterPosition)?.let(::touch) }; v.setOnLongClickListener { l.getOrNull(h.bindingAdapterPosition)?.let { if (!it.dir) { flip(it) } }; true } } }
        override fun onBindViewHolder(h: H, i: Int) { val s = l[i]; val p = s.shows; h.sign.visibility = if (p) View.GONE else View.VISIBLE; h.sign.set(if (s.dir) "folder" else "doc", if (s.dir) Boxy.ink("image") else Ui.muted); h.name.visibility = h.sign.visibility; h.name.text = s.name; h.play.visibility = if (s.mime.startsWith("video/")) View.VISIBLE else View.GONE; h.pic.background = Ui.roundBg(a, Ui.track, 16, 0); if (p) Glide.with(h.pic).load(s.uri).override(260).centerCrop().into(h.pic) else Glide.with(h.pic).clear(h.pic); h.mark.set(chosen.isNotEmpty() && !s.dir, s in chosen); h.itemView.contentDescription = s.name + if (s in chosen) ", chosen" else "" }
        override fun onViewRecycled(h: H) { if (!a.isDestroyed) Glide.with(h.pic).clear(h.pic) } }
    init { list.adapter = ad }
    private val manager = a.getSystemService(StorageManager::class.java); private var ear: StorageManager.StorageVolumeCallback? = null
    override fun start() { if (ear == null) ear = object : StorageManager.StorageVolumeCallback() { override fun onStateChanged(v: StorageVolume) { mainHandler.postDelayed({ if (!a.isDestroyed) look() }, 400) } }.also { try { manager.registerStorageVolumeCallback(a.mainExecutor, it) } catch (_: Exception) { } }; look() }
    override fun stop() { ear?.let { try { manager.unregisterStorageVolumeCallback(it) } catch (_: Exception) { } }; ear = null }
    override fun onBack(): Boolean { if (chosen.isNotEmpty()) { chosen.clear(); ad.notifyDataSetChanged(); feet(); a.headline(); return true }; if (way.size > 1) { way.removeAt(way.size - 1); read(); return true }; return false }
    override fun head(box: LinearLayout) { if (tree != null && l.any { !it.dir }) box.addView(NamedBtn(a, "select", "All", about = "Choose all") { val x = l.filter { !it.dir }; if (chosen.size == x.size) chosen.clear() else chosen += x; ad.notifyDataSetChanged(); feet() }) }
    private fun look() { if (busy) return; val v = Usb.volumes(a).let { all -> all.firstOrNull { it.uuid == vol?.uuid } ?: all.firstOrNull() }; val t = v?.let { Usb.tree(a, it) }; if (v?.uuid != vol?.uuid || t != tree) { way.clear(); chosen.clear(); l = emptyList(); ad.notifyDataSetChanged() }; vol = v; tree = t
        if (v == null) { empty("Plug in a pen drive", "It shows here by itself. A memory card works too."); return }; if (t == null) { empty("${name(v)} is plugged in", "Android asks once if Gallery may open it. On the next page touch \"Use this folder\", then \"Allow\".", "Open it") { ask(v) }; return }
        if (way.isEmpty()) way += DocumentsContract.getTreeDocumentId(t) to name(v); read() }
    private fun name(v: StorageVolume) = v.getDescription(a) ?: "Pen drive"
    private fun empty(t: String, s: String, b: String = "", f: () -> Unit = {}) { l = emptyList(); ad.notifyDataSetChanged(); foot.removeAllViews(); cap.removeAllViews(); cap.addView(vbox(a).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, Ui.dp(a, 60), 0, 0); addView(IconView(a, "usb", Boxy.ink("image"), 54), LinearLayout.LayoutParams(Ui.dp(a, 54), Ui.dp(a, 54))); addView(Ui.label(a, t, 18f, Ui.text, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 18), 0, 0) }); addView(small(a, s)); if (b.isNotEmpty()) addView(Ui.button(a, b) { f() }.apply { layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(a, 10) } }) }); a.headline() }
    private fun ask(v: StorageVolume) = a.ask(v.createOpenDocumentTreeIntent()) { r -> val u = r.data?.data ?: return@ask; try { a.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) { try { a.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { } }; if (Usb.tree(a, v) == null) a.toast("That was another place. Choose the pen drive itself."); look() }
    private fun read() { val t = tree ?: return; val v = vol ?: return; val id = way.last().first; bg { val r = try { Usb.list(a, t, id) } catch (_: Exception) { null }; val room = Usb.room(a, v, r?.firstOrNull { !it.dir }?.uri ?: r?.firstOrNull()?.uri); ui { if (a.isDestroyed || tree != t || way.lastOrNull()?.first != id) return@ui; if (r == null) { empty("The drive does not answer", "Take it out and plug it in again."); return@ui }; draw(name(v), r, room) } } }
    internal fun draw(name: String, r: List<Stick>, room: Pair<Long, Long>?) { val keep = chosen.map { it.id }.toSet(); l = r; chosen.clear(); chosen += r.filter { it.id in keep }; ad.notifyDataSetChanged(); cap.removeAllViews()
        cap.addView(Ui.card(a).apply { val q = Ui.dp(a, 16); setPadding(q, q, q, q); addView(hbox(a).apply { addView(iconTile(a, "usb", Boxy.ink("image"), 52)); addView(vbox(a).apply { addView(hbox(a).apply { addView(Ui.label(a, name, 16f, Ui.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)); if (room != null) addView(Ui.label(a, "${SpacePage.words(room.first).let { w -> if (w.substringAfter(' ') == SpacePage.words(room.second).substringAfter(' ')) w.substringBefore(' ') else w }} of ${SpacePage.words(room.second)} free", 12.5f, Ui.muted)) })
            if (room != null) addView(ProgressBarView(a, 1f - room.first / room.second.toFloat()), LinearLayout.LayoutParams(-1, Ui.dp(a, 14)).apply { topMargin = Ui.dp(a, 10) }) }, LinearLayout.LayoutParams(0, -2, 1f)) }) })
        if (way.size > 1) cap.addView(Ui.label(a, way.drop(1).joinToString("  ›  ") { it.second }, 13f, Ui.muted).apply { setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 8)) }); if (r.isEmpty()) cap.addView(small(a, "This folder is empty")); feet(); a.headline() }
    private fun feet() { foot.removeAllViews(); foot.addView(small(a, if (chosen.isEmpty()) "Hold a picture to choose it" else "${chosen.size} selected, ${SpacePage.words(chosen.sumOf { it.size })}")); fun btn(t: String, on: Boolean, f: () -> Unit) { foot.addView(Ui.button(a, t, on) { f() }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 12) } }) }; if (chosen.isNotEmpty()) btn("Copy to the phone", true) { toPhone() }; val g = hand; btn(if (g == null) "Copy from the phone" else "Copy ${n(g.size)} here", g != null) { fromPhone() } }
    private fun flip(s: Stick) { if (!chosen.remove(s)) chosen += s; ad.notifyItemRangeChanged(0, l.size); feet() }
    private fun touch(s: Stick) { when { s.dir -> { chosen.clear(); way += s.id to s.name; read() }; chosen.isNotEmpty() -> flip(s); s.shows -> a.startActivity(Intent(a, ViewerActivity::class.java).setDataAndType(s.uri, s.mime)); else -> try { a.startActivity(Intent(a, FileActivity::class.java).setAction(Intent.ACTION_VIEW).setDataAndType(s.uri, s.mime)) } catch (_: Exception) { a.toast("This file cannot be opened here") } } }
    private fun toPhone() { val x = chosen.toList(); val app = a.applicationContext; val by = HashMap<Media, Stick>(); val m = x.map { s -> Media().apply { name = s.name; size = s.size; mime = s.mime }.also { by[it] = s } }; val rest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Pen drive")
        fun go(dir: File) { busy = true; val made = java.util.Collections.synchronizedList(ArrayList<File>()); Act.job(a, "Copying to the phone", m.size, "copied to the phone", { step -> val r = Usb.many(m, step) { k -> val s = by[k]!!; made += Usb.take(app, s, if (s.shows) dir else rest) }; Safe.rescan(app, *made.toTypedArray()); r }) { r -> busy = false; if (r.done > 0) { chosen.clear(); ad.notifyDataSetChanged(); feet() }; look() } }
        if (x.none { it.shows }) go(rest) else Act.chooseAlbum(a, "Copy ${n(x.size)} to") { go(it) } }
    private fun fromPhone() { val t = tree ?: return; val into = DocumentsContract.buildDocumentUriUsingTree(t, way.last().first); val there = l.toList(); val app = a.applicationContext; fun go(x: List<Media>) { busy = true; Act.job(a, "Copying to the drive", x.size, "copied to the drive", { step -> Usb.many(x, step) { Usb.give(app, it, into, there) } }) { busy = false; look() } }; val g = hand; if (g != null) { hand = null; feet(); go(g) } else Pick.some(a, 0, "*/*") { go(it) } }
}

/** how full it is */
@android.annotation.SuppressLint("ViewConstructor")
class ProgressBarView(c: Context, private val part: Float) : View(c) { private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); init { background = Ui.roundBg(c, Ui.track, 99) }
    override fun onDraw(cv: android.graphics.Canvas) { val h = height.toFloat(); p.color = Ui.fill1; cv.drawRoundRect(0f, 0f, maxOf(h, width * part.coerceIn(0f, 1f)), h, h / 2, h / 2, p) } }
