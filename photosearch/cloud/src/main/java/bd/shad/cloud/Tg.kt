package bd.shad.cloud

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TgError(val code: Int, msg: String) : Exception(msg)

/** Telegram, through TDLib (Telegram's own official client library). Logs in as the user, like any Telegram app. */
object Tg {
    private const val TAG = "SyedCloudTg"
    const val CHANNEL_TITLE = "SYED Cloud Vault"

    @Volatile private var client: Client? = null
    private lateinit var app: Context

    var auth by mutableStateOf<TdApi.AuthorizationState?>(null)
        private set
    var lastError by mutableStateOf("")
    var me by mutableStateOf("")
        private set

    private val fileWaiters = ConcurrentHashMap<Int, (TdApi.File) -> Unit>()
    private val sendWaiters = ConcurrentHashMap<Long, CompletableDeferred<Result<TdApi.Message>>>()
    private val earlySent = ConcurrentHashMap<Long, Result<TdApi.Message>>()

    val ready get() = auth is TdApi.AuthorizationStateReady
    val started get() = client != null

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun apiId(): Int = Prefs.tgApiId.trim().toIntOrNull() ?: 0
    fun apiHash(): String = Prefs.tgApiHash.trim()
    fun hasApi() = apiId() > 0 && apiHash().length >= 16

    private var sleeping = false
    private var again = false

    /** Telegram's line to the phone is closed while nobody looks and nothing is sent, so it uses no battery. The login stays. */
    @Synchronized
    fun sleep() {
        val c = client ?: return
        if (sleeping || !ready) return
        sleeping = true; again = false
        c.send(TdApi.Close()) { }
    }

    @Synchronized private fun closed() {
        client = null; me = ""
        if (sleeping) { sleeping = false; if (again) { again = false; start() } }
    }

