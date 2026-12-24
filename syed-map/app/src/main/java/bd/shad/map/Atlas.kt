package bd.shad.map

import android.database.sqlite.SQLiteDatabase
import bd.shad.map.find.PlacesDb
import bd.shad.map.find.Sql
import bd.shad.map.route.LL
import bd.shad.map.route.RoadGraph
import bd.shad.map.route.Router
import bd.shad.map.transit.Transit
import java.io.File

private class Db(f: File) : Sql {
    private val db = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)

    override fun <T> rows(sql: String, args: Array<String>, read: (Sql.Row) -> T): List<T> = db.rawQuery(sql, args).use { c ->
        val row = object : Sql.Row {
            override fun text(i: Int): String? = c.getString(i)
            override fun long(i: Int) = c.getLong(i)
        }
        val out = ArrayList<T>()
        while (c.moveToNext()) out.add(read(row))
        out
    }

    override fun close() = db.close()
}

/** The road network and the places of the map on the phone, opened when first needed. */
object Atlas {
    private var version = -1
    private var db: PlacesDb? = null
    private var way: Router? = null

    @Synchronized private fun fresh() {
        if (version != Pack.changed) {
            runCatching { db?.close() }
            db = null
            way = null
            version = Pack.changed
        }
    }

    @Synchronized fun places(): PlacesDb? {
        fresh()
        return db ?: Pack.file("bd.places")?.let { f -> runCatching { PlacesDb(Db(f)) }.getOrNull() }?.also { db = it }
    }

    @Synchronized fun router(): Router? {
        fresh()
        return way ?: Pack.file("bd.graph")?.let { f -> runCatching { Router(RoadGraph.open(f)) }.getOrNull() }?.also { way = it }
    }

    private var rides: Transit? = null

    /** Buses, metro and trains. They are inside the app, so they work before the map is on the phone. */
    @Synchronized fun transit(ctx: android.content.Context = MapApp.app): Transit =
        rides ?: Transit(ctx.assets.open("transit.json").use { it.readBytes().toString(Charsets.UTF_8) }).also { rides = it }

    /** "Domar, Nilphamari" */
    fun area(p: LL): String = runCatching { places()?.areaOf(p, Store.labels == 0) }.getOrNull() ?: ""

    fun road(p: LL): String {
        val r = router() ?: return ""
        val hit = runCatching { r.nearestRoad(p, 60.0) }.getOrNull() ?: return ""
        val n = r.nameOf(hit) ?: return ""
        return if (Store.labels == 0) n.english else n.bangla
    }
}
