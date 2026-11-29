package com.saad.netpulse

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps a copy of the history in Download/NetPulse (survives uninstall) and restores it
 * automatically on a fresh install when the local database is empty.
 */
object Backup {
    private const val NAME = "netpulse-backup.json"
    private const val DIR = "Download/NetPulse/"

    fun fullJson(ctx: Context): String {
        val o = JSONObject(Sync.buildJson(ctx))
        val a = JSONArray()
        Db.get(ctx).speeds(500).forEach {
            a.put(JSONObject().put("ts", it.ts).put("down", it.down).put("up", it.up).put("ping", it.ping).put("used", it.used)
                .put("net", it.net).put("ip", it.ip).put("isp", it.isp).put("loc", it.loc).put("vpn", it.vpn).put("link", it.link)
                .put("jitter", it.jitter).put("loss", it.loss).put("dns", it.dns).put("hops", it.hops).put("svc", it.svc).put("gen", it.gen))
        }
        o.put("speeds", a)
        return o.toString()
    }

    private fun restoreSpeeds(ctx: Context, o: JSONObject) {
        val a = o.optJSONArray("speeds") ?: return
        val db = Db.get(ctx)
        if (db.speeds(1).isNotEmpty()) return
        for (i in a.length() - 1 downTo 0) {
            val j = a.getJSONObject(i)
            db.addSpeed(SpeedRow(j.optLong("ts"), j.optDouble("down"), j.optDouble("up"), j.optInt("ping"), j.optLong("used"),
                j.optString("net"), 0, j.optString("ip"), j.optString("isp"), j.optString("loc"), j.optBoolean("vpn"), j.optString("link"),
                j.optInt("jitter"), j.optInt("loss"), j.optInt("dns"), j.optInt("hops"), j.optString("svc"), j.optString("gen")))
        }
    }

    /** Write/refresh the backup file. Needs Android 10+; silently skipped otherwise. */
    fun save(ctx: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        if (Db.get(ctx).daily().isEmpty()) return
        try {
            val cr = ctx.contentResolver
            val coll = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            var uri: android.net.Uri? = null
            cr.query(coll, arrayOf(MediaStore.Downloads._ID), "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf(NAME, "Download/NetPulse%"), null)?.use {
                if (it.moveToFirst()) uri = android.content.ContentUris.withAppendedId(coll, it.getLong(0))
            }
            if (uri == null) {
                val v = ContentValues()
                v.put(MediaStore.Downloads.DISPLAY_NAME, NAME)
                v.put(MediaStore.Downloads.MIME_TYPE, "application/json")
                v.put(MediaStore.Downloads.RELATIVE_PATH, DIR)
                uri = cr.insert(coll, v)
            }
            val u = uri ?: return
            cr.openOutputStream(u, "wt")?.use { it.write(fullJson(ctx).toByteArray()) }
            Prefs.put(ctx, "lastBackup", System.currentTimeMillis())
        } catch (t: Throwable) {
        }
    }

    /** Fresh install: pull history back from the Download copy, then from GitHub. Returns a short status. */
    fun restoreIfEmpty(ctx: Context): String {
        val db = Db.get(ctx)
        if (db.daily().isNotEmpty()) return ""
        var msg = ""
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val cr = ctx.contentResolver
                val coll = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                cr.query(coll, arrayOf(MediaStore.Downloads._ID), "${MediaStore.Downloads.DISPLAY_NAME}=?", arrayOf(NAME), "${MediaStore.Downloads.DATE_MODIFIED} DESC")?.use {
                    if (it.moveToFirst()) {
                        val u = android.content.ContentUris.withAppendedId(coll, it.getLong(0))
                        val txt = cr.openInputStream(u)?.bufferedReader()?.use { r -> r.readText() }
                        if (txt != null) {
                            val n = Sync.mergeJson(ctx, txt, true)
                            restoreSpeeds(ctx, JSONObject(txt))
                            msg = "Restored $n days from Download/NetPulse"
                        }
                    }
                }
            } catch (t: Throwable) {
            }
        }
        if (Prefs.s(ctx, "syncToken").isNotBlank()) {
            try { msg += " " + Sync.pull(ctx) } catch (t: Throwable) { }
        }
        return msg.trim()
    }
}
