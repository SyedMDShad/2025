package bd.shad.launcher

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Telephony
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class AppInfo(
    val key: String,
    val component: ComponentName,
    val user: UserHandle,
    val userSerial: Long,
    val label: String,
    val category: String,
    val installTime: Long,
    val canUninstall: Boolean,
    val isWork: Boolean
) { val pkg: String get() = component.packageName }

/** Reads every app that can be opened (main profile and work profile) and keeps the list fresh. */
class AppRepo(private val ctx: Context) {
    private val la = ctx.getSystemService(LauncherApps::class.java)
    private val um = ctx.getSystemService(UserManager::class.java)
    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    val infos = ConcurrentHashMap<String, LauncherActivityInfo>()

    var apps by mutableStateOf<List<AppInfo>>(emptyList()); private set
    var byKey by mutableStateOf<Map<String, AppInfo>>(emptyMap()); private set
    var loaded by mutableStateOf(false); private set
    /** Bumped when an app changes (update), so its icon is drawn again. */
    var version by mutableIntStateOf(0); private set

    var onAppsAdded: ((List<String>) -> Unit)? = null
    var onAppsRemoved: ((Set<String>) -> Unit)? = null
    var onFirstLoad: (() -> Unit)? = null

    fun serialOf(user: UserHandle): Long = um.getSerialNumberForUser(user)
    fun userOf(serial: Long): UserHandle? = um.getUserForSerialNumber(serial)
    fun keyOf(c: ComponentName, user: UserHandle) = c.flattenToString() + "#" + serialOf(user)

    fun start() {
        reload(added = null)
        la.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { reload(removedPkg = packageName to user) }
            override fun onPackageAdded(packageName: String, user: UserHandle) { reload(added = packageName to user) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { reload(changed = true) }
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) { reload(changed = true) }
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) { reload() }
            override fun onPackagesSuspended(packageNames: Array<out String>?, user: UserHandle?) { reload() }
            override fun onPackagesUnsuspended(packageNames: Array<out String>?, user: UserHandle?) { reload() }
        }, main)
    }

    fun reload(added: Pair<String, UserHandle>? = null, removedPkg: Pair<String, UserHandle>? = null, changed: Boolean = false) {
        pool.execute {
            val list = mutableListOf<AppInfo>()
            val newInfos = HashMap<String, LauncherActivityInfo>()
            val me = android.os.Process.myUserHandle()
            for (user in runCatching { la.profiles }.getOrDefault(listOf(me))) {
                val acts = runCatching { la.getActivityList(null, user) }.getOrDefault(emptyList())
                val serial = serialOf(user)
                for (a in acts) {
                    val key = a.componentName.flattenToString() + "#" + serial
                    newInfos[key] = a
                    val ai = a.applicationInfo
                    val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = runCatching { a.label.toString() }.getOrDefault(a.componentName.packageName).trim().ifBlank { a.componentName.packageName }
                    list += AppInfo(
                        key = key, component = a.componentName, user = user, userSerial = serial, label = label,
                        category = Categories.of(a.componentName.packageName, label, ai),
                        installTime = runCatching { a.firstInstallTime }.getOrDefault(0L),
                        canUninstall = !system && user == me, isWork = user != me
                    )
                }
            }
            list.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
            main.post {
                val before = byKey.keys
                infos.clear(); infos.putAll(newInfos)
                apps = list
                byKey = list.associateBy { it.key }
                if (changed || added != null) version++
                val first = !loaded
                loaded = true
                if (first) onFirstLoad?.invoke()
                if (added != null && !first) {
                    val serial = serialOf(added.second)
                    val newKeys = list.filter { it.pkg == added.first && it.userSerial == serial && it.key !in before }.map { it.key }
                    if (newKeys.isNotEmpty()) onAppsAdded?.invoke(newKeys)
                }
                if (removedPkg != null) {
                    val serial = serialOf(removedPkg.second)
                    val gone = before.filter { it.startsWith(removedPkg.first + "/") && it.endsWith("#$serial") && it !in byKey }.toSet()
                    if (gone.isNotEmpty()) onAppsRemoved?.invoke(gone)
                }
            }
        }
    }

    fun launch(app: AppInfo, view: View?, bounds: Rect?) {
        try {
            val opts = if (view != null && bounds != null)
                ActivityOptions.makeScaleUpAnimation(view, bounds.left, bounds.top, bounds.width(), bounds.height()).toBundle() else null
            val screen = bounds?.let { b ->
                val loc = IntArray(2); view?.getLocationOnScreen(loc)
                Rect(b.left + loc[0], b.top + loc[1], b.right + loc[0], b.bottom + loc[1])
            }
            la.startMainActivity(app.component, app.user, screen, opts)
            L.prefs.countLaunch(app.key)
        } catch (e: Exception) {
            Log.w(TAG, "launch failed ${app.key}", e)
            Toast.makeText(ctx, "Could not open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun appInfo(app: AppInfo) {
        runCatching { la.startAppDetailsActivity(app.component, app.user, null, null) }
    }

    fun uninstall(app: AppInfo) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(ctx, "Could not open the uninstall screen", Toast.LENGTH_SHORT).show() }
    }

    /** Quick actions an app offers (only available while SYED Launcher is the default Home app). */
    fun shortcuts(app: AppInfo): List<ShortcutInfo> = runCatching {
        if (!la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setPackage(app.pkg).setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        (la.getShortcuts(q, app.user) ?: emptyList()).filter { it.isEnabled }.sortedBy { it.rank }.take(4)
    }.getOrDefault(emptyList())

    fun shortcutIcon(s: ShortcutInfo) = runCatching { la.getShortcutIconDrawable(s, ctx.resources.displayMetrics.densityDpi) }.getOrNull()

    fun startShortcut(s: ShortcutInfo) {
        runCatching { la.startShortcut(s, null, null) }.onFailure { Toast.makeText(ctx, "Could not open that shortcut", Toast.LENGTH_SHORT).show() }
    }

    /** Finds the launcher entry for the app that handles an intent (dialer, messages, browser, camera...). */
    fun keyForIntent(i: Intent): String? {
        val pm = ctx.packageManager
        val r = runCatching { pm.resolveActivity(i, 0) }.getOrNull() ?: return null
        val pkg = r.activityInfo?.packageName ?: return null
        if (pkg == "android") return null
        val serial = serialOf(android.os.Process.myUserHandle())
        return apps.firstOrNull { it.pkg == pkg && it.userSerial == serial }?.key
    }

    fun defaultDock(): List<String> {
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        )
        val out = intents.mapNotNull { keyForIntent(it) }.toMutableList()
        if (out.size < 4) Telephony.Sms.getDefaultSmsPackage(ctx)?.let { p ->
            apps.firstOrNull { it.pkg == p }?.key?.let { if (it !in out) out.add(1.coerceAtMost(out.size), it) }
        }
        return out.distinct()
    }

    fun clockKey(): String? = keyForIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS))

}

