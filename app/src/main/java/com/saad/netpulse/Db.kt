package com.saad.netpulse

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class DayRow(val day: String, val m: Long, val w: Long) {
    val total: Long get() = m + w
}

data class AppRow(val pkg: String, val m: Long, val w: Long) {
    val total: Long get() = m + w
}

data class LogRow(
    val ts: Long, val net: String, val tech: String, val band: String,
    val rsrp: Int, val rsrq: Int, val snr: Int, val pci: Int, val cid: String, val tac: Int
)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "np.db", null, 1) {
    companion object {
        @Volatile private var inst: Db? = null
        fun get(c: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(c.applicationContext).also { inst = it }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE daily(day TEXT PRIMARY KEY, m INTEGER NOT NULL, w INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE app_daily(day TEXT NOT NULL, pkg TEXT NOT NULL, m INTEGER NOT NULL, w INTEGER NOT NULL, PRIMARY KEY(day, pkg))")
        db.execSQL("CREATE TABLE remote(dev TEXT NOT NULL, day TEXT NOT NULL, m INTEGER NOT NULL, w INTEGER NOT NULL, PRIMARY KEY(dev, day))")
        db.execSQL("CREATE TABLE cell_log(ts INTEGER, net TEXT, tech TEXT, band TEXT, rsrp INTEGER, rsrq INTEGER, snr INTEGER, pci INTEGER, cid TEXT, tac INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    /** History only ever grows: the Android system purges old stats, we never lower a stored value. */
    fun upsertDay(day: String, m: Long, w: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO daily(day,m,w) VALUES(?,?,?)", arrayOf<Any?>(day, m, w))
        d.execSQL("UPDATE daily SET m=MAX(m,?), w=MAX(w,?) WHERE day=?", arrayOf<Any?>(m, w, day))
    }

    fun daily(): List<DayRow> {
        val out = ArrayList<DayRow>()
        readableDatabase.rawQuery("SELECT day,m,w FROM daily ORDER BY day", null).use {
            while (it.moveToNext()) out.add(DayRow(it.getString(0), it.getLong(1), it.getLong(2)))
        }
        return out
    }

    fun upsertRemote(dev: String, day: String, m: Long, w: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO remote(dev,day,m,w) VALUES(?,?,?,?)", arrayOf<Any?>(dev, day, m, w))
        d.execSQL("UPDATE remote SET m=MAX(m,?), w=MAX(w,?) WHERE dev=? AND day=?", arrayOf<Any?>(m, w, dev, day))
    }

    fun devices(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT DISTINCT dev FROM remote ORDER BY dev", null).use {
            while (it.moveToNext()) out.add(it.getString(0))
        }
        return out
    }

    fun remoteDaily(dev: String): List<DayRow> {
        val out = ArrayList<DayRow>()
        readableDatabase.rawQuery("SELECT day,m,w FROM remote WHERE dev=? ORDER BY day", arrayOf(dev)).use {
            while (it.moveToNext()) out.add(DayRow(it.getString(0), it.getLong(1), it.getLong(2)))
        }
        return out
    }

    fun upsertApp(day: String, pkg: String, m: Long, w: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO app_daily(day,pkg,m,w) VALUES(?,?,?,?)", arrayOf<Any?>(day, pkg, m, w))
        d.execSQL("UPDATE app_daily SET m=MAX(m,?), w=MAX(w,?) WHERE day=? AND pkg=?", arrayOf<Any?>(m, w, day, pkg))
    }

    fun apps(day: String): List<AppRow> {
        val out = ArrayList<AppRow>()
        readableDatabase.rawQuery(
            "SELECT pkg,m,w FROM app_daily WHERE day=? ORDER BY (m+w) DESC LIMIT 60", arrayOf(day)
        ).use {
            while (it.moveToNext()) out.add(AppRow(it.getString(0), it.getLong(1), it.getLong(2)))
        }
        return out
    }

    fun insertCell(r: LogRow) {
        writableDatabase.execSQL(
            "INSERT INTO cell_log(ts,net,tech,band,rsrp,rsrq,snr,pci,cid,tac) VALUES(?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(r.ts, r.net, r.tech, r.band, r.rsrp, r.rsrq, r.snr, r.pci, r.cid, r.tac)
        )
    }

    fun cells(limit: Int): List<LogRow> {
        val out = ArrayList<LogRow>()
        readableDatabase.rawQuery(
            "SELECT ts,net,tech,band,rsrp,rsrq,snr,pci,cid,tac FROM cell_log ORDER BY ts DESC LIMIT $limit", null
        ).use {
            while (it.moveToNext()) out.add(
                LogRow(it.getLong(0), it.getString(1) ?: "", it.getString(2) ?: "", it.getString(3) ?: "",
                    it.getInt(4), it.getInt(5), it.getInt(6), it.getInt(7), it.getString(8) ?: "", it.getInt(9))
            )
        }
        return out
    }
}
