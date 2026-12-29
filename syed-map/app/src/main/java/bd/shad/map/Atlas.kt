package bd.shad.map

import android.database.sqlite.SQLiteDatabase
import bd.shad.map.find.PlacesDb
import bd.shad.map.find.Sql
import bd.shad.map.route.LL
import bd.shad.map.route.RoadGraph
import bd.shad.map.route.Router
import bd.shad.map.transit.Transit
import java.io.File

/** The places of the map, opened only for reading. */
class PlaceDb(f: File) : Sql {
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
        return db ?: Pack.file("bd.places")?.let { f -> runCatching { PlacesDb(PlaceDb(f)) }.getOrNull() }?.also { db = it }
    }

    @Synchronized fun router(): Router? {
        fresh()
        return way ?: Pack.file("bd.graph")?.let { f -> runCatching { Router(RoadGraph.open(f)) }.getOrNull() }?.also { way = it }
    }

    /** The shape of the lists that this app can read. */
    const val FORMAT = 1
    private var rides: Transit? = null
    private val lists get() = File(MapApp.app.filesDir, "lists").apply { mkdirs() }

    /**
     * Buses, metro and trains. They are inside the app, so they work before the map is on the phone.
     * When newer lists have come from the internet, those are used. They change only when the app starts,
     * since the open pages count on the numbers of the stops.
     */
    @Synchronized fun transit(): Transit = rides ?: run {
        val own = Transit(MapApp.app.assets.open("transit.json").use { it.readBytes().toString(Charsets.UTF_8) })
        val f = listFile()
        val t = if (f != null && f.name.substringAfter('-').toInt() > own.version) runCatching { Transit(f.readText()) }.getOrNull() else null
        if (t == null) f?.delete()
        t ?: own
    }.also { rides = it }

    private fun listFile() = lists.listFiles().orEmpty().filter { Regex("$FORMAT-\\d+").matches(it.name) }.maxByOrNull { it.name.substringAfter('-').toInt() }

    /** The newest lists on the phone. */
    fun listVersion(): Int = maxOf(transit().version, listFile()?.name?.substringAfter('-')?.toInt() ?: 0)

    fun keepLists(v: Int, text: String) {
        val tmp = File(lists, "new")
        tmp.writeText(text)
        tmp.renameTo(File(lists, "$FORMAT-$v"))
        lists.listFiles().orEmpty().filter { it.name != "$FORMAT-$v" }.forEach { it.delete() }
    }

    /** "Savar, Dhaka" */
    fun area(p: LL): String = runCatching { places()?.areaOf(p, Store.labels == 0) }.getOrNull() ?: ""

    fun road(p: LL): String {
        val r = router() ?: return ""
        val hit = runCatching { r.nearestRoad(p, 60.0) }.getOrNull() ?: return ""
        val n = r.nameOf(hit) ?: return ""
        return if (Store.labels == 0) n.english else n.bangla
    }
}