/** App Library groups. Android's own category first, then known names, then "Other". */
object Categories {
    val order = listOf(
        "SYED Apps", "Social", "Islamic", "Finance", "Entertainment", "Photo & Video", "Productivity",
        "Utilities", "Travel", "Shopping", "Health", "Education", "Games", "Information & Reading", "Other"
    )

    private val rules: List<Pair<String, List<String>>> = listOf(
        "Social" to listOf("whatsapp", "facebook", "messenger", "orca", "telegram", "imo", "instagram", "twitter", "tiktok", "musically",
            "snapchat", "discord", "viber", "signal", "threads", "linkedin", "reddit", "skype", "zoom", "botim", "wechat", "sms", "messaging", "mms", "dialer", "contacts", "phone"),
        "Islamic" to listOf("quran", "muslim", "salah", "salat", "prayer", "hadith", "athan", "azan", "qibla", "islam", "dua", "tasbih", "namaz", "hijri"),
        "Finance" to listOf("bkash", "nagad", "rocket", "bank", "binance", "paypal", "wallet", "upay", "pay", "finance", "money", "crypto", "brac", "cityb", "islamibank", "dbbl", "payoneer", "exchange"),
        "Entertainment" to listOf("youtube", "netflix", "spotify", "music", "hoichoi", "chorki", "bioscope", "toffee", "prime", "disney", "hotstar", "radio", "podcast", "player", "vlc", "mxtech"),
        "Photo & Video" to listOf("camera", "gallery", "photo", "capcut", "canva", "lightroom", "snapseed", "inshot", "picsart", "editor", "video", "vsco", "remini"),
        "Productivity" to listOf("gmail", "mail", "docs", "sheets", "slides", "drive", "office", "word", "excel", "notes", "keep", "calendar", "todo", "notion", "evernote", "pdf", "scanner", "claude", "chatgpt", "gemini", "copilot", "github", "teams", "slack", "outlook", "dropbox", "onedrive"),
        "Utilities" to listOf("calculator", "clock", "settings", "files", "myfiles", "filemanager", "vpn", "surfshark", "weather", "compass", "flashlight", "recorder", "voice", "chrome", "browser", "sbrowser", "firefox", "opera", "brave", "edge", "store", "vending", "galaxy", "samsung", "android", "google", "smartthings", "tuya", "smartlife", "backup", "cleaner", "battery", "keyboard", "honeyboard"),
        "Travel" to listOf("maps", "uber", "pathao", "obhai", "shohoz", "railway", "bus", "flight", "airline", "travel", "booking", "trip", "waze", "earth"),
        "Shopping" to listOf("daraz", "amazon", "aliexpress", "shop", "chaldal", "foodpanda", "food", "store", "market", "ebay", "temu", "rokomari", "othoba"),
        "Health" to listOf("health", "fit", "medic", "doctor", "pharma", "step", "sleep", "workout", "covid"),
        "Education" to listOf("learn", "school", "course", "duolingo", "classroom", "dictionary", "translate", "edu", "academy", "khan", "study", "quiz"),
        "Information & Reading" to listOf("news", "prothomalo", "kindle", "book", "read", "wiki", "medium", "feed")
    )

    fun of(pkg: String, label: String, ai: ApplicationInfo?): String {
        if (pkg.startsWith("bd.shad.")) return "SYED Apps"
        val text = (pkg + " " + label).lowercase()
        // Islamic and Finance names are specific; check them before Android's own (often generic) category.
        for (c in listOf("Islamic", "Finance")) if (rules.first { it.first == c }.second.any { text.contains(it) }) return c
        when (ai?.category) {
            ApplicationInfo.CATEGORY_GAME -> return "Games"
            ApplicationInfo.CATEGORY_SOCIAL -> return "Social"
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> return "Entertainment"
            ApplicationInfo.CATEGORY_IMAGE -> return "Photo & Video"
            ApplicationInfo.CATEGORY_NEWS -> return "Information & Reading"
            ApplicationInfo.CATEGORY_MAPS -> return "Travel"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> return "Productivity"
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> return "Utilities"
        }
        for ((c, words) in rules) if (words.any { text.contains(it) }) return c
        if (ai != null && (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return "Games"
        return "Other"
    }
}
