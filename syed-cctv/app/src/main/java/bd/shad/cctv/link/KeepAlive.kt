package bd.shad.cctv

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** What a phone needs so CCTV can keep running all day in the background. */
object KeepAlive {
    enum class Step(val title: String, val text: String, val button: String) {
        Notify("Allow notifications", "CCTV shows a small notification while it runs in the background. Android needs it to keep the app running.", "Allow"),
        Battery("No battery limits", "On the next screen, choose Allow, so Android doesn't stop CCTV to save battery.", "Open"),
        AutoStart("Turn on Autostart", "This phone has its own Autostart list. On the next screen, turn CCTV on, then come back.", "Open"),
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
