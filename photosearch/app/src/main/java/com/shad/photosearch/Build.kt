package com.shad.photosearch

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/** One page of a PDF that is being made: a picture, or a page of the PDF that was opened. */
class Leaf(val pic: File?, val index: Int, var turn: Int = 0)

/** Makes a PDF page after page: with the camera, from pictures, or from a PDF that is there already. Pages go up, down, round and out until it is saved. */
class BuildPage(private val a: Host, private val src: File? = null, private val pw: String? = null, private val r: PageRenderer? = null, count: Int = 0, /** what opens first: "camera" or "pictures" */ private var first: String = "") : Screen {
    override val title = if (src == null) "New PDF" else "Pages"; private val l = ArrayList((0 until count).map { Leaf(null, it) }); private val dir = File(a.filesDir, "pages/${System.nanoTime()}"); private var dirty = false; private var saving = false
    private val list = RecyclerView(a); private val none = vbox(a); private val line = Executors.newSingleThreadExecutor(); private val seen = android.util.LruCache<Int, Bitmap>(60); private val foot = LinearLayout(a)
    override val view: View = vbox(a).apply { addView(FrameLayout(a).apply { addView(none, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER)); addView(list, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(-1, 0, 1f)); addView(foot) }
    private class H(v: View, val pic: ImageView, val no: TextView, val up: View, val down: View, val more: View) : RecyclerView.ViewHolder(v) { var leaf: Leaf? = null }
    private fun small(icon: String, about: String, turn: Float = 0f) = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 48)); contentDescription = about; isFocusable = true; Ui.pressable(this); addView(IconView(a, icon, Ui.text, 19).apply { rotation = turn }, FrameLayout.LayoutParams(Ui.dp(a, 19), Ui.dp(a, 19), Gravity.CENTER)) }
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { val pic = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER }; val no = Ui.label(a, "", 16f, Ui.text, true); val up = small("chevron", "Move up", -90f); val down = small("chevron", "Move down", 90f); val more = small("dots", "More")
            val v = hbox(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 10) }; background = Ui.cardBg(a); val q = Ui.dp(a, 12); setPadding(q, q, Ui.dp(a, 6), q); addView(FrameLayout(a).apply { background = Ui.roundBg(a, Color.WHITE, 12, 0); rounded(this, 12); addView(pic, FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(Ui.dp(a, 92), Ui.dp(a, 116)).apply { marginEnd = Ui.dp(a, 16) }); addView(no, LinearLayout.LayoutParams(0, -2, 1f)); addView(up); addView(down); addView(more) }
            val h = H(v, pic, no, up, down, more); up.setOnClickListener { move(h.bindingAdapterPosition, -1) }; down.setOnClickListener { move(h.bindingAdapterPosition, 1) }; more.setOnClickListener { val x = h.leaf ?: return@setOnClickListener; Sheet(a, h.no.text.toString()).apply { row("rotate", "Turn") { x.turn = (x.turn + 90) % 360; changed() }; row("trash", "Take out", "", Ui.bad) { l.remove(x); changed() } }.show() }; return h }
        override fun onBindViewHolder(h: H, i: Int) { val x = l[i]; h.leaf = x; h.no.text = "Page ${i + 1}"; h.up.alpha = if (i == 0) 0.25f else 1f; h.down.alpha = if (i == l.size - 1) 0.25f else 1f; h.pic.rotation = x.turn.toFloat()
            if (x.pic != null) Glide.with(a).load(x.pic).diskCacheStrategy(DiskCacheStrategy.NONE).override(400).into(h.pic) else { Glide.with(a).clear(h.pic); val b = seen.get(x.index); h.pic.setImageBitmap(b); if (b == null && r != null) line.execute { if (h.leaf === x) { val y = try { r.render(x.index, 300) } catch (_: Throwable) { null }; ui { if (y != null) { seen.put(x.index, y); if (h.leaf === x) h.pic.setImageBitmap(y) } } } } } } }
    init { val m = Ui.dp(a, 16); list.layoutManager = LinearLayoutManager(a); list.adapter = ad; list.setPadding(m, 0, m, m); list.clipToPadding = false; list.overScrollMode = View.OVER_SCROLL_NEVER
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) { override fun onMove(v: RecyclerView, x: RecyclerView.ViewHolder, y: RecyclerView.ViewHolder): Boolean { val i = x.bindingAdapterPosition; val j = y.bindingAdapterPosition; if (i !in l.indices || j !in l.indices) return false; l.add(j, l.removeAt(i)); dirty = true; ad.notifyItemMoved(i, j); return true }; override fun onSwiped(v: RecyclerView.ViewHolder, d: Int) {}
            override fun onSelectedChanged(v: RecyclerView.ViewHolder?, s: Int) { super.onSelectedChanged(v, s); v?.itemView?.apply { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start() } }; override fun clearView(v: RecyclerView, x: RecyclerView.ViewHolder) { super.clearView(v, x); x.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120).start(); v.post { ad.notifyDataSetChanged() } } }).attachToRecyclerView(list)
        none.gravity = Gravity.CENTER_HORIZONTAL; none.addView(IconView(a, "doc", Ui.muted, 46), LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46))); none.addView(Ui.label(a, "No pages yet", 17f, Ui.text, true).apply { setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 6)) }); none.addView(Ui.label(a, "Add them with the camera or from your pictures.", 13.5f, Ui.muted))
        foot.setPadding(m, Ui.dp(a, 8), m, a.bottomInset + Ui.dp(a, 12)); foot.addView(tile(a, "camera", "Scan a page", true) { camera() }, LinearLayout.LayoutParams(0, -2, 1f)); foot.addView(tile(a, "image", "Add pictures", false) { pictures() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = Ui.dp(a, 10) })
        dir.parentFile?.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3 * 86_400_000L) it.deleteRecursively() } }
    private fun move(i: Int, d: Int) { val j = i + d; if (i !in l.indices || j !in l.indices) return; l.add(j, l.removeAt(i)); dirty = true; ad.notifyItemMoved(i, j); list.scrollToPosition(j); list.postDelayed({ ad.notifyDataSetChanged() }, 260) }
    private fun changed() { dirty = true; draw() }
    private fun draw() { ad.notifyDataSetChanged(); none.visibility = if (l.isEmpty()) View.VISIBLE else View.GONE; a.headline(title, if (l.isEmpty()) "" else n(l.size, "page")) }
    override fun start() { draw(); val f = first; first = ""; if (f == "camera") view.post { camera() } else if (f == "pictures") view.post { pictures() } }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "check", "Save", Ui.accent) { save() }) }
    override fun onBack(): Boolean { if (!dirty || saving) return false; Sheet(a, "Leave without saving?", "${n(l.size, "page")} will be lost.").apply { buttons("Leave", true, "Stay") { dirty = false; dir.deleteRecursively(); a.pop(); true } }.show(); return true }

    /** Google's paper scanner finds the edges, straightens and cleans each page; every "+" there is the next page. It is part of Google Play services and works on the phone. */
    private fun camera() { try { GmsDocumentScanning.getClient(GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(100).setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()).getStartScanIntent(a)
        .addOnSuccessListener { s -> a.askSender(s) { x -> val u = GmsDocumentScanningResult.fromActivityResultIntent(x.data)?.pages?.map { it.imageUri }.orEmpty(); if (u.isNotEmpty()) take(u, true) } }.addOnFailureListener { a.toast("The paper scanner is not ready yet. Try again in a minute, or add pictures.") } } catch (_: Throwable) { a.toast("The paper scanner cannot start on this phone. Add pictures instead.") } }
    private fun pictures() { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("inside", true)) { val p = PickActivity.many; PickActivity.many = null; if (!p.isNullOrEmpty()) take(p.map { it.uri }, false) } }
    /** the pages come into the app's own room, because the scanner throws its files away */
    private fun take(u: List<Uri>, asIs: Boolean) { val app = a.applicationContext; busy(a, "Adding ${n(u.size, "page")}", { say -> dir.mkdirs(); u.mapIndexed { i, x -> say("${i + 1} of ${u.size}"); val f = File(dir, "${System.nanoTime()}.jpg")
            if (asIs) app.contentResolver.openInputStream(x)!!.use { i2 -> FileOutputStream(f).use { i2.copyTo(it) } } else { val b = Tools.load(app, x, 2400); val flat = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(b, 0f, 0f, null) }; b.recycle(); FileOutputStream(f).use { flat.compress(Bitmap.CompressFormat.JPEG, 90, it) }; flat.recycle() }; Leaf(f, 0) } }) { x -> l += x; changed(); list.scrollToPosition(l.size - 1) } }

    private fun save() { if (l.isEmpty()) { a.toast("Add a page first"); return }; Act.ready(a) { Act.askName(a, if (src == null) "Save the PDF" else "Save as a new PDF", if (src == null) "Scan ${Docs.stamp()}" else src.nameWithoutExtension + " edited", "Name", "Save") { t -> val x = l.map { Leaf(it.pic, it.index, it.turn) }; val app = a.applicationContext; saving = true
        busy(a, "Saving", { _ -> Docs.make(app, t) { o -> bind(x, src, pw, o, File(app.cacheDir, "bind-${System.nanoTime()}")) } }) { dirty = false; dir.deleteRecursively(); a.toast(if (src == null) "The PDF is saved" else "Saved as a new PDF. The original is not changed."); FileActivity.open(a, it); if (a.page === this) a.pop() }; list.postDelayed({ saving = false }, 1500); null } } }
    companion object {
        /** [src] and the new pictures become one file, then every page goes to its place */
        fun bind(l: List<Leaf>, src: File?, pw: String?, out: File, tmp: File) { tmp.mkdirs(); try { val pics = l.mapNotNull { it.pic }; val had = if (src == null) 0 else Pdf.open(src, pw).use { d -> d.numberOfPages }
            if (src != null && pics.isEmpty()) { Pdf.organize(src, pw, l.map { PageOp(it.index, it.turn) }, out); return }
            val made = File(tmp, "pics.pdf"); Pdf.fromImages(pics, made, "A4", 90); val all = if (src == null) made else File(tmp, "all.pdf").also { Pdf.merge(listOf(src to pw, made to null), it) }
            var k = had; Pdf.organize(all, null, l.map { PageOp(if (it.pic != null) k++ else it.index, it.turn) }, out) } finally { tmp.deleteRecursively() } } }
}
