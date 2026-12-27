package com.shad.photosearch

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** The phone in another hand: only the picked pictures, nothing to delete or share, and no way out without the PIN or the finger. */
object Guest {
    /** stays on when the app is closed and opened again */
    var on get() = Api.sp.getBoolean("guest_on", false); private set(v) { Api.sp.edit().putBoolean("guest_on", v).commit() }
    fun list(): List<Media> = (Api.sp.getString("guest_ids", "") ?: "").split(",").mapNotNull { it.toLongOrNull()?.let { i -> Lib.byId(i) } }
    fun choose(a: Host) = Pick.some(a, 0, "*/*") { ask(a, it) }
    fun ask(a: Host, l: List<Media>) = Sheet(a, "Guest mode", "Hand over the phone. Only ${if (l.size == 1) "this picture" else "these ${l.size} pictures"} can be seen, and no other app opens.").apply {
        box.addView(Ui.card(a).apply { val q = Ui.dp(a, 18); setPadding(q, Ui.dp(a, 4), q, Ui.dp(a, 4)); addView(hbox(a).apply { minimumHeight = Ui.dp(a, 52); addView(Ui.label(a, "Ends with your PIN" + if (Lock.finger && Lock.canFinger(a)) " or finger" else "", 15f, Ui.text), LinearLayout.LayoutParams(0, -2, 1f)); addView(IconView(a, "lock", Boxy.ink("lock"), 22)) }) })
        box.addView(small(a, "Android asks once if the app may be pinned. Say yes there."))
        box.addView(Ui.button(a, "Start") { close(); if (Lock.has) begin(a, l) else Lock.guard(a) { begin(a, l) } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, Ui.dp(a, 6), 0, Ui.dp(a, 6)) } }) }.show()
    private fun begin(a: Activity, l: List<Media>) { Api.sp.edit().putString("guest_ids", l.joinToString(",") { it.id.toString() }).commit(); Lock.shut(); on = true; show(a) }
    fun show(a: Activity) = a.startActivity(Intent(a, GuestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    fun end(a: Activity) { on = false; Api.sp.edit().remove("guest_ids").apply(); try { a.stopLockTask() } catch (_: Exception) { }; a.startActivity(Intent(a, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
}

class GuestActivity : Host() {
    private val guests by lazy { GuestPage(this) }
    override fun home(): Screen = guests
    override fun onCreate(b: Bundle?) { Api.init(this); restyle(this); super.onCreate(b); if (!Guest.on) { startActivity(Intent(this, HomeActivity::class.java)); finish(); return }; Lib.load(this) }
    override fun leave() {}
    private var tried = false
    override fun onResume() { super.onResume(); if (Guest.on && !tried) { tried = true; root.postDelayed({ pin() }, 400) } else guests.draw() }
    /** Android keeps this app in front; the owner says yes once in Android's own question */
    fun pin() { if (isFinishing || !Guest.on || pinned()) return; try { startLockTask() } catch (_: Exception) { }; root.postDelayed({ if (!isDestroyed) guests.draw() }, 1500) }
    fun pinned() = getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    fun end() = ask(Intent(this, LockActivity::class.java).putExtra("mode", "check")) { r -> if (r.resultCode == Activity.RESULT_OK) Guest.end(this) }
}
class GuestPage(private val a: GuestActivity) : Screen {
    override val title = "Photos"; private var l: List<Media> = emptyList(); private val list = LowList(a, Ui.dp(a, 20)); private val foot = vbox(a); private val ear: () -> Unit = { draw() }
    override val view: View = vbox(a).apply { val q = Ui.dp(a, 12); list.setPadding(q, 0, q, 0); list.clipToPadding = false; list.overScrollMode = View.OVER_SCROLL_NEVER; list.layoutManager = GridLayoutManager(a, 3); addView(list, LinearLayout.LayoutParams(-1, 0, 1f)); addView(foot) }
    private class H(val pic: ImageView, val play: View, v: View) : RecyclerView.ViewHolder(v)
    private val ad = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int): H { val pic = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }; rounded(pic, 20); val play = IconView(a, "play", Color.WHITE, 26); val g = Ui.dp(a, 4)
            val v = object : FrameLayout(a) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, w) }.apply { setPadding(g, g, g, g); addView(pic, FrameLayout.LayoutParams(-1, -1)); addView(play, FrameLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26), Gravity.CENTER)); layoutParams = RecyclerView.LayoutParams(-1, -2); isFocusable = true }
            return H(pic, play, v).also { h -> v.setOnClickListener { val i = h.bindingAdapterPosition; if (i >= 0) a.open("", GuestShow(a, l, i)) } } }
        override fun onBindViewHolder(h: H, i: Int) { h.pic.show(l[i], true); h.pic.contentDescription = "Picture ${i + 1}"; h.play.visibility = if (l[i].video) View.VISIBLE else View.GONE } }
    init { list.adapter = ad }
    fun draw() { val x = Guest.list(); if (x.map { it.id } != l.map { it.id }) { l = x; ad.notifyDataSetChanged() }; foot.removeAllViews(); foot.addView(small(a, "Nothing here can be deleted or shared")); if (!a.pinned()) foot.addView(LinearLayout(a).apply { gravity = Gravity.CENTER; addView(Ui.chip(a, "Keep other apps shut", false) { a.pin() }) }); foot.setPadding(0, 0, 0, a.bottomInset + Ui.dp(a, 8)) }
    override fun head(box: LinearLayout) { box.addView(IconBtn(a, "lock", "End guest mode, for the owner", Ui.muted) { a.end() }) }
    override fun start() { Lib.listen(ear); draw() }
    override fun stop() = Lib.unlisten(ear)
}
/** one picture after the other; a video plays right here, without the player's other buttons */
@OptIn(UnstableApi::class)
private class GuestShow(private val a: GuestActivity, private val l: List<Media>, at: Int) : Screen {
    private val pager = ViewPager2(a); override val view: View = FrameLayout(a).apply { setBackgroundColor(Color.BLACK); addView(pager, FrameLayout.LayoutParams(-1, -1)) }; private var player: ExoPlayer? = null; private var film: PlayerView? = null
    private inner class H(val box: FrameLayout) : RecyclerView.ViewHolder(box) { val pic = ZoomView(a); val play = IconView(a, "play", Color.WHITE, 60).apply { contentDescription = "Play"; setOnClickListener { val i = bindingAdapterPosition; if (i >= 0) film(box, l[i]) } }; init { box.addView(pic, FrameLayout.LayoutParams(-1, -1)); box.addView(play, FrameLayout.LayoutParams(Ui.dp(a, 60), Ui.dp(a, 60), Gravity.CENTER)); pic.setActions({}, { a.pop() }) } }
    init { pager.adapter = object : RecyclerView.Adapter<H>() { override fun getItemCount() = l.size; override fun onCreateViewHolder(p: ViewGroup, t: Int) = H(FrameLayout(a).apply { layoutParams = RecyclerView.LayoutParams(-1, -1) })
            override fun onBindViewHolder(h: H, i: Int) { val m = l[i]; h.play.visibility = if (m.video) View.VISIBLE else View.GONE; Glide.with(h.pic).load(m.full()).override(3000, 3000).fitCenter().into(h.pic) } }; pager.setCurrentItem(at, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() { override fun onPageSelected(i: Int) { end(); a.headline(null, "") } }) }
    private fun film(box: FrameLayout, m: Media) { end(); val p = ExoPlayer.Builder(a).setHandleAudioBecomingNoisy(true).build(); player = p; film = PlayerView(a).apply { this.player = p; setShowNextButton(false); setShowPreviousButton(false); setBackgroundColor(Color.BLACK); box.addView(this, FrameLayout.LayoutParams(-1, -1)) }; p.setMediaItem(MediaItem.fromUri(m.uri)); p.prepare(); p.play(); a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    private fun end() { film?.let { it.player = null; (it.parent as? ViewGroup)?.removeView(it) }; film = null; player?.release(); player = null; a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    override fun stop() = end()
}

// ───────────── the lock of one album ─────────────

object AlbumLock {
    /** the PIN is typed right in the sheet; who has none makes one first */
    fun ask(a: Host, x: Album): Sheet? { if (!Lock.has) { Lock.guard(a) { set(a, x, true) }; return null }
        val s = Sheet(a, "Lock this album", "The pictures stay in their folder. Other gallery apps still see them there."); var finger = true; var busy = false; val cells = hbox(a).apply { gravity = Gravity.CENTER; setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 10)) }; val err = Ui.label(a, "Type your PIN", 13f, Ui.muted).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(a, 12)) }
        val e = object : android.widget.EditText(a) { override fun onCheckIsTextEditor() = true }.apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD; filters = arrayOf(android.text.InputFilter.LengthFilter(8)); alpha = 0f; background = null; contentDescription = "Your PIN" }
        fun draw() { cells.removeAllViews(); val k = e.text.length; for (i in 0 until Lock.length) cells.addView(FrameLayout(a).apply { background = Ui.roundBg(a, Ui.track, 14); if (i < k) addView(View(a).apply { background = Ui.roundBg(a, Ui.text, 99, 0) }, FrameLayout.LayoutParams(Ui.dp(a, 11), Ui.dp(a, 11), Gravity.CENTER)) }, LinearLayout.LayoutParams(Ui.dp(a, if (Lock.length > 5) 36 else 44), Ui.dp(a, 52)).apply { val m = Ui.dp(a, 6); setMargins(m, 0, m, 0) }) }
        e.addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(t: CharSequence?, x1: Int, x2: Int, x3: Int) {}; override fun onTextChanged(t: CharSequence?, x1: Int, x2: Int, x3: Int) {}
            override fun afterTextChanged(t: android.text.Editable) { draw(); if (busy || t.length < Lock.length) return; val w = Lock.wait(); if (w > 0) { err.setTextColor(Ui.bad); err.text = "Too many wrong tries. Try again in $w seconds."; t.clear(); return }; busy = true; val p = t.toString()
                bg { val ok = Lock.check(p); ui { busy = false; if (ok) { s.close(); set(a, x, finger) } else { err.setTextColor(Ui.bad); err.text = "That is not the PIN"; t.clear() } } } } })
        val hold = FrameLayout(a).apply { addView(cells, FrameLayout.LayoutParams(-1, -2)); addView(e, FrameLayout.LayoutParams(-1, Ui.dp(a, 60))) }
        s.box.addView(hold); s.box.addView(err); if (Lock.canFinger(a)) s.box.addView(switchCard(a, "Open with my finger", true) { finger = it }); draw(); s.show(); e.requestFocus(); e.postDelayed({ a.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(e, 0) }, 250); return s }
    private fun set(a: Host, x: Album, finger: Boolean) { Opt.byFinger(x.key, finger); if (!Opt.locked(x.key)) Opt.lockFlip(x.key); People.show(a.applicationContext); a.toast("${x.name} is locked") }
}
