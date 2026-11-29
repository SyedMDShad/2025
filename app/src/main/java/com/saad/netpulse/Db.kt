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

data class Dev(val name: String, val kind: String)
data class SpeedRow(
    val ts: Long, val down: Double, val up: Double, val ping: Int, val used: Long, val net: String,
    val id: Long = 0, val ip: String = "", val isp: String = "", val loc: String = "", val vpn: Boolean = false,
    val link: String = "", val jitter: Int = 0, val loss: Int = 0, val dns: Int = 0, val hops: Int = 0,
    val svc: String = "", val gen: String = ""
)
data class TowerRow(val lat: Double, val lon: Double, val src: String, val ts: Long)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "np.db", null, 3) {
    companion object {
        @Volatile private var inst: Db? = null
        fun get(c: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(c.applicationContext).also { inst = it }
        }
    }

    private fun createExtra(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS events(ts INTEGER, text TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS speedtests(ts INTEGER, down REAL, up REAL, ping INTEGER, used INTEGER, net TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS samples(k TEXT NOT NULL, lat REAL, lon REAL, p INTEGER, ts INTEGER)")
        db.execSQL("CREATE TABLE IF NOT EXISTS tower(k TEXT PRIMARY KEY, lat REAL, lon REAL, src TEXT, ts INTEGER)")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE daily(day TEXT PRIMARY KEY, m INTEGER NOT NULL, w INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE app_daily(day TEXT NOT NULL, pkg TEXT NOT NULL, m INTEGER NOT NULL, w INTEGER NOT NULL, PRIMARY KEY(day, pkg))")
        db.execSQL("CREATE TABLE remote(dev TEXT NOT NULL, day TEXT NOT NULL, m INTEGER NOT NULL, w INTEGER NOT NULL, kind TEXT NOT NULL DEFAULT 'pc', PRIMARY KEY(dev, day))")
        db.execSQL("CREATE TABLE cell_log(ts INTEGER, net TEXT, tech TEXT, band TEXT, rsrp INTEGER, rsrq INTEGER, snr INTEGER, pci INTEGER, cid TEXT, tac INTEGER)")
        createExtra(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
        if (o < 2) {
            db.execSQL("ALTER TABLE remote ADD COLUMN kind TEXT NOT NULL DEFAULT 'pc'")
            createExtra(db)
        }
        if (o < 3) {
            createExtra(db)
            for (c in listOf("ip TEXT", "isp TEXT", "loc TEXT", "vpn INTEGER", "link TEXT", "jitter INTEGER", "loss INTEGER", "dns INTEGER", "hops INTEGER", "svc TEXT", "gen TEXT")) {
                try { db.execSQL("ALTER TABLE speedtests ADD COLUMN $c") } catch (t: Throwable) { }
            }
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // fresh installs get the extra speedtest columns here (idempotent)
        val have = HashSet<String>()
        db.rawQuery("PRAGMA table_info(speedtests)", null).use { while (it.moveToNext()) have.add(it.getString(1)) }
        for (c in listOf("ip TEXT", "isp TEXT", "loc TEXT", "vpn INTEGER", "link TEXT", "jitter INTEGER", "loss INTEGER", "dns INTEGER", "hops INTEGER", "svc TEXT", "gen TEXT")) {
            if (c.substringBefore(' ') !in have) try { db.execSQL("ALTER TABLE speedtests ADD COLUMN $c") } catch (t: Throwable) { }
        }
    }

    /** History only ever grows: the Android system purges old stats, we never lower a stored value. */
    fun upsertDay(day: String, m: Long, w: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO daily(day,m,w) VALUES(?,?,?)", arrayOf<Any?>(day, m, w))
        d.execSQL("UPDATE daily SET m=MAX(m,?), w=MAX(w,?) WHERE day=?", arrayOf<Any?>(m, w, day))
    }

    /** Used by the permission-free counter (TrafficStats). */
    fun addDelta(day: String, dm: Long, dw: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO daily(day,m,w) VALUES(?,0,0)", arrayOf<Any?>(day))
        d.execSQL("UPDATE daily SET m=m+?, w=w+? WHERE day=?", arrayOf<Any?>(dm, dw, day))
    }

    fun daily(): List<DayRow> {
        val out = ArrayList<DayRow>()
        readableDatabase.rawQuery("SELECT day,m,w FROM daily ORDER BY day", null).use {
            while (it.moveToNext()) out.add(DayRow(it.getString(0), it.getLong(1), it.getLong(2)))
        }
        return out
    }

    fun upsertRemote(dev: String, kind: String, day: String, m: Long, w: Long) {
        val d = writableDatabase
        d.execSQL("INSERT OR IGNORE INTO remote(dev,day,m,w,kind) VALUES(?,?,?,?,?)", arrayOf<Any?>(dev, day, m, w, kind))
        d.execSQL("UPDATE remote SET m=MAX(m,?), w=MAX(w,?), kind=? WHERE dev=? AND day=?", arrayOf<Any?>(m, w, kind, dev, day))
    }

    fun devices(): List<Dev> {
        val out = ArrayList<Dev>()
        readableDatabase.rawQuery("SELECT dev, MAX(kind) FROM remote GROUP BY dev ORDER BY dev", null).use {
            while (it.moveToNext()) out.add(Dev(it.getString(0), it.getString(1) ?: "pc"))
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

    fun addEvent(ts: Long, text: String) {
        writableDatabase.execSQL("INSERT INTO events(ts,text) VALUES(?,?)", arrayOf<Any?>(ts, text))
    }

    fun events(limit: Int): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        readableDatabase.rawQuery("SELECT ts,text FROM events ORDER BY ts DESC LIMIT $limit", null).use {
            while (it.moveToNext()) out.add(it.getLong(0) to (it.getString(1) ?: ""))
        }
        return out
    }

    fun addSpeed(r: SpeedRow) {
        writableDatabase.execSQL(
            "INSERT INTO speedtests(ts,down,up,ping,used,net,ip,isp,loc,vpn,link,jitter,loss,dns,hops,svc,gen) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(r.ts, r.down, r.up, r.ping, r.used, r.net, r.ip, r.isp, r.loc, if (r.vpn) 1 else 0, r.link, r.jitter, r.loss, r.dns, r.hops, r.svc, r.gen)
        )
    }

    fun speeds(limit: Int): List<SpeedRow> {
        val out = ArrayList<SpeedRow>()
        readableDatabase.rawQuery(
            "SELECT rowid,ts,down,up,ping,used,net,ip,isp,loc,vpn,link,jitter,loss,dns,hops,svc,gen FROM speedtests ORDER BY ts DESC LIMIT $limit", null
        ).use {
            while (it.moveToNext()) out.add(
                SpeedRow(
                    it.getLong(1), it.getDouble(2), it.getDouble(3), it.getInt(4), it.getLong(5), it.getString(6) ?: "",
                    it.getLong(0), it.getString(7) ?: "", it.getString(8) ?: "", it.getString(9) ?: "", it.getInt(10) == 1,
                    it.getString(11) ?: "", it.getInt(12), it.getInt(13), it.getInt(14), it.getInt(15), it.getString(16) ?: "", it.getString(17) ?: ""
                )
            )
        }
        return out
    }

    fun deleteSpeed(id: Long) {
        writableDatabase.execSQL("DELETE FROM speedtests WHERE rowid=?", arrayOf<Any?>(id))
    }

    fun clearSpeeds() {
        writableDatabase.execSQL("DELETE FROM speedtests")
    }

    fun addSample(k: String, lat: Double, lon: Double, p: Int) {
        val d = writableDatabase
        d.execSQL("INSERT INTO samples(k,lat,lon,p,ts) VALUES(?,?,?,?,?)", arrayOf<Any?>(k, lat, lon, p, System.currentTimeMillis()))
        d.execSQL("DELETE FROM samples WHERE k=? AND rowid NOT IN (SELECT rowid FROM samples WHERE k=? ORDER BY ts DESC LIMIT 400)", arrayOf<Any?>(k, k))
    }

    fun samples(k: String): List<Triple<Double, Double, Int>> {
        val out = ArrayList<Triple<Double, Double, Int>>()
        readableDatabase.rawQuery("SELECT lat,lon,p FROM samples WHERE k=?", arrayOf(k)).use {
            while (it.moveToNext()) out.add(Triple(it.getDouble(0), it.getDouble(1), it.getInt(2)))
        }
        return out
    }

    fun tower(k: String): TowerRow? {
        readableDatabase.rawQuery("SELECT lat,lon,src,ts FROM tower WHERE k=?", arrayOf(k)).use {
            if (it.moveToFirst()) return TowerRow(it.getDouble(0), it.getDouble(1), it.getString(2) ?: "", it.getLong(3))
        }
        return null
    }

    fun putTower(k: String, lat: Double, lon: Double, src: String) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO tower(k,lat,lon,src,ts) VALUES(?,?,?,?,?)",
            arrayOf<Any?>(k, lat, lon, src, System.currentTimeMillis())
        )
    }

    fun insertCell(ts: Long, net: String, tech: String, band: String, rsrp: Int, rsrq: Int, snr: Int, pci: Int, cid: String, tac: Int) {
        writableDatabase.execSQL(
            "INSERT INTO cell_log(ts,net,tech,band,rsrp,rsrq,snr,pci,cid,tac) VALUES(?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(ts, net, tech, band, rsrp, rsrq, snr, pci, cid, tac)
        )
    }
}