    @Synchronized
    fun start() {
        if (sleeping) { again = true; return }
        if (client != null || !hasApi()) return
        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(1)) }
        client = Client.create({ onUpdate(it) }, { Log.w(TAG, "update error", it) }, { Log.w(TAG, "error", it) })
    }

    private fun onUpdate(o: TdApi.Object) {
        when (o) {
            is TdApi.UpdateAuthorizationState -> onAuth(o.authorizationState)
            is TdApi.UpdateFile -> fileWaiters[o.file.id]?.invoke(o.file)
            is TdApi.UpdateMessageSendSucceeded -> done(o.oldMessageId, Result.success(o.message))
            is TdApi.UpdateMessageSendFailed -> done(o.oldMessageId, Result.failure(TgError(o.error.code, o.error.message)))
            else -> {}
        }
    }

    private fun done(oldId: Long, r: Result<TdApi.Message>) {
        val w = sendWaiters.remove(oldId)
        if (w != null) w.complete(r) else earlySent[oldId] = r
    }

    private fun onAuth(s: TdApi.AuthorizationState) {
        auth = s
        when (s) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val p = TdApi.SetTdlibParameters().apply {
                    useTestDc = false
                    databaseDirectory = File(app.partFiles, "tdlib").absolutePath
                    filesDirectory = File(app.partFiles, "tdlib-files").absolutePath
                    databaseEncryptionKey = ByteArray(0)
                    useFileDatabase = true
                    useChatInfoDatabase = true
                    useMessageDatabase = true
                    useSecretChats = false
                    apiId = apiId()
                    apiHash = apiHash()
                    systemLanguageCode = "en"
                    deviceModel = (Build.MANUFACTURER + " " + Build.MODEL).trim()
                    systemVersion = "Android " + Build.VERSION.RELEASE
                    applicationVersion = "Cloud " + BuildConfig.VERSION_NAME
                }
                client?.send(p) { r -> if (r is TdApi.Error) lastError = r.message }
            }
            is TdApi.AuthorizationStateReady -> {
                client?.send(TdApi.GetMe()) { r ->
                    if (r is TdApi.User) me = listOf(r.firstName, r.lastName).filter { it.isNotBlank() }.joinToString(" ") +
                        if (r.phoneNumber.isNotBlank()) " (+${r.phoneNumber})" else ""
                }
            }
            is TdApi.AuthorizationStateClosed -> closed()
            else -> {}
        }
    }

    suspend fun <T : TdApi.Object> send(f: TdApi.Function<T>): T {
        val c = client ?: throw TgError(0, "Telegram is not connected")
        return suspendCancellableCoroutine { cont ->
            c.send(f) { r ->
                if (r is TdApi.Error) cont.resumeWithException(TgError(r.code, r.message))
                else @Suppress("UNCHECKED_CAST") runCatching { cont.resume(r as T) }.onFailure { cont.resumeWithException(it) }
            }
        }
    }

    /** Calls Telegram again after its "too many requests, wait N seconds" answers and short network drops. */
    suspend fun <T : TdApi.Object> call(f: TdApi.Function<T>, tries: Int = 6): T {
        var n = 0
        while (true) {
            try { return send(f) } catch (e: TgError) {
                n++
                val wait = Regex("retry after (\\d+)", RegexOption.IGNORE_CASE).find(e.message ?: "")?.groupValues?.get(1)?.toLongOrNull()
                if (n >= tries || (e.code != 429 && e.code != 500 && e.code != 0)) throw e
                delay(((wait ?: (2L * n)) + 1) * 1000)
            }
        }
    }

    suspend fun awaitReady(ms: Long = 45_000): Boolean {
        start()
        return withTimeoutOrNull(ms) { while (!ready) { if (auth is TdApi.AuthorizationStateWaitPhoneNumber || auth is TdApi.AuthorizationStateWaitCode || auth is TdApi.AuthorizationStateWaitPassword) return@withTimeoutOrNull false; delay(250) }; true } ?: false
    }

    // ---- Login (done by the user on the app's own screens) ----
    suspend fun sendPhone(phone: String) = send(TdApi.SetAuthenticationPhoneNumber().apply {
        phoneNumber = phone.filter { it.isDigit() || it == '+' }
        settings = TdApi.PhoneNumberAuthenticationSettings().apply { authenticationTokens = arrayOf() }
    })
    suspend fun sendCode(code: String) = send(TdApi.CheckAuthenticationCode(code.trim()))
    suspend fun sendPassword(pw: String) = send(TdApi.CheckAuthenticationPassword(pw))
    suspend fun logOut() { runCatching { send(TdApi.LogOut()) } }

    // ---- The private channel ----
    /** Finds the user's "SYED Cloud Vault" channel, or makes it. Returns the chat id. */
    suspend fun findOrCreateChannel(): Long {
        val saved = Prefs.tgChatId
        if (saved != 0L && runCatching { call(TdApi.GetChat(saved)) }.isSuccess) return saved
        findChannel()?.let { Prefs.tgChatId = it; return it }
        val chat = call(TdApi.CreateNewSupergroupChat().apply {
            title = CHANNEL_TITLE; isForum = false; isChannel = true
            description = "Private storage for SYED Cloud. Everything here is encrypted. Please don't post or delete here."
            location = null; messageAutoDeleteTime = 0; forImport = false
        })
        Prefs.tgChatId = chat.id
        return chat.id
    }

    suspend fun findChannel(): Long? {
        // Load the chat list until Telegram says there are no more chats.
        for (i in 0 until 20) {
            try { call(TdApi.LoadChats(TdApi.ChatListMain(), 200)) } catch (e: TgError) { if (e.code == 404) break else throw e }
        }
        val ids = call(TdApi.GetChats(TdApi.ChatListMain(), 2000)).chatIds
        for (id in ids) {
            val c = runCatching { call(TdApi.GetChat(id)) }.getOrNull() ?: continue
            val t = c.type as? TdApi.ChatTypeSupergroup ?: continue
            if (!t.isChannel || c.title != CHANNEL_TITLE) continue
            val sg = runCatching { call(TdApi.GetSupergroup(t.supergroupId)) }.getOrNull() ?: continue
            if (sg.status is TdApi.ChatMemberStatusCreator) return id
        }
        return null
    }

    /** Sends a file to the channel and waits until Telegram has it all. Returns the final message. */
    suspend fun sendFile(chatId: Long, file: File, progress: (Long) -> Unit): TdApi.Message {
        val m = call(TdApi.SendMessage().apply {
            this.chatId = chatId
            inputMessageContent = TdApi.InputMessageDocument().apply {
                document = TdApi.InputDocument().apply {
                    document = TdApi.InputFileLocal(file.absolutePath); disableContentTypeDetection = true
                }
            }
            options = TdApi.MessageSendOptions().apply { disableNotification = true }
        }, 3)
        val fileId = (m.content as? TdApi.MessageDocument)?.document?.document?.id
        if (fileId != null) fileWaiters[fileId] = { f -> progress(f.remote.uploadedSize) }
        val w = CompletableDeferred<Result<TdApi.Message>>()
        earlySent.remove(m.id)?.let { w.complete(it) } ?: run { sendWaiters[m.id] = w }
        // A message already sent (no sending state) needs no wait.
        if (m.sendingState == null) { sendWaiters.remove(m.id); w.complete(Result.success(m)) }
        try {
            return w.await().getOrThrow()
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Stop the upload: deleting the waiting message cancels it.
            runCatching { send(TdApi.DeleteMessages(chatId, longArrayOf(m.id), true)) }
            throw e
        } finally {
            sendWaiters.remove(m.id)
            if (fileId != null) fileWaiters.remove(fileId)
        }
    }

    /** Downloads the document of a channel message and copies it to [dest]. Frees Telegram's own copy after. */
    suspend fun getFile(chatId: Long, msgId: Long, dest: File, progress: (Long) -> Unit) {
        val msg = call(TdApi.GetMessage(chatId, msgId))
        val doc = (msg.content as? TdApi.MessageDocument)?.document?.document ?: throw TgError(404, "This piece is missing from the channel")
        val done = CompletableDeferred<TdApi.File>()
        fileWaiters[doc.id] = { f ->
            progress(f.local.downloadedSize)
            if (f.local.isDownloadingCompleted) done.complete(f)
            else if (!f.local.isDownloadingActive && f.local.downloadedSize < f.size && !done.isCompleted) {
                // Telegram stopped (network change). Ask again; it carries on from where it was.
                client?.send(TdApi.DownloadFile(doc.id, 16, 0, 0, false)) {}
            }
        }
        try {
            val start = call(TdApi.DownloadFile(doc.id, 16, 0, 0, false))
            val f = if (start.local.isDownloadingCompleted) start else done.await()
            val src = File(f.local.path)
            src.inputStream().use { i -> dest.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { send(TdApi.CancelDownloadFile(doc.id, false)) }
            throw e
        } finally {
            fileWaiters.remove(doc.id)
            runCatching { send(TdApi.DeleteFile(doc.id)) }
        }
    }

    suspend fun deleteMessages(chatId: Long, ids: List<Long>) {
        if (ids.isEmpty()) return
        call(TdApi.DeleteMessages(chatId, ids.toLongArray(), true))
    }

    suspend fun pin(chatId: Long, msgId: Long) = call(TdApi.PinChatMessage(chatId, msgId, true, false))

    suspend fun pinnedDocument(chatId: Long): TdApi.Message? =
        runCatching { call(TdApi.GetChatPinnedMessage(chatId)) }.getOrNull()?.takeIf { it.content is TdApi.MessageDocument }

    /** Frees space used by Telegram's own file cache on the phone. */
    suspend fun clearCache() { runCatching { call(TdApi.OptimizeStorage().apply { size = 0; ttl = 0; count = 0; immunityDelay = 0; fileTypes = arrayOf(); chatIds = longArrayOf(); excludeChatIds = longArrayOf(); returnDeletedFileStatistics = false; chatLimit = 0 }) } }
}

