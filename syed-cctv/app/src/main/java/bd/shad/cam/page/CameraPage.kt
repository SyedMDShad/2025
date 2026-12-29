package bd.shad.cam

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*

@Composable
fun CameraScreen(act: MainActivity, onModeSettings: (Mode) -> Unit) {
    val running by Live.running.collectAsState()
    val starting by Live.starting.collectAsState()
    val error by Live.error.collectAsState()
    if (running || starting) RunningCamera(act, onModeSettings) else SetupCamera(act, error, onModeSettings)
}
