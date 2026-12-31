package com.shad.photosearch

import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import com.shad.syed.core.*

/** Takes away once what a tool that is gone has left behind: its own list, settings, notice and planned work. Never a picture or a video. */
object Gone {
    fun tidy(c: Context) { val sp = Api.sp; if (sp.getInt("gone_v", 0) >= 1) return
        try { c.getSystemService(JobScheduler::class.java).cancel(2806); c.getSystemService(NotificationManager::class.java).let { it.cancel(62); it.deleteNotificationChannel("found") }; c.deleteDatabase("sensitive.db") } catch (e: Exception) { android.util.Log.w("Gallery", "tidy", e) }
        val e = sp.edit(); for (k in sp.all.keys) if (k.startsWith("sens_")) e.remove(k); e.putInt("gone_v", 1).apply() }
}