/** The Telegram channel as a piece store. ref = message id. */
class TgStore(private val chatId: Long) : PartStore, IndexHome {
    override val id = "tg"
    override val label = "Telegram"

    override suspend fun put(file: File, name: String, mime: String, progress: (Long) -> Unit): String {
        // Telegram shows the file's own name, so the temp file gets the random piece name first.
        val box = File(file.parentFile, "s_" + Node.newId()).apply { mkdirs() }
        val named = File(box, name.replace('/', '_'))
        if (!file.renameTo(named)) file.copyTo(named, true)
        try {
            val m = Tg.sendFile(chatId, named, progress)
            return m.id.toString()
        } finally { named.delete(); box.delete() }
    }

    override suspend fun get(ref: String, size: Long, dest: File, progress: (Long) -> Unit) =
        Tg.getFile(chatId, ref.toLong(), dest, progress)

    override suspend fun delete(refs: List<String>) = Tg.deleteMessages(chatId, refs.mapNotNull { it.toLongOrNull() })

    override suspend fun freeBytes() = Long.MAX_VALUE

    override suspend fun saveIndex(bytes: ByteArray, dir: File) {
        val f = File(dir, "index.syc").apply { writeBytes(bytes) }
        val old = Prefs.tgIndexMsg
        val m = try { Tg.sendFile(chatId, f) {} } finally { f.delete() }
        runCatching { Tg.pin(chatId, m.id) }
        Prefs.tgIndexMsg = m.id
        if (old != 0L && old != m.id) runCatching { Tg.deleteMessages(chatId, listOf(old)) }
    }

    override suspend fun loadIndex(dir: File): ByteArray? {
        val m = Tg.pinnedDocument(chatId) ?: return null
        val name = (m.content as TdApi.MessageDocument).document.fileName
        if (!name.endsWith(".syc")) return null
        val f = File(dir, "index-in.syc")
        try { Tg.getFile(chatId, m.id, f) {}; Prefs.tgIndexMsg = m.id; return f.readBytes() } finally { f.delete() }
    }
}

/** Where a section keeps its encrypted index in the cloud. */
interface IndexHome {
    suspend fun saveIndex(bytes: ByteArray, dir: File)
    suspend fun loadIndex(dir: File): ByteArray?
}
