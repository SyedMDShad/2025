package bd.shad.cctv

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp

/**
 * Walks through every permission that keeps the app running, one at a time, opening each system screen.
 * [all] = true asks every step (when the switch is turned on); false asks only what is still missing.
 */
@SuppressLint("BatteryLife")
@Composable
fun KeepAliveFlow(all: Boolean = false, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val steps = remember { if (all) KeepAlive.all(ctx) else KeepAlive.missing(ctx) }
    var i by remember { mutableStateOf(0) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { i++ }
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { i++ }
    if (i >= steps.size) { onDone(); return }
    val st = steps[i]
    AlertDialog(onDismissRequest = onDone, containerColor = NightHi,
        title = { Text("Run 24 hours · step ${i + 1} of ${steps.size}", color = Ink) },
        text = {
            Column {
                Text(st.title, color = Lime, fontSize = 17.sp)
                Gap(6)
                InfoLine(st.text)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ok = runCatching {
                    when (st) {
                        KeepAlive.Step.Notify -> if (Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS) else i++
                        KeepAlive.Step.Battery -> screen.launch(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)))
                        KeepAlive.Step.AutoStart -> screen.launch(KeepAlive.autoStart(ctx)!!.apply { flags = 0 })
                        KeepAlive.Step.AppBattery -> screen.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                    }
                }.isSuccess
                if (!ok) i++
            }) { Text(st.button, color = Lime) }
        },
        dismissButton = { TextButton(onClick = { i++ }) { Text("Skip", color = InkSoft) } })
}
