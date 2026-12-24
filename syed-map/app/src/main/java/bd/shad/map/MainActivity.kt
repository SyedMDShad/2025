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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import bd.shad.map.route.LL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val upd = UpdateState()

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
        super.onCreate(savedInstanceState)
        val clear = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(clear, clear)
        if (savedInstanceState == null) shared(intent)
        setContent {
            val dark = wantDark()
            LaunchedEffect(dark) {
                val b = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(b, b)
            }
            Look(dark) { Root(dark) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shared(intent)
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
        Engine.resume()
        if (mayLocate()) {
            Locator.start(this, "map")
            Locator.compass(this, true)
        }
        Pack.resume(this)
    }

    override fun onPause() {
        super.onPause()
        Engine.pause()
        Locator.stop(this, "map")
        Locator.compass(this, false)
    }

    @Composable
    private fun Root(dark: Boolean) {
        var bar by remember { mutableIntStateOf(0) }
        val english = Store.labels == 0
        val version = Pack.changed
        LaunchedEffect(dark, english, version) {
            Ui.dark = dark
            Engine.show(dark, english, version)
            Ui.draw()
            Ui.marks()
            Locator.last?.let { Engine.setHere(LL(it.latitude, it.longitude), it.accuracy) }
        }
        LaunchedEffect(Unit) { if (Pack.have == 0) withContext(Dispatchers.IO) { Pack.refresh() } }
        LaunchedEffect(Pack.busy || Guide.on) {
            if ((Pack.busy || Guide.on) && Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) notes.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // The screen stays on while the way is shown
        LaunchedEffect(Guide.on) {
            if (Guide.on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val at = Locator.last
        LaunchedEffect(at, Engine.follow, Guide.on, Ui.waiting, Locator.away) {
            if (at == null) return@LaunchedEffect
            val p = LL(at.latitude, at.longitude)
            if (Ui.waiting != null) { if (!Locator.away) Ui.hereNow() }
            else if (Engine.follow) {
                if (Guide.on) {
                    val spot = Guide.spot
                    val on = if (spot != null && !spot.offRoute && spot.off < 40) spot.at else p
                    val course = if (at.hasBearing() && at.speed > 1.2f) at.bearing else -Engine.bearing
                    val walk = Guide.route?.travel == bd.shad.map.route.Travel.WALK
                    Engine.drive(on, course, if (walk) 18.0 else if (at.speed > 17) 16.2 else 17.2, if (walk) 20f else 45f)
                } else Engine.goTo(p, null, 800)
            }
        }
        BackHandler(Ui.tab != Tab.MAP) { Ui.tab = Tab.MAP }

        Box(Modifier.fillMaxSize().background(C.page)) {
            // The map stays alive under the other pages, so it never has to load again
            AndroidView({ Engine.view(it) }, Modifier.fillMaxSize())
            if (Ui.tab == Tab.MAP) MapPage(bar) { askPosition() }
            when (Ui.tab) {
                Tab.RIDES -> RidesPage(bar)
                Tab.SAVED -> SavedPage(bar)
                Tab.MORE -> MorePage(bar, upd)
                else -> {}
            }
            if (Ui.tab != Tab.MAP || !Ui.trip && !Guide.on && Ui.picking == null) Tabs(Modifier.align(Alignment.BottomCenter).onSizeChanged { bar = it.height })
            AnimatedVisibility(Ui.search != null, enter = fadeIn(), exit = fadeOut()) { SearchPage { askPosition() } }
            RidePages()
            Ui.save?.let { SaveDialog(it) }
        }
    }

    @Composable
    private fun Tabs(modifier: Modifier) {
        Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp).padding(bottom = 10.dp, top = 6.dp)) {
            Row(Modifier.fillMaxWidth().floating(RoundedCornerShape(26.dp), 12.dp).padding(6.dp)) {
                One(Icons.Rounded.Map, "Map", Tab.MAP)
                One(Icons.Rounded.DirectionsBus, "Bus, train", Tab.RIDES)
                One(Icons.Rounded.Bookmark, "Saved", Tab.SAVED)
                One(Icons.Rounded.MoreHoriz, "More", Tab.MORE)
            }
        }
    }

    @Composable
    private fun RowScope.One(icon: ImageVector, label: String, t: Tab) {
        val on = Ui.tab == t
        Column(
            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(20.dp)).background(if (on) C.soft else Color.Transparent)
                .tap { Ui.tab = t }.semantics { role = Role.Tab; selected = on },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = if (on) C.main else C.dim, modifier = Modifier.size(23.dp))
            Text(label, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) C.onSoft else C.dim, maxLines = 1)
        }
    }
}
