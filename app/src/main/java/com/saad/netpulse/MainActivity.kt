package com.saad.netpulse

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val startTab = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UiState.load(this)
        startTab.intValue = intent?.getIntExtra("tab", 0) ?: 0
        Boot.schedule(this)
        Thread {
            try {
                val r = Backup.restoreIfEmpty(this)
                if (r.isNotEmpty()) Prefs.put(this, "restoreMsg", r)
                if (System.currentTimeMillis() - Prefs.l(this, "lastBackup", 0L) > 6 * 3600_000L) Backup.save(this)
            } catch (t: Throwable) {
            }
        }.start()
        if (Prefs.b(this, "svc", true)) Boot.startService(this)
        setContent { NetPulseTheme { App(startTab) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab.intValue = intent.getIntExtra("tab", 0)
    }
}

private data class Tab(val icon: ImageVector, val en: String, val bn: String)

@Composable
fun App(startTab: MutableIntState) {
    val tabs = listOf(
        Tab(Icons.Filled.DateRange, "Usage", "ব্যবহার"),
        Tab(Icons.Filled.Phone, "Network", "নেটওয়ার্ক"),
        Tab(Icons.Filled.Build, "Tools", "টুলস"),
        Tab(Icons.Filled.Settings, "Settings", "সেটিংস")
    )
    var tab by remember { mutableIntStateOf(startTab.intValue) }
    LaunchedEffect(startTab.intValue) { tab = startTab.intValue }
    AppBackground {
    Scaffold(containerColor = Color.Transparent, bottomBar = {
        NavigationBar(containerColor = if (UiState.style == "glass") MaterialTheme.colorScheme.surface.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { i, t ->
                NavigationBarItem(
                    selected = tab == i, onClick = { tab = i },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = { Text(L.t(t.en, t.bn), fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> UsageScreen()
                1 -> NetworkScreen()
                2 -> ToolsScreen()
                else -> SettingsScreen()
            }
        }
    }
    }
}
