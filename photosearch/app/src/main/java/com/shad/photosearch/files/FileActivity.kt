package com.shad.photosearch

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.shad.syed.core.*
import java.io.File

/** Shows a PDF or a text, from this app or from any other. */
class FileActivity : Host() {
    companion object { fun open(a: Activity, f: File) { if (Docs.kind(f) == 0) { try { a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Docs.uri(a, f), Docs.mime(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can open it", android.widget.Toast.LENGTH_SHORT).show() } } else a.startActivity(Intent(a, FileActivity::class.java).putExtra("path", f.path)) } }
    lateinit var file: File; private var secret = false; private var name = ""; private val door = object : Screen { /* made only when it is asked for: a view cannot be made before Android has given the activity its context */ val box by lazy { FrameLayout(this@FileActivity).apply { addView(android.widget.ProgressBar(context), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) } }; override val view: View get() = box; var inner: Screen? = null; override val title get() = name
        override fun start() { inner?.start() }; override fun stop() { inner?.stop() }; override fun onBack() = inner?.onBack() ?: false; override fun head(b: LinearLayout) { inner?.head(b) } }
    val private get() = secret
    override fun home(): Screen = door
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); val p = intent.getStringExtra("path"); val u = intent.data
        secret = p != null && p.startsWith(Safe.privateDir.path + "/"); if (secret) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        bg { val app = applicationContext; var kind = 0; val f = try { if (p != null) File(p).also { kind = Docs.kind(it) } else if (u != null) { var n = "Document"; var path: String? = if (u.scheme == "file") u.path else null; if (u.scheme == "content") try { contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) { c.getColumnIndex("_display_name").let { if (it >= 0) n = c.getString(it) ?: n }; if (u.authority == "media") c.getColumnIndex("_data").let { if (it >= 0) path = c.getString(it) } } } } catch (_: Exception) { }
                    kind = Docs.kindOf(intent.type ?: contentResolver.getType(u)).takeIf { it > 0 } ?: Docs.kind(File(n)); val x = path?.let { File(it) }; if (x != null && x.isFile && x.canRead()) x else { val d = File(cacheDir, "opened").apply { mkdirs(); listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000) it.delete() } }; File(d, Safe.cleanName(n).ifEmpty { "Document" }).also { o -> contentResolver.openInputStream(u)!!.use { i -> o.outputStream().use { i.copyTo(it) } } } } } else null } catch (_: Exception) { null }
            ui { if (isDestroyed) return@ui; if (f == null || !f.isFile) { toast("This file cannot be opened"); finish(); return@ui }; file = f; name = f.nameWithoutExtension; if (kind == 0) kind = Docs.TEXT; if (kind == Docs.PDF) pdf(null) else door(TextPage(this) { say -> if (kind == Docs.WORD) Reader(app).use { it.latin(Uri.fromFile(f), "application/vnd.openxmlformats-officedocument.wordprocessingml.document") } else { val b = f.inputStream().use { i -> val o = java.io.ByteArrayOutputStream(); val k = ByteArray(65536); while (o.size() < 6_000_000) { val n = i.read(k); if (n < 0) break; o.write(k, 0, n) }; o.toByteArray() }; Docs.words(b) } }) } } }
    private fun door(s: Screen) { door.box.removeAllViews(); door.inner = s; door.box.addView(s.view, FrameLayout.LayoutParams(-1, -1)); headline(); s.start() }
    /** [pw] opens a locked PDF; what is shown then is a copy without it in the app's own cache, gone when the page closes */
    fun pdf(pw: String?) { val f = file; bg { var show = f; var r: PageRenderer? = null; var locked = false
        // Android's own reader opens the file; only a locked one is taken into memory, to open it with its password
        try { r = PageRenderer(f) } catch (_: SecurityException) { locked = true } catch (_: Throwable) { }
        if (locked && pw != null) try { Pdf.init(this); if (Pdf.checkPassword(f, pw)) { show = File(cacheDir, "open-${System.nanoTime()}.pdf"); Pdf.unlock(f, pw, show); r = PageRenderer(show); locked = false } } catch (_: Throwable) { locked = false }
        try { r?.sizes } catch (_: Throwable) { r?.close(); r = null }; val x = r
        ui { if (isDestroyed) { x?.close(); if (show != f) show.delete() } else if (locked) ask(pw != null) else if (x == null || x.sizes.isEmpty()) { toast("This PDF is damaged and cannot be opened"); finish() } else door(PdfPage(this, f, pw, x, if (show == f) null else show)) } } }
    private fun ask(again: Boolean) { val s = Sheet(this, "This PDF has a password", if (again) "That was not the password." else ""); val e = edit(this, "Password").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }; s.box.addView(e); s.buttons("Open") { pdf(e.text.toString()); true }; s.d.setOnCancelListener { finish() }; s.show(); e.requestFocus() }
    override fun onResume() { super.onResume(); if (secret && !Lock.openPrivate) finish() }
    override fun onDestroy() { super.onDestroy(); (door.inner as? PdfPage)?.close() }
}

/** a list that can be pulled bigger with two fingers */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class ZoomList(c: Context) : RecyclerView(c) { private var z = 1f; private var tx = 0f; private var lx = 0f; private var ly = 0f; private var two = false
    private val pinch = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() { override fun onScale(g: ScaleGestureDetector): Boolean { val n = (z * g.scaleFactor).coerceIn(1f, 5f); val k = n / z; tx = g.focusX - (g.focusX - tx) * k; val y = g.focusY / z; z = n; scrollBy(0, (y - g.focusY / z).toInt()); keep(); return true } }).apply { isQuickScaleEnabled = false }
    private fun keep() { tx = tx.coerceIn(width - width * z, 0f); invalidate() }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { pinch.onTouchEvent(e); if (e.actionMasked == MotionEvent.ACTION_DOWN) { two = false; lx = e.x }; if (e.pointerCount > 1) { if (!two) { two = true; val x = MotionEvent.obtain(e); x.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(x); x.recycle() }; return true }; if (two) return true
        if (z > 1.01f) { if (e.actionMasked == MotionEvent.ACTION_MOVE) { tx += e.x - lx; keep() }; lx = e.x }
        val x = MotionEvent.obtain(e); x.setLocation((e.x - tx) / z, e.y / z); val r = super.dispatchTouchEvent(x); x.recycle(); return r }
    override fun dispatchDraw(cv: Canvas) { cv.save(); cv.translate(tx, 0f); cv.scale(z, z); super.dispatchDraw(cv); cv.restore() }
}
