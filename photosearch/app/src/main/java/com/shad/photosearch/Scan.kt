package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.util.concurrent.TimeUnit

fun copyText(a: Activity, s: String) { a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", s)); android.widget.Toast.makeText(a, "Copied", android.widget.Toast.LENGTH_SHORT).show() }
fun shareText(a: Activity, s: String) = a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), null))

/** a piece of text with what can be done with it */
fun textCard(a: Activity, name: String, s: String, vararg more: Pair<String, () -> Unit>): View = vbox(a).apply { background = Ui.roundBg(a, Ui.track, 18, 0); val p = Ui.dp(a, 14); setPadding(p, p, p, Ui.dp(a, 8)); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(a, 10) }
    addView(Ui.label(a, name, 12.5f, Ui.accent, true)); addView(Ui.label(a, s, 15f, Ui.text).apply { setTextIsSelectable(true); setLineSpacing(0f, 1.2f); setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8)) })
    addView(flow(a).apply { for ((n, f) in more) addView(Ui.chip(a, n, true) { f() }); addView(Ui.chip(a, "Copy", more.isEmpty()) { copyText(a, s) }); addView(Ui.chip(a, "Share", false) { shareText(a, s) }) }) }

/** Everything that can be read in one picture: codes first, then the words. All of it on the phone. */
fun scanPicture(a: Activity, m: Uri) { val app = a.applicationContext; val s = Sheet(a, "In this picture"); val codes = vbox(a); val words = vbox(a); val say = Ui.label(a, "Reading…", 14f, Ui.muted).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) }; val wait = hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); addView(ProgressBar(a), LinearLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26))); addView(say) }
    s.box.addView(codes); s.box.addView(words); s.box.addView(wait); s.show(); var any = false
    fun end(t: String?) = ui { wait.removeAllViews(); if (t != null) wait.addView(Ui.label(a, t, 14f, Ui.muted)) }
    bg { val pic = try { Tools.load(app, m, 3000) } catch (_: Throwable) { null }; if (pic == null) { end("This picture cannot be opened"); return@bg }
        val r = Reader(app)
        try { val found = try { val c = BarcodeScanning.getClient(); Tasks.await(c.process(InputImage.fromBitmap(pic, 0)), 20, TimeUnit.SECONDS).also { c.close() } } catch (_: Throwable) { emptyList() }
            for (b in found) { val v = b.rawValue ?: continue; any = true; Scans.add(app, v, b.valueType); ui { codes.addView(codeCard(a, v, b.valueType)) } }
            val en = try { r.latin(pic.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }; val letters = en.count { it.isLetterOrDigit() }
            if (letters > 1) { any = true; ui { words.addView(textCard(a, "Text", en)); say.text = "Looking for Bengali…" } } else ui { say.text = "Looking for Bengali…" }
            val k = 2000f / maxOf(pic.width, pic.height); val bn = try { r.bengali(if (k < 1) Bitmap.createScaledBitmap(pic, maxOf(1, (pic.width * k).toInt()), maxOf(1, (pic.height * k).toInt()), true) else pic.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }
            val b = bn.count { it in '\u0980'..'\u09FF' }; if (b >= 5 && b > bn.count { !it.isWhitespace() } * 0.55) { any = true; ui { words.addView(textCard(a, "Bengali text", bn), if (b > letters) 0 else words.childCount) } }
        } finally { r.close(); end(if (any) null else "No text and no code was found") } } }

/** What was read from codes, newest first. */
object Scans { class One(val value: String, val type: Int, val at: Long)
    private fun sp(c: android.content.Context) = c.getSharedPreferences("scans", 0)
    fun all(c: android.content.Context): List<One> = try { val a = org.json.JSONArray(sp(c).getString("list", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.map { One(it.optString("v"), it.optInt("t"), it.optLong("at")) } } catch (_: Exception) { emptyList() }
    private fun put(c: android.content.Context, l: List<One>) = sp(c).edit().putString("list", org.json.JSONArray().apply { for (x in l) put(org.json.JSONObject().put("v", x.value).put("t", x.type).put("at", x.at)) }.toString()).apply()
    @Synchronized fun add(c: android.content.Context, v: String, t: Int) = put(c, (listOf(One(v, t, System.currentTimeMillis())) + all(c).filter { it.value != v }).take(200))
    @Synchronized fun remove(c: android.content.Context, x: One?) = put(c, if (x == null) emptyList() else all(c).filter { it.value != x.value }) }

/** a code with the buttons that fit to it */
fun codeCard(a: Activity, v: String, type: Int, end: String = "", vararg more: Pair<String, () -> Unit>): View { val go = Scanner.openIntent(v); val wifi = v.startsWith("WIFI:"); val pass = if (wifi) Scanner.field(v, "P") else ""; val t = if (wifi) "Network: ${Scanner.field(v, "S")}" + (if (pass.isEmpty()) "" else "\nPassword: $pass") else v
    return textCard(a, Scanner.kind(v, type) + end, t, *(listOfNotNull(if (go != null) (if (v.startsWith("tel:")) "Call" else "Open") to { try { a.startActivity(go) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can open it", android.widget.Toast.LENGTH_SHORT).show() }; Unit } else null, if (pass.isNotEmpty()) "Copy password" to { copyText(a, pass) } else null) + more).toTypedArray()) }

/** The scanner: the camera is on at once. A code shows by itself, the round button reads the words, and a picture of the gallery can be read too. */
class ScanPage(private val a: MainActivity) : Screen {
    override val title = "Scan"; private val cam = Cam(a); private val box = vbox(a); override val view: View = box; private val stage = FrameLayout(a); private val found = vbox(a); private val say = Ui.label(a, "Point at a code, or touch the button to read a text", 13.5f, android.graphics.Color.WHITE, true); private var on = false; private var last = ""; private var busy = false; private var light = false
    private val reader by lazy { BarcodeScanning.getClient() }; private val lamp = side("bolt", "Light") { val c = cam.camera; if (c?.cameraInfo?.hasFlashUnit() == true) { light = !light; c.cameraControl.enableTorch(light); lampLook() } else a.toast("This camera has no light") }
    private fun side(icon: String, name: String, f: () -> Unit) = vbox(a).apply { gravity = Gravity.CENTER; addView(FrameLayout(a).apply { background = Ui.roundBg(a, Ui.track, 99, 0); addView(IconView(a, icon, Ui.text, 23), FrameLayout.LayoutParams(Ui.dp(a, 23), Ui.dp(a, 23), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, 54), Ui.dp(a, 54))); addView(Ui.label(a, name, 12f, Ui.muted, true).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 7), 0, 0) }); isFocusable = true; Ui.pressable(this); setOnClickListener { f() } }
    private fun lampLook() { ((lamp as LinearLayout).getChildAt(0) as FrameLayout).apply { background = if (light) Ui.fillBg(a, 99) else Ui.roundBg(a, Ui.track, 99, 0); removeAllViews(); addView(IconView(a, "bolt", if (light) Ui.onFill else Ui.text, 23), FrameLayout.LayoutParams(Ui.dp(a, 23), Ui.dp(a, 23), Gravity.CENTER)) } }
    init { val m = Ui.dp(a, 14); stage.background = Ui.roundBg(a, 0xFF101216.toInt(), 30, 0); rounded(stage, 30); stage.addView(cam.view, FrameLayout.LayoutParams(-1, -1)); stage.addView(Corners(a), FrameLayout.LayoutParams(-1, -1))
        stage.addView(say.apply { background = Ui.roundBg(a, 0x99000000.toInt(), 99, 0); gravity = Gravity.CENTER; val q = Ui.dp(a, 16); setPadding(q, Ui.dp(a, 10), q, Ui.dp(a, 10)) }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = Ui.dp(a, 16); marginStart = m; marginEnd = m }); stage.addView(found, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(m, 0, m, Ui.dp(a, 6)) })
        box.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(m, 0, m, 0) })
        val shot = FrameLayout(a).apply { contentDescription = "Read the text"; background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(Ui.dp(a, 4), Ui.accent) }; addView(View(a).apply { background = Ui.fillBg(a, 99) }, FrameLayout.LayoutParams(Ui.dp(a, 62), Ui.dp(a, 62), Gravity.CENTER)); isFocusable = true; Ui.pressable(this); setOnClickListener { shoot() } }
        box.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(m, Ui.dp(a, 16), m, a.bottomInset + Ui.dp(a, 16)); addView(side("image", "From gallery") { Pick.one(a) { u -> scanPicture(a, u) } }, LinearLayout.LayoutParams(0, -2, 1f)); addView(shot, LinearLayout.LayoutParams(Ui.dp(a, 80), Ui.dp(a, 80))); addView(lamp, LinearLayout.LayoutParams(0, -2, 1f)) }) }
    override fun head(box: LinearLayout) { box.addView(NamedBtn(a, "print", "To PDF") { a.open("New PDF", BuildPage(a, first = "camera")) }); box.addView(NamedBtn(a, "clock", "Before", about = "Scanned before") { a.open("Scanned before", ScansPage(a)) }) }
    override fun start() { on = true; last = ""; found.removeAllViews(); if (cam.allowed()) go() else if (!asked) { asked = true; cam.ask { if (on) go() } } else say.text = "The camera is not allowed. From gallery works without it." }
    private var asked = false
    private fun go() = cam.open(false) { if (on) cam.bind(false, 0, false, false, fine = true, look = ::watch) }
    override fun stop() { on = false; light = false; lampLook(); cam.close() }
    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun watch(p: androidx.camera.core.ImageProxy) { val i = p.image; if (i == null || busy) { p.close(); return }; try { reader.process(InputImage.fromMediaImage(i, p.imageInfo.rotationDegrees)).addOnSuccessListener { l -> l.firstOrNull { !it.rawValue.isNullOrEmpty() }?.let { show(it.rawValue!!, it.valueType) } }.addOnCompleteListener { p.close() } } catch (_: Throwable) { p.close() } }
    private fun show(v: String, t: Int) { if (!on || v == last) return; last = v; view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM); Scans.add(a, v, t); found.removeAllViews(); found.addView(codeCard(a, v, t).apply { background = Ui.roundBg(a, AppTheme.look?.let { Look.over(it.card1, it.bg1) } ?: Ui.bg1, 22, 0); alpha = 0f; translationY = Ui.dp(a, 30).toFloat(); animate().alpha(1f).translationY(0f).setDuration(220).start() }) }
    private fun shoot() { if (busy) return; if (cam.camera == null) { cam.ask { if (on) go() }; return }; busy = true; say.text = "Hold still…"; val f = java.io.File(a.cacheDir, "scan.jpg"); cam.shoot(f, false, { stage.animate().alpha(0.4f).setDuration(60).withEndAction { stage.animate().alpha(1f).setDuration(160).start() }.start() }) { ok -> busy = false; say.text = "Point at a code, or touch the button to read a text"; if (ok) scanPicture(a, android.net.Uri.fromFile(f)) else a.toast("The picture could not be taken") } }
}
/** the four corners over the camera */
private class Corners(c: android.content.Context) : View(c) { private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND; strokeWidth = 4 * resources.displayMetrics.density; color = android.graphics.Color.WHITE }
    override fun onDraw(cv: android.graphics.Canvas) { val d = resources.displayMetrics.density; val m = 34 * d; val g = 34 * d; val r = 14 * d; val t = 78 * d; val b = height - 60 * d; val l = m; val e = width - m; val q = android.graphics.Path(); fun c(x: Float, y: Float, sx: Int, sy: Int) { q.moveTo(x, y + g * sy); q.lineTo(x, y + r * sy); q.quadTo(x, y, x + r * sx, y); q.lineTo(x + g * sx, y) }
        c(l, t, 1, 1); c(e, t, -1, 1); c(l, b, 1, -1); c(e, b, -1, -1); cv.drawPath(q, p) } }

class ScansPage(private val a: MainActivity) : Screen { private val box = vbox(a); override val view: View = scroll(a, box); override val title = "Scanned before"
    override fun head(box: LinearLayout) { if (Scans.all(a).isNotEmpty()) box.addView(NamedBtn(a, "trash", "Clear") { Sheet(a, "Clear the whole list?").apply { buttons("Clear", true) { Scans.remove(a, null); start(); true } }.show() }) }
    override fun start() { box.removeAllViews(); val l = Scans.all(a); if (l.isEmpty()) box.addView(Ui.label(a, "Nothing scanned yet", 14.5f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 60), 0, 0) }, LinearLayout.LayoutParams(-1, -2)); val d = java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.ENGLISH); for (x in l) box.addView(codeCard(a, x.value, x.type, "  ·  " + d.format(java.util.Date(x.at)), "Remove" to { askDelete(a, "Remove this from the list?", x.value.take(120), "Remove") { Scans.remove(a, x); start() }; Unit }).apply { background = Ui.cardBg(a) }) } }
