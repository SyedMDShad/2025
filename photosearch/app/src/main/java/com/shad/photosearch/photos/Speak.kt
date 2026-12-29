package com.shad.photosearch

import android.content.ComponentName
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** Speak instead of typing. It listens only while its sheet is open, with the recognizer that is on the phone. */
object Speak {
    private val WAYS = listOf("Bangla" to "bn-BD", "English" to "en-US")
    /** the one of Google knows Bangla best; without it the phone's own */
    private fun service(a: Host): ComponentName? = a.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }.let { l -> l.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" } ?: l.firstOrNull { it.packageName == "com.google.android.tts" } }
    fun listen(a: Host, then: (String) -> Unit) { if (!SpeechRecognizer.isRecognitionAvailable(a)) { a.toast("This phone has no speech recognition"); return }
        if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) { a.askPerms(android.Manifest.permission.RECORD_AUDIO) { if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) sheet(a, then) else a.toast("Without the microphone it cannot hear you") }; return }; sheet(a, then) }
    internal fun sheet(a: Host, then: (String) -> Unit): Sheet { var way = Api.sp.getInt("speak_way", 0).coerceIn(0, 1); val s = Sheet(a, ""); val ear = EarView(a); val say = Ui.label(a, "Listening", 19f, Ui.text, true).apply { typeface = Ui.head; gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 14), 0, 0) }; val sub = small(a, ""); val chips = LinearLayout(a).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 8)) }
        var r: SpeechRecognizer? = null; var over = false; var turn = 0
        fun stop() { r?.let { try { it.cancel(); it.destroy() } catch (_: Exception) { } }; r = null; ear.on = false }
        fun go() { stop(); val my = ++turn; say.text = "Listening"; sub.text = if (way == 0) "Say it in Bangla" else "Say it in English"; val x = try { service(a)?.let { SpeechRecognizer.createSpeechRecognizer(a, it) } ?: SpeechRecognizer.createSpeechRecognizer(a) } catch (_: Exception) { SpeechRecognizer.createSpeechRecognizer(a) }; r = x; ear.on = true
            fun fail(t: String) { if (my != turn || over) return; stop(); say.text = t; sub.text = "Touch the microphone to try again" }
            x.setRecognitionListener(object : RecognitionListener { override fun onReadyForSpeech(p: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(v: Float) { ear.loud = ((v + 2) / 12).coerceIn(0f, 1f) }; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() { ear.on = false }; override fun onEvent(t: Int, p: Bundle?) {}
                override fun onPartialResults(p: Bundle?) { p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { sub.text = it } }
                override fun onResults(p: Bundle?) { if (my != turn || over) return; val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.trimEnd('.', '।') ?: ""; if (t.isEmpty()) fail("Nothing was heard") else { over = true; s.close(); then(t) } }
                override fun onError(e: Int) = fail(when (e) { SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nothing was heard"; SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "It needs the internet now"; 12, 13 -> "${WAYS[way].first} is not on this phone"; else -> "It did not start" }) })
            x.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, WAYS[way].second).putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, WAYS[way].second).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)) }
        fun draw() { chips.removeAllViews(); WAYS.forEachIndexed { i, w -> chips.addView(Ui.chip(a, w.first, i == way) { way = i; Api.sp.edit().putInt("speak_way", i).apply(); draw(); go() }) } }
        ear.setOnClickListener { go() }; s.box.addView(ear, LinearLayout.LayoutParams(Ui.dp(a, 160), Ui.dp(a, 160)).apply { gravity = Gravity.CENTER_HORIZONTAL }); s.box.addView(say); s.box.addView(sub); s.box.addView(chips); draw(); s.d.setOnDismissListener { over = true; stop() }; s.show(); go(); return s }
}

/** the microphone in two rings that grow with the voice */
class EarView(c: android.content.Context) : View(c) { var on = false; set(v) { field = v; if (!v) loud = 0f; invalidate() }; var loud = 0f; set(v) { field = v; invalidate() }; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val icon = IconView(c, "mic", Ui.onFill, 44)
    init { contentDescription = "Listen again"; isFocusable = true }
    override fun onDraw(cv: Canvas) { val d = resources.displayMetrics.density; val x = width / 2f; val y = height / 2f; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Ui.accent; if (on) { cv.drawCircle(x, y, (59 + 5 * loud) * d, p); cv.drawCircle(x, y, (68 + 10 * loud) * d, p) }; p.style = Paint.Style.FILL; p.color = if (on) Ui.fill1 else Ui.muted; cv.drawCircle(x, y, 48 * d, p)
        val s = (44 * d).toInt(); icon.measure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY)); icon.layout(0, 0, s, s); cv.save(); cv.translate(x - s / 2f, y - s / 2f); icon.draw(cv); cv.restore() }
}
