package com.shad.photosearch

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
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
fun scanPicture(a: Activity, m: Media) { val app = a.applicationContext; val s = Sheet(a, "In this picture"); val codes = vbox(a); val words = vbox(a); val say = Ui.label(a, "Reading…", 14f, Ui.muted).apply { setPadding(Ui.dp(a, 12), 0, 0, 0) }; val wait = hbox(a).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); addView(ProgressBar(a), LinearLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26))); addView(say) }
    s.box.addView(codes); s.box.addView(words); s.box.addView(wait); s.show(); var any = false
    fun end(t: String?) = ui { wait.removeAllViews(); if (t != null) wait.addView(Ui.label(a, t, 14f, Ui.muted)) }
    bg { val pic = try { Tools.load(app, m.uri, 3000) } catch (_: Throwable) { null }; if (pic == null) { end("This picture cannot be opened"); return@bg }
        val r = Reader(app)
        try { val found = try { val c = BarcodeScanning.getClient(); Tasks.await(c.process(InputImage.fromBitmap(pic, 0)), 20, TimeUnit.SECONDS).also { c.close() } } catch (_: Throwable) { emptyList() }
            for (b in found) { val v = b.rawValue ?: continue; any = true; val go = Scanner.openIntent(v); val pass = if (v.startsWith("WIFI:")) Scanner.field(v, "P") else ""; val t = if (v.startsWith("WIFI:")) "Network: ${Scanner.field(v, "S")}" + (if (pass.isEmpty()) "" else "\nPassword: $pass") else v
                ui { codes.addView(textCard(a, Scanner.kind(v, b.valueType), t, *listOfNotNull(if (go != null) (if (v.startsWith("tel:")) "Call" else "Open") to { try { a.startActivity(go) } catch (_: Exception) { android.widget.Toast.makeText(a, "No app can open it", android.widget.Toast.LENGTH_SHORT).show() }; Unit } else null, if (pass.isNotEmpty()) "Copy password" to { copyText(a, pass) } else null).toTypedArray())) } }
            val en = try { r.latin(pic.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }; val letters = en.count { it.isLetterOrDigit() }
            if (letters > 1) { any = true; ui { words.addView(textCard(a, "Text", en)); say.text = "Looking for Bengali…" } } else ui { say.text = "Looking for Bengali…" }
            val k = 2000f / maxOf(pic.width, pic.height); val bn = try { r.bengali(if (k < 1) Bitmap.createScaledBitmap(pic, maxOf(1, (pic.width * k).toInt()), maxOf(1, (pic.height * k).toInt()), true) else pic.copy(Bitmap.Config.ARGB_8888, false)).trim() } catch (_: Throwable) { "" }
            val b = bn.count { it in '\u0980'..'\u09FF' }; if (b >= 5 && b > bn.count { !it.isWhitespace() } * 0.55) { any = true; ui { words.addView(textCard(a, "Bengali text", bn), if (b > letters) 0 else words.childCount) } }
        } finally { r.close(); end(if (any) null else "No text and no code was found") } } }

/** the scan button of the first page */
fun scanSheet(a: MainActivity) = Sheet(a, "Scan").apply { row("image", "Scan a picture", "Text, QR and barcode") { Pick.one(a) { u -> a.startActivity(Intent(a, ViewerActivity::class.java).setData(u).putExtra("scan", true)) } }
    row("code", "Scan a code with the camera") { a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", Tools.SCAN).putExtra("camera", true)) }
    row("clock", "Scanned before") { a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", Tools.SCAN)) } }.show().let { }
