package com.shad.photosearch

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.Settings
import com.shad.syed.core.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Receiving on this phone. It is on only while the owner wants it, and closes by itself after 15 quiet minutes. */
object Take {
    class Question(val from: String, val n: Int, val total: Long) { internal val latch = CountDownLatch(1); @Volatile var yes = false; fun answer(y: Boolean) { yes = y; latch.countDown() } }
    @Volatile var box: Inbox? = null; @Volatile var question: Question? = null; @Volatile var speed = 0L; @Volatile var trouble = ""; @Volatile var other = false
    @Volatile var gates: List<Lan.Gate> = emptyList(); private var drops: List<Lan.Gate> = emptyList()
    val on get() = box?.over == false
    val media get() = File(Safe.storage, "Pictures/Received"); val files get() = File(Safe.storage, "Download/Received")
    fun name(c: Context): String = (try { Settings.Global.getString(c.contentResolver, "device_name") } catch (_: Exception) { null })?.trim()?.take(40)?.ifEmpty { null } ?: Build.MODEL

    fun begin(c: Context) { if (on) return; val app = c.applicationContext; val part = File(files, ".part").apply { mkdirs(); try { File(this, ".nomedia").createNewFile() } catch (_: Exception) { }; listFiles()?.forEach { if (it.name.startsWith("in-") || it.name.startsWith("up-")) it.delete() } }
        speed = 0; trouble = "Opening the way…"; other = false; question = null
        box = Inbox(part, name(app), Near.me(app), { app.assets.open("take.html").use { it.readBytes() } }, { f, n, t -> ask(app, f, n, t) }, { f, n, t -> save(app, f, n, t) }); app.startForegroundService(Intent(app, TakeService::class.java)) }
    fun end(why: String = "Turned off") { question?.answer(false); box?.close(why); gates.forEach { it.close() }; drops.forEach { it.close() }; gates = emptyList(); drops = emptyList() }
    @Synchronized fun open(b: Inbox) { if (b !== box || b.over) return; val nets = Lan.nets(); fun List<Lan.Gate>.kept() = filter { g -> (g.alive && nets.any { it.ip == g.net.ip }).also { if (!it) g.close() } }
        val g = gates.kept(); val d = drops.kept(); if (nets.isEmpty()) trouble = ""
        gates = g + nets.filter { x -> g.none { it.net.ip == x.ip } }.mapNotNull { try { Lan.Gate(it, b, 8776..8786).also { trouble = "" } } catch (e: Exception) { trouble = "The phone did not let Gallery open the way (${e.message ?: e.javaClass.simpleName})"; null } }
        var taken = false; drops = d + nets.filter { x -> d.none { it.net.ip == x.ip } }.mapNotNull { try { Lan.Gate(it, b, Lan.DROP..Lan.DROP, true) } catch (_: Exception) { taken = true; null } }; other = taken }

    private fun ask(c: Context, from: String, n: Int, total: Long): Boolean { val q = Question(from, n, total); question = q; val nm = c.getSystemService(NotificationManager::class.java)
        fun act(k: Int, a: String) = Notification.Action.Builder(null, if (a == "yes") "Accept" else "Decline", PendingIntent.getService(c, k, Intent(c, TakeService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
        try { nm.notify(ASK, Notification.Builder(c, "takeask").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("$from wants to send you ${n(n, "file")}").setContentText(fmtBytes(total.toDouble())).setContentIntent(page(c)).setAutoCancel(false).setTimeoutAfter(75_000).addAction(act(11, "no")).addAction(act(12, "yes")).build()) } catch (_: Exception) { }
        try { q.latch.await(75, TimeUnit.SECONDS) } catch (_: InterruptedException) { }; if (question === q) question = null; nm.cancel(ASK); return q.yes }
    fun page(c: Context): PendingIntent = PendingIntent.getActivity(c, 14, launchIntent(c).putExtra("near", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    @Synchronized fun save(c: Context, f: File, whole: String, time: Long): File { val name = whole.substringAfterLast('/'); val t = Round.type(name); val dir = (if ('/' in whole) File(files, whole.substringBeforeLast('/')) /* a folder stays together */ else if (t.startsWith("image/") || t.startsWith("video/")) media else files).apply { mkdirs() }; var to = File(dir, name); var k = 1
        while (to.exists()) to = File(dir, name.substringBeforeLast('.') + " (${k++})" + (if ('.' in name) "." + name.substringAfterLast('.') else ""))
        if (!f.renameTo(to)) { f.copyTo(to); if (to.length() != f.length()) { to.delete(); throw java.io.IOException("not saved") }; f.delete() }; if (time > 0) to.setLastModified(time); Past.came(c, to); MediaScannerConnection.scanFile(c, arrayOf(to.path), null, null); return to }
    /** the newest of what came in, also from days ago */
    fun all(): List<File> = listOf(media, files).flatMap { it.walkTopDown().onEnter { d -> !d.name.startsWith(".") }.toList() }.filter { it.isFile && !it.name.startsWith(".") }
    fun last(c: Context, k: Int): List<Pair<File, Long>> { val t = Past.times(c); return Past.left(c, "take", all()).map { it to (t[it.path] ?: it.lastModified()) }.sortedByDescending { it.second }.take(k) }
    const val ASK = 44; const val RUN = 43; const val END = 45
}
