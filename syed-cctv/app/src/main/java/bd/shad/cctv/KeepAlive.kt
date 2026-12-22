package bd.shad.cctv

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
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

/** What a phone needs so SYED CCTV can keep running all day in the background. */
object KeepAlive {
    enum class Step(val title: String, val text: String, val button: String) {
        Notify("Allow notifications", "SYED CCTV shows a small notification while it runs in the background. Android needs it to keep the app running.", "Allow"),
        Battery("No battery limits", "On the next screen, choose Allow, so Android doesn't stop SYED CCTV to save battery.", "Open"),
        AutoStart("Turn on Autostart", "This phone has its own Autostart list. On the next screen, turn SYED CCTV on, then come back.", "Open"),
        AppBattery("Battery saver: No restrictions", "In the app settings, open Battery and choose No restrictions (or Unrestricted), then come back.", "Open"),
    }

    fun notifyOk(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun batteryOk(ctx: Context) = ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    /** Steps still needed. Autostart can't be read back, so it is asked once per switch-on. */
    fun missing(ctx: Context): List<Step> = buildList {
        if (!notifyOk(ctx)) add(Step.Notify)
        if (!batteryOk(ctx)) add(Step.Battery)
    }

    fun all(ctx: Context): List<Step> = buildList {
        if (!notifyOk(ctx)) add(Step.Notify)
        if (!batteryOk(ctx)) add(Step.Battery)
        if (autoStart(ctx) != null) add(Step.AutoStart)
        if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "iqoo", "oneplus", "huawei", "honor", "samsung"))
            add(Step.AppBattery)
    }

    fun openAppInfo(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** The phone maker's own "autostart" page, where one exists on this phone. */
    fun autoStart(ctx: Context): Intent? {
        val pages = listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.asus.mobilemanager" to "com.asus.mobilemanager.entry.FunctionActivity",
            "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
        )
        for ((pkg, cls) in pages) {
            val i = Intent().setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { ctx.packageManager.resolveActivity(i, 0) != null }.getOrDefault(false)
            if (ok) return i
        }
        return null
    }
}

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
