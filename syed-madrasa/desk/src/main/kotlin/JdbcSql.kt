import bd.shad.madrasa.data.Row
import bd.shad.madrasa.data.Sql
import java.io.File
import java.sql.DriverManager
import java.sql.ResultSet
import java.sql.Types

/** SQLite for the test bench. */
class JdbcSql(file: File) : Sql {
    private val c = DriverManager.getConnection("jdbc:sqlite:${file.path}").also { it.createStatement().use { s -> s.execute("PRAGMA foreign_keys=ON"); s.execute("PRAGMA journal_mode=WAL") } }
    private var depth = 0
    private fun st(sql: String, a: List<Any?>) = c.prepareStatement(sql).also { s -> a.forEachIndexed { i, v -> when (v) { null -> s.setNull(i + 1, Types.NULL); is Long -> s.setLong(i + 1, v); is Int -> s.setLong(i + 1, v.toLong()); is Double -> s.setDouble(i + 1, v); else -> s.setString(i + 1, v.toString()) } } }
    @Synchronized override fun exec(sql: String, vararg a: Any?): Int = st(sql, a.toList()).use { it.executeUpdate() }
    @Synchronized override fun insert(sql: String, vararg a: Any?): Long { exec(sql, *a); return query("SELECT last_insert_rowid()") { it.long(0) }.first() }
    @Synchronized override fun <T> query(sql: String, args: List<Any?>, map: (Row) -> T): List<T> = st(sql, args).use { s ->
        val out = ArrayList<T>(); if (!s.execute()) return out
        s.resultSet.use { r -> val row = R(r); while (r.next()) out.add(map(row)) }; out }
    @Synchronized override fun <T> tx(block: () -> T): T {
        val d = depth++; exec(if (d == 0) "BEGIN" else "SAVEPOINT s$d")
        try { val r = block(); depth--; exec(if (d == 0) "COMMIT" else "RELEASE s$d"); return r }
        catch (e: Throwable) { depth = d; if (d == 0) exec("ROLLBACK") else { exec("ROLLBACK TO s$d"); exec("RELEASE s$d") }; throw e }
    }
    override fun close() = c.close()
    private class R(val r: ResultSet) : Row {
        override val names = (1..r.metaData.columnCount).map { r.metaData.getColumnLabel(it) }
        override fun str(i: Int): String? = r.getObject(i + 1)?.let { if (it is Double) bd.shad.madrasa.data.Fmt.plain(it) else it.toString() }
        override fun long(i: Int) = r.getLong(i + 1)
        override fun dbl(i: Int) = r.getDouble(i + 1)
    }
}
