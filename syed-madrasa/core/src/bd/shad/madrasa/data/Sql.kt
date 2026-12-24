package bd.shad.madrasa.data

/** The few things the app needs from SQLite. The phone and the test bench each have their own version of this. */
interface Sql {
    /** Runs a statement; gives back the number of changed rows (or 0 for table changes). */
    fun exec(sql: String, vararg a: Any?): Int
    /** Runs an INSERT and gives back the new id. */
    fun insert(sql: String, vararg a: Any?): Long
    fun <T> query(sql: String, args: List<Any?> = emptyList(), map: (Row) -> T): List<T>
    /** All or nothing: when [block] fails, nothing of it is kept. May be nested. */
    fun <T> tx(block: () -> T): T
    fun close()
}

interface Row {
    val names: List<String>
    /** Text of a column, or null. Whole numbers come without a decimal point. */
    fun str(i: Int): String?
    fun long(i: Int): Long
    fun dbl(i: Int): Double
}

/** One saved record. Every value is read as text; money is in poisha (1 taka = 100). */
data class Rec(val f: Map<String, String> = emptyMap()) {
    constructor(vararg p: Pair<String, Any?>) : this(p.associate { it.first to (it.second?.toString() ?: "") })
    val id: Long get() = long("id")
    operator fun get(k: String): String = f[k] ?: ""
    fun has(k: String) = !f[k].isNullOrBlank()
    fun long(k: String): Long = f[k]?.trim()?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() } ?: 0L
    fun int(k: String): Int = long(k).toInt()
    fun num(k: String): Double = f[k]?.trim()?.toDoubleOrNull() ?: 0.0
    fun yes(k: String): Boolean = f[k] == "1"
    fun with(vararg p: Pair<String, Any?>): Rec = Rec(f + p.associate { it.first to (it.second?.toString() ?: "") })
}

fun Sql.recs(sql: String, vararg a: Any?): List<Rec> = query(sql, a.toList()) { r ->
    val m = LinkedHashMap<String, String>(r.names.size * 2)
    r.names.forEachIndexed { i, n -> r.str(i)?.let { v -> if (v.isNotEmpty()) m[n] = v } }
    Rec(m)
}
fun Sql.rec(sql: String, vararg a: Any?): Rec? = recs(sql, *a).firstOrNull()
fun Sql.byId(table: String, id: Long): Rec? = rec("SELECT * FROM $table WHERE id=?", id)
fun Sql.long(sql: String, vararg a: Any?): Long = query(sql, a.toList()) { it.long(0) }.firstOrNull() ?: 0L
fun Sql.str(sql: String, vararg a: Any?): String = query(sql, a.toList()) { it.str(0) ?: "" }.firstOrNull() ?: ""

private val columnCache = HashMap<String, Map<String, String>>()
/** Column name to type, for a table. */
fun Sql.columns(table: String): Map<String, String> = synchronized(columnCache) {
    columnCache.getOrPut(table) { query("PRAGMA table_info($table)") { it.str(1)!! to (it.str(2) ?: "TEXT") }.toMap() }
}
fun forgetColumns() = synchronized(columnCache) { columnCache.clear() }

/** Text as it should go into a column of this type. */
private fun typed(type: String, v: String?): Any? = when {
    type.startsWith("INT") -> v?.trim()?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    type.startsWith("REAL") -> v?.trim()?.toDoubleOrNull()
    else -> v?.trim() ?: ""
}

/**
 * Saves the known columns of [r]. A record with an id that exists is changed (only the columns given),
 * anything else is added. Gives back the id.
 */
fun Sql.save(table: String, r: Rec): Long {
    val cols = columns(table)
    val use = r.f.filterKeys { it != "id" && it in cols }
    if (r.id != 0L && long("SELECT COUNT(*) FROM $table WHERE id=?", r.id) > 0) {
        if (use.isNotEmpty()) exec("UPDATE $table SET " + use.keys.joinToString { "$it=?" } + " WHERE id=?", *(use.map { (k, v) -> typed(cols.getValue(k), v) } + r.id).toTypedArray())
        return r.id
    }
    val keys = use.keys.toMutableList(); val vals = use.map { (k, v) -> typed(cols.getValue(k), v) }.toMutableList()
    // leave out empty values so the column's own default is used
    for (i in keys.indices.reversed()) if (vals[i] == null || vals[i] == "") { keys.removeAt(i); vals.removeAt(i) }
    if (r.id != 0L) { keys.add("id"); vals.add(r.id) }
    if (keys.isEmpty()) return insert("INSERT INTO $table DEFAULT VALUES")
    return insert("INSERT INTO $table(" + keys.joinToString() + ") VALUES(" + keys.joinToString { "?" } + ")", *vals.toTypedArray())
}
