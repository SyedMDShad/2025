package bd.shad.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import bd.shad.map.route.LL
import bd.shad.map.tools.MainBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The window of four tabs: Map, Bus and train, Tools, More. Steps are a window of the other process with the same bar below (tools/MainBar.kt). */
class MapActivity : ComponentActivity() {
    private val place = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) positionOn()
        else if (Ui.waiting != null) {
            Ui.waiting = null
            android.widget.Toast.makeText(this, "Allow Location for BD Map in the phone's settings to see your position", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    private val notes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    private fun mayLocate() = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun positionOn() {
        Locator.start(this, "map")
        Locator.compass(this, true)
        if (Locator.off) runCatching { startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
    }

    /** Asked for by a button. Ui.waiting says what happens when the position comes. */
    private fun askPosition() {
        if (mayLocate()) positionOn()
        else place.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        com.shad.syed.core.Soft.begin(this)
        Store.lookAgain()
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) came(intent)
        setContent {
            val look = wantLook(); val dark = look.dark
            LaunchedEffect(dark) {
                val b = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(b, b)
                if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(if (dark) R.style.Theme_SyedMap else R.style.Theme_SyedMap_Light)
            }
            Look(look) { Root(look) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        came(intent)
    }

    /** a tab touched under Steps, or a place that another app sent */
    private fun came(i: Intent?) {
        if (i?.hasExtra("tab") == true) Ui.tab = tabOf(i.getIntExtra("tab", MainBar.MAP))
        if (i?.hasExtra("update") == true) { i.removeExtra("update"); Updater.fromSteps(this) }
        shared(i)
    }

    /** "geo:" links that other apps send, such as a place shared in a chat. */
    private fun shared(i: Intent?) {
        val data = i?.data ?: return
        if (data.scheme != "geo") return
        val s = java.net.URLDecoder.decode(data.schemeSpecificPart ?: return, "UTF-8")
        val m = Regex("q=(-?[0-9.]+),\\s*(-?[0-9.]+)(?:\\((.*)\\))?").find(s) ?: Regex("^(-?[0-9.]+),(-?[0-9.]+)").find(s)
        val lat = m?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val lon = m?.groupValues?.get(2)?.toDoubleOrNull() ?: 0.0
        if ((lat != 0.0 || lon != 0.0) && !Locator.onMap(lat, lon)) {
            android.widget.Toast.makeText(this, "That place is outside Bangladesh. This map has only Bangladesh.", android.widget.Toast.LENGTH_LONG).show()
        } else if (lat != 0.0 || lon != 0.0) {
            val name = m!!.groupValues.getOrNull(3).orEmpty().ifBlank { "Shared place" }
            window.decorView.post { Ui.open(Spotted(name, "", 199, LL(lat, lon), "%.5f, %.5f".format(java.util.Locale.US, lat, lon))) }
        } else Regex("q=([^&]+)").find(s)?.let {
            Ui.openSearch("")
            Ui.type(it.groupValues[1])
        }
    }

    override fun onResume() {
        super.onResume()
        Store.lookAgain()
        Engine.resume()
        if (mayLocate()) {
            Locator.start(this, "map")
            Locator.compass(this, Ui.tab == Tab.MAP || Guide.on)
        }
        Pack.resume(this)
        Updater.quiet()
    }

    override fun onPause() {
        super.onPause()
        Engine.pause()
        Locator.stop(this, "map")
        Locator.compass(this, false)
    }

    /** Hands a position to the map; on a trip it is put on the road of the trip. */
    private fun fix(l: android.location.Location) {
        val p = LL(l.latitude, l.longitude)
        bd.shad.map.tools.Visits.seen(applicationContext, p)
        val spot = if (Guide.on) Guide.spot else null
        val on = if (spot != null && !spot.offRoute && spot.off < 40) spot.at else p
        val speed = if (l.hasSpeed()) l.speed else 0f
        val own = if (l.hasBearing() && speed > 1.2f) l.bearing else null
        // On the road of the trip the map turns with the road, unless he drives the other way
        val road = if (spot != null && on == spot.at && speed > 1.2f) Guide.way()?.takeIf { own == null || bd.shad.map.route.sameWay(own.toDouble(), it, 100.0) }?.toFloat() else null
        // Standing at a light in a car, the arrow stays as it was
        Locator.way = road ?: Locator.way?.takeIf { on != p && speed <= 1.2f && Guide.route?.travel != bd.shad.map.route.Travel.WALK }
        Engine.fix(on, if (l.hasAccuracy()) l.accuracy else 0f, speed, road ?: own)
    }

    /** Its own small part of the screen, so a new position doesn't draw all pages again. */
    @Composable
    private fun Follow() {
        val at = Locator.last
        LaunchedEffect(Engine.follow, Ui.tab) { Locator.often(applicationContext, Engine.follow && Ui.tab == Tab.MAP) }
        LaunchedEffect(Guide.on, Guide.route?.travel) { Engine.guide(Guide.on, Guide.route?.travel == bd.shad.map.route.Travel.WALK) }
        LaunchedEffect(at, Guide.on, Ui.waiting, Locator.away) {
            if (at == null) return@LaunchedEffect
            fix(at)
            if (Ui.waiting != null && !Locator.away) Ui.hereNow()
        }
    }

    @Composable
    private fun Root(look: com.shad.syed.core.Look) {
        val dark = look.dark
        var bar by remember { mutableIntStateOf(0) }
        val english = Store.labels == 0
        val version = Pack.changed
        LaunchedEffect(look, english, version, Store.mapColors, Store.rivers) {
            Ui.dark = MapTheme.dark(Store.mapColors, dark)
            Engine.show(dark, Store.mapColors, Store.rivers, english, version)
            Ui.draw()
            Ui.marks()
            Locator.last?.let { fix(it) }
        }
        LaunchedEffect(Unit) { if (Pack.have == 0) withContext(Dispatchers.IO) { Pack.refresh() } }
        LaunchedEffect(Pack.busy || Guide.on) {
            if ((Pack.busy || Guide.on) && Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) notes.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // The screen stays on while the way is shown
        LaunchedEffect(Guide.on) {
            if (Guide.on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        Follow()
        // Under another page the map is not seen: no compass for it, and the position less often
        LaunchedEffect(Ui.tab, Guide.on) {
            if (mayLocate() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) Locator.compass(applicationContext, Ui.tab == Tab.MAP || Guide.on)
        }
        // Steps are the first page: every other tab goes back to them
        BackHandler { if (Ui.tab == Tab.SAVED) Ui.tab = Tab.MORE else MainBar.go(this, MainBar.STEPS) }

        Box(Modifier.fillMaxSize().background(C.page)) {
            // The map stays alive under the other pages, so it never has to load again
            AndroidView({ Engine.view(it) }, Modifier.fillMaxSize())
            if (Ui.tab == Tab.MAP) MapPage((bar - (14 * resources.displayMetrics.density).toInt()).coerceAtLeast(0)) { askPosition() }
            when (Ui.tab) {
                Tab.RIDES -> RidesPage(bar)
                Tab.TOOLS -> ToolsPage(bar)
                Tab.SAVED -> SavedPage(bar)
                Tab.MORE -> MorePage(bar)
                else -> {}
            }
            if (Ui.tab != Tab.MAP || !Ui.trip && !Guide.on && Ui.picking == null && Ui.sheet.isEmpty()) Tabs(look, Modifier.align(Alignment.BottomCenter).onSizeChanged { bar = it.height })
            AnimatedVisibility(Ui.search != null, enter = fadeIn(), exit = fadeOut()) { SearchPage { askPosition() } }
            RidePages()
            Ui.save?.let { SaveDialog(it) }
        }
    }

    /** the five tabs, the same view that lies under Steps */
    @Composable
    private fun Tabs(look: com.shad.syed.core.Look, modifier: Modifier) {
        val under = WindowInsets.navigationBars.getBottom(LocalDensity.current)
        val at = when (Ui.tab) { Tab.MAP -> MainBar.MAP; Tab.RIDES -> MainBar.RIDES; Tab.TOOLS -> MainBar.TOOLS; else -> MainBar.MORE }
        AndroidView({ MainBar(it).apply { pick = { i -> if (i == MainBar.STEPS) MainBar.go(this@MapActivity, i) else Ui.tab = tabOf(i) } } }, modifier.fillMaxWidth()) {
            it.under(under); it.set(at, at == MainBar.MAP, Updater.newRelease != null); look.id
        }
    }

    private fun tabOf(i: Int) = when (i) { MainBar.RIDES -> Tab.RIDES; MainBar.TOOLS -> Tab.TOOLS; MainBar.MORE -> Tab.MORE; else -> Tab.MAP }
}

/** Takes a "geo:" link from another app to the one window of the map. Started in the other app's place, the map would be there twice. */
class GeoActivity : android.app.Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        startActivity(Intent(this, MapActivity::class.java).setData(intent?.data).putExtra("tab", MainBar.MAP)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        finish()
    }
}
