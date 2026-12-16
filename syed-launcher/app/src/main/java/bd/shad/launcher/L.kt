package bd.shad.launcher

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.concurrent.Executors

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        L.init(this)
    }
}

/** The launcher's shared state: settings, apps, icons, widgets and the Home Screen layout. */
object L {
    lateinit var ctx: Context; private set
    lateinit var prefs: Prefs; private set
    lateinit var apps: AppRepo; private set
    lateinit var icons: IconEngine; private set
    lateinit var store: LayoutStore; private set
    lateinit var widgetHost: WidgetHost; private set
    private val saver = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** null until the first app list is read (and, on first run, the starting layout is made). */
    var layout by mutableStateOf<HomeLayout?>(null); private set
    private var inited = false

    fun init(c: Context) {
        if (inited) return
        inited = true
        ctx = c.applicationContext
        prefs = Prefs(ctx)
        store = LayoutStore(ctx)
        icons = IconEngine(ctx)
        widgetHost = WidgetHost(ctx)
        apps = AppRepo(ctx)
        val saved = store.load()
        apps.onFirstLoad = {
            val l = saved ?: DefaultLayout.make(ctx)
            layout = l
            if (saved == null) save()
            cleanupWidgetIds()
            store.dailySnapshot(l, prefs)
        }
        apps.onAppsAdded = { keys ->
            if (prefs.addNewApps) update { l ->
                var out = l
                keys.filter { it !in out.appsOnHome() }.forEach { k -> out = Ops.addApp(out, k, prefs.cols, prefs.rows, (out.pages.size - 1)) }
                out
            }
        }
        apps.onAppsRemoved = { gone -> update { Ops.purgeApps(it, gone) } }
        apps.start()
    }

    fun update(f: (HomeLayout) -> HomeLayout) {
        val cur = layout ?: return
        val next = runCatching { f(cur) }.onFailure { Log.e(TAG, "layout change failed", it) }.getOrNull() ?: return
        if (next == cur) return
        layout = next
        save()
    }

    fun replaceLayout(l: HomeLayout) { layout = l; save() }

    private fun save() {
        val l = layout ?: return
        saver.execute { store.save(l) }
        main.removeCallbacks(snapshotTask); main.postDelayed(snapshotTask, 5000)
    }

    private val snapshotTask = Runnable { layout?.let { l -> saver.execute { store.dailySnapshot(l, prefs) } } }

    /** Widget ids that no item uses any more are given back to Android. */
    fun cleanupWidgetIds(keep: Set<Int> = emptySet()) {
        val l = layout ?: return
        val used = l.allItems().filterIsInstance<WidgetItem>().map { it.widgetId }.toSet() + keep
        runCatching { widgetHost.appWidgetIds.filter { it !in used }.forEach { widgetHost.deleteAppWidgetId(it) } }
    }

    /** Restores a backup made with Settings > Backup (or a daily copy). */
    fun restore(o: JSONObject): Boolean = runCatching {
        val lj = o.optJSONObject("layout") ?: o
        var l = LayoutJson.fromJson(lj)
        o.optJSONObject("settings")?.let { prefs.fromJson(it) }
        // A widget id only means something on the phone that made it; keep it only if it still shows the same widget.
        val m = WidgetTools.manager(ctx)
        l = l.copy(
            pages = l.pages.map { p ->
                p.copy(items = p.items.map { pl ->
                    val i = pl.item
                    if (i is WidgetItem && i.widgetId >= 0) {
                        val now = runCatching { m.getAppWidgetInfo(i.widgetId) }.getOrNull()
                        val same = now != null && now.provider.flattenToString() == i.provider && widgetHost.appWidgetIds.contains(i.widgetId)
                        if (same) pl else pl.copy(item = i.copy(widgetId = -1))
                    } else pl
                })
            }
        )
        layout = Ops.reflow(l, prefs.cols, prefs.rows)
        save()
        cleanupWidgetIds()
        icons.invalidate()
        true
    }.onFailure { Log.e(TAG, "restore failed", it) }.getOrDefault(false)
}

/** The first Home Screen: SYED clock, everyday apps, a SYED Apps folder; page 2 has the rest in folders. */
object DefaultLayout {
    private val favourites = listOf(
        "com.whatsapp", "com.facebook.katana", "com.facebook.orca", "com.google.android.youtube", "com.bKash.customerapp",
        "com.konasl.nagad", "com.google.android.gm", "com.google.android.apps.maps", "com.sec.android.gallery3d",
        "com.google.android.apps.photos", "com.sec.android.app.clockpackage", "com.google.android.deskclock",
        "com.samsung.android.calendar", "com.google.android.calendar", "com.android.settings", "com.android.vending",
        "com.instagram.android", "org.telegram.messenger", "com.imo.android.imoim", "com.binance.dev",
        "com.anthropic.claude", "com.sec.android.app.myfiles", "com.google.android.apps.nbu.files", "com.sec.android.app.popupcalculator",
        "com.google.android.calculator", "com.google.android.apps.docs", "com.surfshark.vpnclient.android"
    )

    fun make(ctx: Context): HomeLayout {
        val cols = L.prefs.cols; val rows = L.prefs.rows
        val all = L.apps.apps
        val me = L.apps.serialOf(android.os.Process.myUserHandle())
        val dock = L.apps.defaultDock().take(L.prefs.dockSize)
        val used = dock.toMutableSet()

        val p1 = mutableListOf<Placed>()
        p1 += Placed(ClockItem(newId()), Cell(0, 0, cols.coerceAtMost(4), 2))
        var x = 0; var y = 2
        fun put(i: Item): Boolean {
            if (y >= rows) return false
            p1 += Placed(i, Cell(x, y)); x++; if (x >= cols) { x = 0; y++ }
            return true
        }
        val syed = all.filter { it.pkg.startsWith("bd.shad.") && it.userSerial == me && it.key !in used }.map { it.key }
        if (syed.size >= 2) { put(FolderItem(newId(), "SYED Apps", syed)); used += syed }
        for (pkg in favourites) {
            val a = all.firstOrNull { it.pkg == pkg && it.userSerial == me && it.key !in used } ?: continue
            if (!put(AppItem(newId(), a.key))) break
            used += a.key
        }
        if (syed.size == 1) { if (put(AppItem(newId(), syed[0]))) used += syed[0] }

        // Page 2: everything else, tidied into folders by kind (the App Library has them too).
        val rest = all.filter { it.key !in used }.groupBy { it.category }
        val p2 = mutableListOf<Placed>()
        var i = 0
        for (cat in Categories.order) {
            val list = rest[cat]?.map { it.key } ?: continue
            if (i >= cols * rows) break
            val item: Item = if (list.size == 1) AppItem(newId(), list[0]) else FolderItem(newId(), cat, list)
            p2 += Placed(item, Cell(i % cols, i / cols)); i++
        }
        val pages = mutableListOf(Page(newId(), p1))
        if (p2.isNotEmpty()) pages += Page(newId(), p2)
        Log.i(TAG, "default layout: ${p1.size} items on page 1, ${p2.size} on page 2, dock ${dock.size}")
        return HomeLayout(pages, dock.map { AppItem(newId(), it) })
    }
}
