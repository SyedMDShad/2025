package com.shad.syed.core

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

/** Quiet work once an hour: step counting stays on, weather alerts. Tools.kt says what runs. */
class TickJob : JobService() {
    companion object {
        var run: ((Context) -> Unit)? = null
        /** once an hour is enough: the counting runs by itself, this only starts it again if the phone stopped it */
        private const val HOUR = 60 * 60_000L
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java); if (js.getPendingJob(9200)?.intervalMillis == HOUR) return
            try { js.schedule(JobInfo.Builder(9200, ComponentName(ctx, TickJob::class.java)).setPeriodic(HOUR).setPersisted(true).build()) } catch (_: Exception) { }
        }
    }
    override fun onStartJob(p: JobParameters): Boolean { Api.init(this); Thread { try { run?.invoke(this) } catch (_: Throwable) { }; jobFinished(p, false) }.start(); return true }
    override fun onStopJob(p: JobParameters) = true
}

