package bd.shad.cloud

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

val bg = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** A backup in the cloud that was locked with another lock code (from an earlier install). */
class Pending(val header: VaultHeader, val sealed: ByteArray)

/**
 * One storage section ("Telegram" or "Google Drive") with its own encrypted file list.
 * The list is saved on the phone at once and copied to the cloud a few seconds later.
 */
abstract class Space(val key: String, val title: String) {
    private val lock = Any()
    private var work = CloudIndex()
    @Volatile var snap: CloudIndex = CloudIndex()
        private set
    var rev by mutableIntStateOf(0)
        private set
    var syncNote by mutableStateOf("")
    var pending by mutableStateOf<Pending?>(null)

    private lateinit var dir: File
    private val localFile get() = File(dir, "index_$key.syc")
    val tmp get() = File(Bus.app.cacheDir, "work_$key").apply { mkdirs() }
    private var pushJob: Job? = null
    private val pushLock = Mutex()
    @Volatile private var dirty = false

    abstract val ready: Boolean
    abstract fun stores(): List<PartStore>
    abstract fun homes(): List<IndexHome>
    abstract val encryptAlways: Boolean
    open suspend fun pick(need: Long): PartStore = Engine.pickByFree(stores(), need, mutableMapOf())
    fun store(id: String): PartStore? = stores().firstOrNull { it.id == id }
    val encrypt get() = encryptAlways || Prefs.driveEncrypt

    fun init(ctx: Context) {
        dir = ctx.partFiles
        val m = Vault.master
        if (m != null && localFile.exists()) {
            runCatching {
                val (_, sealed) = IndexFile.unpack(localFile.readBytes())
                set(CloudIndex.open(m, key, sealed))
            }.onFailure { Log.w("SyedCloud", "index $key", it) }
        }
    }

    /** Opens the list after the lock code is entered on a new install (the key wasn't on the phone before). */
    fun reload() { if (snap.size == 0) init(Bus.app) }

    private fun set(i: CloudIndex) {
        synchronized(lock) { work = i; snap = i.copy() }
        Bus.main { rev++ }
    }

    /** Changes the file list. Everything goes through here, so the screen and background work never clash. */
    fun edit(push: Boolean = true, f: (CloudIndex) -> Unit) {
        synchronized(lock) {
            f(work)
            snap = work.copy()
            val h = Vault.header; val m = Vault.master
            if (h != null && m != null) localFile.writeAtomic(IndexFile.pack(h, work.seal(m, key)))
        }
        Bus.main { rev++ }
        if (push) schedulePush()
    }

    fun schedulePush(delayMs: Long = 8000) {
        dirty = true
        pushJob?.cancel()
        pushJob = bg.launch { delay(delayMs); pushNow() }
    }

    /** Copies the encrypted file list to the cloud, so a new phone can restore everything. */
    suspend fun pushNow(): Boolean = pushLock.withLock {
        if (!ready || !dirty) return@withLock true
        val h = Vault.header ?: return@withLock false; val m = Vault.master ?: return@withLock false
        val bytes = synchronized(lock) { IndexFile.pack(h, work.seal(m, key)) }
        dirty = false
        var ok = true
        for (home in homes()) {
            runCatching { home.saveIndex(bytes, tmp) }.onFailure { ok = false; Log.w("SyedCloud", "push $key", it) }
        }
        if (!ok) { dirty = true; syncNote = "File list not backed up yet. It will try again." ; schedulePush(60_000) }
        else syncNote = ""
        ok
    }

    /**
     * Reads the file list from the cloud and joins it with the one on the phone.
     * Returns false when the backup was locked with another lock code; [pending] then holds it.
     */
    suspend fun restore(): Boolean {
        if (!ready) return true
        var best: Pair<VaultHeader, ByteArray>? = null; var bestVer = -1L
        for (home in homes()) {
            val b = runCatching { home.loadIndex(tmp) }.getOrNull() ?: continue
            val (h, sealed) = runCatching { IndexFile.unpack(b) }.getOrNull() ?: continue
            val ver = if (h.id == Vault.header?.id) runCatching { CloudIndex.open(Vault.key(), key, sealed).version }.getOrDefault(0) else 0
            if (best == null || ver > bestVer) { best = h to sealed; bestVer = ver }
        }
        val (h, sealed) = best ?: return true
        if (h.id == Vault.header?.id) {
            runCatching { merge(CloudIndex.open(Vault.key(), key, sealed)) }
            return true
        }
        pending = Pending(h, sealed)
        return false
    }

