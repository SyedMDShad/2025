package bd.shad.store

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The way out when the normal screen keeps closing: a page of plain Android views that finds and installs the newest Store.
 * It uses nothing of the normal screen, so a fault there can not reach it.
 */
object Safe {
    var on = false; private set
    fun needed() = Prefs.starts >= 2
    fun starting() { Prefs.starts = Prefs.starts + 1 }
    fun fine() { if (Prefs.starts != 0) Prefs.starts = 0 }

    fun show(a: Activity) {
        on = true
        val d = a.resources.displayMetrics.density
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val text = TextView(a).apply { textSize = 16f; setTextColor(Color.BLACK); setPadding(0, (16 * d).toInt(), 0, (20 * d).toInt()) }
        val get = Button(a).apply { this.text = "Get the newest Store"; isAllCaps = false }
        val again = Button(a).apply { this.text = "Open the Store again"; isAllCaps = false }
        a.setContentView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.WHITE); val p = (28 * d).toInt(); setPadding(p, p, p, p)
            addView(TextView(a).apply { this.text = "SYED Store"; textSize = 24f; setTextColor(Color.BLACK) }); addView(text)
            addView(get, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); addView(again, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        text.text = "The Store closed by itself twice. Get the newest version here. Your apps and settings stay."
        again.setOnClickListener { fine(); on = false; a.recreate() }
        var running = false
        get.setOnClickListener {
            if (running) return@setOnClickListener
            running = true
            scope.launch {
                runCatching {
                    text.text = "Looking for a newer version…"
                    Repo.init(a); Installer.init(a); Repo.refresh()
                    val self = Repo.apps.firstOrNull { it.app.id == SELF_ID }
                    if (self == null || Repo.action(self) != Action.UPDATE) text.text = Repo.error.ifBlank { "This is the newest version (${BuildConfig.VERSION_NAME}). A repaired one will show here as soon as it is out." }
                    else {
                        Installer.enqueue(a, listOf(self))
                        text.text = Installer.message.ifBlank { "Starting" }
                        while (Installer.jobs[SELF_ID] != null) { text.text = jobText(Installer.jobs[SELF_ID]); if (Installer.jobs[SELF_ID] is JobState.Failed) break; delay(400) }
                    }
                }.onFailure { text.text = "That did not work: ${it.message}. Check the internet and try again." }
                running = false
            }
        }
    }

    private fun jobText(j: JobState?) = when (j) {
        is JobState.Downloading -> "Downloading, ${(j.part * 100).toInt()}%"
        is JobState.Failed -> j.msg
        JobState.WaitingYou -> "Confirm the update in the phone's own box."
        else -> "Installing"
    }
}
