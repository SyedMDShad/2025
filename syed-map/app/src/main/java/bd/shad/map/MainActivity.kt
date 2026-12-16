package bd.shad.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var tab by mutableIntStateOf(0)
    private val upd = UpdateState()

    private val locPerm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) Locator.start(this)
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun hasLoc() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun askLocation() {
        if (hasLoc()) Locator.start(this)
        else locPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        handleIntent(intent)
        setContent {
            val dark = resolveDark(Store.themeMode)
            MapTheme(dark) { Root(dark) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Opens "geo:" links from other apps (for example a shared location). */
    private fun handleIntent(i: Intent?) {
        val data = i?.data ?: return
        if (data.scheme != "geo") return
        val ssp = data.schemeSpecificPart ?: return
        val q = Regex("q=([-0-9.]+),([-0-9.]+)").find(ssp)
        val m = q ?: Regex("^([-0-9.]+),([-0-9.]+)").find(ssp) ?: return
        val lat = m.groupValues[1].toDoubleOrNull() ?: return
        val lon = m.groupValues[2].toDoubleOrNull() ?: return
        if (lat == 0.0 && lon == 0.0) return
        tab = 0
        MapUi.clearRoute()
        MapUi.selected = Place("Shared place", "", "%.5f, %.5f".format(lat, lon), lat, lon)
        window.decorView.post { MapEngine.goTo(lat, lon, 16) }
    }

    override fun onResume() {
        super.onResume()
        if (hasLoc()) Locator.start(this)
    }

    override fun onPause() {
        super.onPause()
        Locator.stop()
    }

    @Composable
    private fun Root(dark: Boolean) {
        var barH by remember { mutableIntStateOf(0) }
        val labels = Store.labels
        val dv = Packs.dataVersion
        LaunchedEffect(dark, labels, dv) {
            if (dv > 0) Router.clear()
            MapEngine.rebuild(dark, labels, dv)
            MapUi.syncOverlay(kindColors)
        }
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) { if (Packs.regions.isEmpty()) Packs.refresh() }
        }
        LaunchedEffect(Packs.states.size) { if (Packs.states.isNotEmpty()) askNotifications() }
        BackHandler(tab != 0 || MapUi.selected != null || MapUi.routeTo != null || MapUi.measuring) {
            when {
                tab != 0 -> tab = 0
                MapUi.measuring -> { MapUi.measuring = false; MapUi.measure = emptyList() }
                MapUi.routeTo != null -> MapUi.clearRoute()
                else -> MapUi.selected = null
            }
            MapUi.syncOverlay(kindColors)
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // the map stays alive under the other tabs, so it never reloads
            AndroidView(factory = { MapEngine.view(it) }, modifier = Modifier.fillMaxSize())
            if (tab == 0) MapScreen(barH, goMaps = { tab = 2 }, needLocation = { askLocation() })
            AnimatedVisibility(tab != 0, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize()) {
                    SeaBackground()
                    when (tab) {
                        1 -> SavedScreen(barH) { p -> tab = 0; MapUi.clearRoute(); MapUi.select(p) }
                        2 -> MapsScreen(barH)
                        3 -> SettingsScreen(barH, upd)
                    }
                }
            }
            if (!MapUi.searchOpen) TabBar(Modifier.align(Alignment.BottomCenter).onSizeChanged { barH = it.height })
        }
    }

    @Composable
    private fun TabBar(modifier: Modifier) {
        Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 10.dp)) {
            FloatPanel(shape = RoundedCornerShape(30.dp), padding = 6.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TabItem(Icons.Rounded.Map, "Map", 0)
                    TabItem(Icons.Rounded.Bookmark, "Saved", 1)
                    TabItem(Icons.Rounded.CloudDownload, "Maps", 2)
                    TabItem(Icons.Rounded.Settings, "Settings", 3)
                }
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.RowScope.TabItem(icon: ImageVector, label: String, i: Int) {
        val sel = tab == i
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                .background(if (sel) Lagoon.copy(alpha = if (isDark()) 0.20f else 0.14f) else Color.Transparent)
                .clickable(remember { MutableInteractionSource() }, null) { tab = i }
                .semantics(mergeDescendants = true) { role = Role.Tab; selected = sel; contentDescription = "$label tab" }
                .padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = if (sel) Lagoon else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            Text(label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                color = if (sel) (if (isDark()) LagoonLight else DeepTeal) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