    /** Opens a backup locked with an older lock code. File keys are inside the list, so it joins this vault as is. */
    fun adopt(code: String): Boolean {
        val p = pending ?: return true
        val m = try { p.header.unlock(code) } catch (e: BadKeyException) { return false }
        val idx = runCatching { CloudIndex.open(m, key, p.sealed) }.getOrNull() ?: return false
        merge(idx); pending = null
        return true
    }

    private fun merge(remote: CloudIndex) {
        edit {
            for (n in remote.all) {
                val mine = it[n.id]
                if (mine == null || n.modified > mine.modified) it.put(n)
            }
            it.version = maxOf(it.version, remote.version) + 1
        }
    }

    // ---- File actions ----
    fun newFolder(parent: String, name: String): Node {
        var n: Node? = null
        edit { n = Node(Node.newId(), parent, it.freeName(parent, name.trim().ifEmpty { "New folder" }), true).also { x -> it.put(x) } }
        return n!!
    }

    fun rename(id: String, name: String) = edit {
        val n = it[id] ?: return@edit
        it.put(n.copy(name = it.freeName(n.parent, name.trim().ifEmpty { n.name }, id), modified = System.currentTimeMillis()))
    }

    /** Returns how many items were moved (a folder can't go inside itself). */
    fun move(ids: List<String>, to: String): Int {
        var c = 0
        edit {
            for (id in ids) {
                val n = it[id] ?: continue
                if (to.isNotEmpty() && it.isInside(to, id)) continue
                if (n.parent == to) continue
                it.put(n.copy(parent = to, name = it.freeName(to, n.name, id))); c++
            }
        }
        return c
    }

    fun addFile(n: Node) = edit { it.put(n.copy(name = it.freeName(n.parent, n.name, n.id))) }

    fun ensurePath(segments: List<String>): String { var id = ""; edit(false) { id = it.ensurePath("", segments) }; return id }

    /** Takes the files off the list at once and deletes their pieces in the background. */
    fun delete(ids: List<String>) {
        val gone = ArrayList<Node>()
        edit { idx -> ids.forEach { id -> gone.addAll(idx.subtree(id)) }; idx.remove(gone.map { it.id }) }
        val files = gone.filter { !it.folder }
        if (files.isEmpty()) return
        bg.launch {
            runCatching { Engine.deleteParts(files) { store(it) } }.onFailure { Log.w("SyedCloud", "delete parts", it) }
        }
    }
}

object TgSpace : Space("tg", "Telegram") {
    override val ready get() = Tg.ready && Prefs.tgChatId != 0L
    override fun stores(): List<PartStore> = if (Prefs.tgChatId != 0L) listOf(TgStore(Prefs.tgChatId)) else emptyList()
    override fun homes(): List<IndexHome> = stores().filterIsInstance<IndexHome>()
    override val encryptAlways = true
}

object GdSpace : Space("gd", "Google Drive") {
    override val ready get() = Drive.accounts.isNotEmpty()
    override fun stores(): List<PartStore> = Drive.accounts.map { GdStore(it) }
    override fun homes(): List<IndexHome> = stores().filterIsInstance<IndexHome>()
    override val encryptAlways = false
}

/** Demo mode: the same screens with storage kept on this phone, to try the app without signing in. */
object DemoTg : Space("demo_tg", "Telegram") {
    override val ready = true
    private val s by lazy { DemoStore("tg", "Telegram (demo)", Long.MAX_VALUE) }
    override fun stores(): List<PartStore> = listOf(s)
    override fun homes(): List<IndexHome> = listOf(s)
    override val encryptAlways = true
}

object DemoGd : Space("demo_gd", "Google Drive") {
    override val ready = true
    private val s by lazy { listOf(DemoStore("g_demo1", "demo.one@gmail.com", 15L shl 30), DemoStore("g_demo2", "demo.two@gmail.com", 15L shl 30)) }
    override fun stores(): List<PartStore> = s
    override fun homes(): List<IndexHome> = s
    override val encryptAlways = false
}

object Spaces {
    val tg: Space get() = if (Prefs.demo) DemoTg else TgSpace
    val gd: Space get() = if (Prefs.demo) DemoGd else GdSpace
    val all: List<Space> get() = listOf(TgSpace, GdSpace, DemoTg, DemoGd)
    fun byKey(k: String): Space = all.first { it.key == k }
}
