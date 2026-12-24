package bd.shad.madrasa

import android.database.Cursor
import android.database.sqlite.SQLiteCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteProgram
import bd.shad.madrasa.data.Fmt
import bd.shad.madrasa.data.Row
import bd.shad.madrasa.data.Sql
import java.io.File

/** The phone's own SQLite. Pages can read while something is being saved. */
class AndroidSql(file: File) : Sql {
    private val db: SQLiteDatabase = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).apply { setForeignKeyConstraintsEnabled(true) }
    private val depth = ThreadLocal.withInitial { 0 }

    private fun bind(p: SQLiteProgram, a: List<Any?>) = a.forEachIndexed { i, v -> when (v) {
        null -> p.bindNull(i + 1); is Long -> p.bindLong(i + 1, v); is Int -> p.bindLong(i + 1, v.toLong()); is Double -> p.bindDouble(i + 1, v); is Boolean -> p.bindLong(i + 1, if (v) 1 else 0); else -> p.bindString(i + 1, v.toString()) } }

    override fun exec(sql: String, vararg a: Any?): Int = db.compileStatement(sql).use { s -> bind(s, a.toList()); s.executeUpdateDelete() }
    override fun insert(sql: String, vararg a: Any?): Long = db.compileStatement(sql).use { s -> bind(s, a.toList()); s.executeInsert() }
    override fun <T> query(sql: String, args: List<Any?>, map: (Row) -> T): List<T> =
        db.rawQueryWithFactory({ _, driver, table, q -> bind(q, args); SQLiteCursor(driver, table, q) }, sql, null, null).use { c ->
            val out = ArrayList<T>(c.count); val row = R(c); while (c.moveToNext()) out.add(map(row)); out }

    override fun <T> tx(block: () -> T): T {
        val d = depth.get()!!
        if (d == 0) {
            db.beginTransactionNonExclusive()
            try { depth.set(1); val r = block(); db.setTransactionSuccessful(); return r } finally { depth.set(0); db.endTransaction() }
        }
        db.execSQL("SAVEPOINT s$d"); depth.set(d + 1)
        try { val r = block(); depth.set(d); db.execSQL("RELEASE s$d"); return r }
        catch (e: Throwable) { depth.set(d); db.execSQL("ROLLBACK TO s$d"); db.execSQL("RELEASE s$d"); throw e }
    }
    override fun close() = db.close()

    private class R(val c: Cursor) : Row {
        override val names: List<String> = c.columnNames.toList()
        override fun str(i: Int): String? = when (c.getType(i)) { Cursor.FIELD_TYPE_NULL -> null; Cursor.FIELD_TYPE_FLOAT -> Fmt.plain(c.getDouble(i)); else -> c.getString(i) }
        override fun long(i: Int) = c.getLong(i)
        override fun dbl(i: Int) = c.getDouble(i)
    }
}
