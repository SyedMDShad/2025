package com.shad.photosearch

import android.net.Uri
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class PowerPage(private val a: MainActivity) : Screen {
    override val title = "Electricity"; override val tag = "power"; private val box = vbox(a); override val view: View = scroll(a, box); private var busy = false
    private fun clock(m: Int) = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60) }.time)
    override fun start() { box.removeAllViews(); val u = Api.sp.getString("pw_uri", null)?.let { Uri.parse(it) }
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "One picture a day")); addView(Ui.label(a, "What is left on the meters, what yesterday cost and what this month cost. Saved in the album Electricity, ready to send.", 13.5f, Ui.muted).apply { setLineSpacing(0f, 1.15f); setPadding(0, 0, 0, Ui.dp(a, 6)) })
            addView(optRow(a, "Every day by itself", if (Power.on) "At ${clock(Power.minute)}, once a day" else "Off", SwitchView(a, Power.on) { v -> Api.sp.edit().putBoolean("pw_on", v).apply(); Power.plan(a); start() }))
            addView(optRow(a, "Time", "NESCO counts at midnight, so any time after that is fine", Ui.chip(a, clock(Power.minute), false) { android.app.TimePickerDialog(a, { _, h, m -> Api.sp.edit().putInt("pw_min", h * 60 + m).apply(); Power.plan(a); start() }, Power.minute / 60, Power.minute % 60, false).show() }))
            addView(Ui.button(a, if (busy) "Reading the meters…" else "Make one now") { if (!busy) { busy = true; start(); Power.run(a, true) { x, why -> busy = false; if (!a.isDestroyed) { if (x == null) a.toast(why) else Lib.load(a.applicationContext, true); start() } } } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(a, 10) } }) })
        if (u != null) box.addView(Ui.card(a).apply { val p = Ui.dp(a, 10); setPadding(p, p, p, p); addView(ImageView(a).apply { adjustViewBounds = true; rounded(this, 18); com.bumptech.glide.Glide.with(a).load(u).into(this); setOnClickListener { a.startActivity(android.content.Intent(a, ViewerActivity::class.java).setData(u)) } }, LinearLayout.LayoutParams(-1, -2)); addView(Ui.button(a, "Send it") { try { a.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/jpeg").putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: Exception) { } }.apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = p } }) })
        box.addView(Ui.card(a).apply { addView(Ui.title(a, "Meters")); for (m in Power.meters) addView(linkRow(a, "bolt", m.name, m.no) { Sheet(a, m.name, m.no).apply { row("edit", "Change the name") { Act.askName(a, "Name of the meter", m.name, "Name", "Save") { t -> Power.meters = Power.meters.map { if (it.no == m.no) Power.Meter(t, m.no) else it }; start(); null } }; row("trash", "Take out", "", Ui.bad) { askDelete(a, "Take ${m.name} out?", "", "Take out") { Power.meters = Power.meters.filter { it.no != m.no }; Power.plan(a); start() } } }.show() })
            if (Power.meters.size < 2) addView(linkRow(a, "plus", "Add a meter", "NESCO prepaid, by its consumer number") { Act.askName(a, "Consumer number", "", "8 digits", "Next") { no -> if (no.length !in 6..12 || no.any { !it.isDigit() }) "Only the number, for example 8 digits" else if (Power.meters.any { it.no == no }) "It is already there" else { Act.askName(a, "Name of the meter", "", "Name", "Save") { t -> Power.meters = Power.meters + Power.Meter(t, no); Power.plan(a); start(); null }; null } } }) }) }
}
