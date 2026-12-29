package bd.shad.steps

import android.widget.LinearLayout
import bd.shad.map.BuildConfig
import bd.shad.map.Newer
import bd.shad.map.tools.MainBar
import com.shad.syed.core.*

/** First in the settings of Steps: a newer app, or the button that looks for one. The download itself runs in More (map/Updater.kt). */
fun updateCard(a: StepsActivity): LinearLayout = Ui.card(a).apply { fun fill(busy: Boolean, word: String) { removeAllViews(); val r = Newer.read(a)
        addView(hbox(a).apply { addView(grow(Ui.label(a, if (r != null) "Version ${r.name} is out" else "App update", 16f, Ui.text, true))); addView(Ui.label(a, if (r != null) "You have ${BuildConfig.VERSION_NAME}" else "Version ${BuildConfig.VERSION_NAME}", 13f, if (r != null) Ui.muted else Ui.accent, r == null)) })
        addView(Ui.label(a, if (word.isNotEmpty()) word else (r?.notes?.takeIf { it.isNotEmpty() }?.let { it + "\n" } ?: "") + "Your steps, map and saved places stay.", 13f, Ui.muted).apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 12)); setLineSpacing(0f, 1.12f) })
        addView(LinearLayout(a).apply { clipChildren = false; addView(Ui.button(a, if (r != null) "Update now, ${"%.0f".format(r.size / 1e6)} MB" else if (busy) "Checking" else "Check for update") {
            if (r != null) { a.startActivity(MainBar.open(a, MainBar.MORE).putExtra("update", true)); @Suppress("DEPRECATION") a.overridePendingTransition(0, 0) }
            else if (!busy) { fill(true, word); Newer.look(a, true) { ok -> a.signal(); fill(false, if (!ok) "Could not reach the server. Check the internet and try again." else if (Newer.read(a) == null) "You have the newest version." else "") } } }, LinearLayout.LayoutParams(-1, -2)) }) }
    fill(false, "") }
