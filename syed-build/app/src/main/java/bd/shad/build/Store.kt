package bd.shad.build

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File

const val TAG = "SyedBuild"

/**
 * All data lives in one JSON file in the app's private storage (files/data/build.json); photos in files/photos.
 * Android keeps these folders when the app is updated, so everything stays for life.
 * Each save writes a new file first and swaps it in, keeping the last good file as a spare.
 * Once a day a copy is kept in files/backups (last 14 days).
 */
object Repo {
    private val lock = Any()
    private var loaded = false
    lateinit var dir: File; private set
    lateinit var photoDir: File; private set
    lateinit var backupDir: File; private set
    lateinit var prefs: SharedPreferences; private set

    val projects = mutableStateListOf<Project>()
    val estimates = mutableStateListOf<Estimate>()
    val logs = mutableStateListOf<LogEntry>()
    val workers = mutableStateListOf<Worker>()
    val attends = mutableStateListOf<Attend>()
    val payments = mutableStateListOf<Payment>()
    val plans = mutableStateListOf<Plan>()
    var rates by mutableStateOf(Rates())
    var currentId by mutableStateOf("")

    fun init(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            val app = ctx.applicationContext
            prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
            dir = File(app.filesDir, "data").apply { mkdirs() }
            photoDir = File(app.filesDir, "photos").apply { mkdirs() }
            backupDir = File(app.filesDir, "backups").apply { mkdirs() }
            val main = File(dir, "build.json"); val spare = File(dir, "build.json.bak")
            val o = readJson(main) ?: readJson(spare)
            if (o != null) apply(AllData.fromJson(o))
            if (projects.isEmpty()) {
                projects.add(Project(name = "My House", place = ""))
                saveLocked()
            }
            currentId = prefs.getString("current", null)?.takeIf { id -> projects.any { it.id == id } } ?: projects.first().id
            loaded = true
            dailyCopy()
        }
    }

    private fun readJson(f: File): JSONObject? = runCatching { if (f.exists()) JSONObject(f.readText()) else null }
        .onFailure { Log.w(TAG, "could not read ${f.name}: ${it.message}") }.getOrNull()

    private fun apply(d: AllData) {
        projects.clear(); projects.addAll(d.projects)
        estimates.clear(); estimates.addAll(d.estimates)
        logs.clear(); logs.addAll(d.logs)
        workers.clear(); workers.addAll(d.workers)
        attends.clear(); attends.addAll(d.attends)
        payments.clear(); payments.addAll(d.payments)
        plans.clear(); plans.addAll(d.plans)
        rates = d.rates
    }

    fun snapshot(): AllData = AllData(projects.toList(), estimates.toList(), logs.toList(), workers.toList(), attends.toList(),
        payments.toList(), plans.toList(), rates)

    fun save() { synchronized(lock) { saveLocked() } }

    private fun saveLocked() {
        val text = snapshot().toJson().toString()
        val main = File(dir, "build.json"); val tmp = File(dir, "build.json.tmp"); val spare = File(dir, "build.json.bak")
        runCatching {
            tmp.writeText(text)
            if (main.exists()) main.copyTo(spare, overwrite = true)
            if (!tmp.renameTo(main)) { main.writeText(text); tmp.delete() }
        }.onFailure { Log.e(TAG, "save failed", it) }
    }

    /** Keeps one copy of the data per day for the last 14 days. */
    private fun dailyCopy() {
        runCatching {
            val today = Day.today()
            val f = File(backupDir, "build-$today.json")
            if (!f.exists()) {
                f.writeText(snapshot().toJson().toString())
                backupDir.listFiles { x -> x.name.startsWith("build-") && x.name.endsWith(".json") }
                    ?.sortedByDescending { it.name }?.drop(14)?.forEach { it.delete() }
            }
        }
    }

    fun dailyCopies(): List<File> = backupDir.listFiles { x -> x.name.startsWith("build-") && x.name.endsWith(".json") }
        ?.sortedByDescending { it.name } ?: emptyList()

    /** Loads everything from a backup. Returns false when the text is not a SYED Build backup. */
    fun restore(text: String): Boolean {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (!AllData.isOurs(o)) return false
        val d = AllData.fromJson(o)
        if (d.projects.isEmpty()) return false
        synchronized(lock) {
            apply(d)
            if (projects.none { it.id == currentId }) setCurrent(projects.first().id)
            saveLocked()
        }
        return true
    }

    // ---------- Projects ----------
    val current: Project get() = projects.firstOrNull { it.id == currentId } ?: projects.firstOrNull() ?: Project(name = "My House")

    fun setCurrent(id: String) { currentId = id; prefs.edit().putString("current", id).apply() }

    fun upsertProject(p: Project) {
        val i = projects.indexOfFirst { it.id == p.id }
        if (i >= 0) projects[i] = p else projects.add(p)
        save()
    }

    fun deleteProject(id: String) {
        if (projects.size <= 1) return
        val wids = workers.filter { it.projectId == id }.map { it.id }.toSet()
        logs.filter { it.projectId == id }.forEach { e -> e.photos.forEach { File(photoDir, it).delete() } }
        projects.removeAll { it.id == id }
        estimates.removeAll { it.projectId == id }
        logs.removeAll { it.projectId == id }
        workers.removeAll { it.projectId == id }
        attends.removeAll { it.workerId in wids }
        payments.removeAll { it.projectId == id }
        plans.removeAll { it.projectId == id }
        if (currentId == id) setCurrent(projects.first().id)
        save()
    }

    fun totals(p: Project = current): Totals = Sums.totals(p, snapshot())

    // ---------- Estimates ----------
    fun addEstimate(e: Estimate) { estimates.add(0, e); save() }
    fun deleteEstimate(id: String) { estimates.removeAll { it.id == id }; save() }

    // ---------- Log ----------
    fun upsertLog(e: LogEntry) {
        val i = logs.indexOfFirst { it.id == e.id }
        if (i >= 0) {
            val old = logs[i]
            old.photos.filter { it !in e.photos }.forEach { File(photoDir, it).delete() }
            logs[i] = e
        } else logs.add(e)
        save()
    }

    fun deleteLog(id: String) {
        logs.firstOrNull { it.id == id }?.photos?.forEach { File(photoDir, it).delete() }
        logs.removeAll { it.id == id }; save()
    }

    // ---------- Labour ----------
    fun upsertWorker(w: Worker) {
        val i = workers.indexOfFirst { it.id == w.id }
        if (i >= 0) workers[i] = w else workers.add(w)
        save()
    }

    fun deleteWorker(id: String) {
        workers.removeAll { it.id == id }; attends.removeAll { it.workerId == id }; payments.removeAll { it.workerId == id }; save()
    }

    fun attendance(workerId: String, day: String): Double = attends.firstOrNull { it.workerId == workerId && it.day == day }?.value ?: 0.0

    fun setAttendance(w: Worker, day: String, value: Double) {
        val i = attends.indexOfFirst { it.workerId == w.id && it.day == day }
        when {
            value <= 0 -> if (i >= 0) attends.removeAt(i)
            i >= 0 -> attends[i] = attends[i].copy(value = value)
            else -> attends.add(Attend(w.id, day, value, w.wage))
        }
        save()
    }

    fun addPayment(p: Payment) { payments.add(p); save() }
    fun deletePayment(id: String) { payments.removeAll { it.id == id }; save() }

    // ---------- Plans ----------
    fun upsertPlan(p: Plan) {
        val i = plans.indexOfFirst { it.id == p.id }
        if (i >= 0) plans[i] = p else plans.add(p)
        save()
    }

    fun deletePlan(id: String) { plans.removeAll { it.id == id }; save() }

    // ---------- Rates ----------
    fun updateRates(r: Rates) { rates = r; save() }
}

object Prefs {
    private val p get() = Repo.prefs
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) { p.edit().putInt("theme", v).apply() }
}
