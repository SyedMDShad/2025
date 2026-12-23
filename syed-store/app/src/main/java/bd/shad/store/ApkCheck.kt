package bd.shad.store

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.io.File

sealed class Verdict {
    data object Ok : Verdict()
    data class Bad(val msg: String) : Verdict()
    data class OtherKey(val msg: String) : Verdict()
}

/** Looks inside a downloaded APK before Android's installer is asked to install it. */
object ApkCheck {

    fun check(ctx: Context, file: File, pkg: String, @Suppress("UNUSED_PARAMETER") build: Int): Verdict = try {
        run(ctx.packageManager, file, pkg)
    } catch (_: Exception) {
        Verdict.Ok // Android itself still checks the file
    }

    private fun run(pm: PackageManager, file: File, pkg: String): Verdict {
        // Some phones return nothing when signatures are asked for, so try again without them.
        val apk = archive(pm, file, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: archive(pm, file, 0)
            ?: return Verdict.Bad("The downloaded file is not a whole app. Press Retry to download it again.")

        if (apk.packageName != pkg) {
            return Verdict.Bad("The downloaded file is a different app, so it was not installed.")
        }
        val minSdk = apk.applicationInfo?.minSdkVersion ?: 0
        if (minSdk > Build.VERSION.SDK_INT) {
            return Verdict.Bad("This app needs a newer Android than this phone has.")
        }

        val old = installed(pm, pkg) ?: return Verdict.Ok
        if (apk.longVersionCode < old.longVersionCode) {
            return Verdict.Bad("The downloaded file is older than the version already on this phone.")
        }
        if (!sameKey(apk, old)) {
            return Verdict.OtherKey(
                "This version was made with a different key, so it can't be updated over the installed one. " +
                    "Uninstall the installed app first, then install this one. Its saved data will be lost."
            )
        }
        return Verdict.Ok
    }

    private fun sameKey(apk: PackageInfo, old: PackageInfo): Boolean {
        val new = apk.signingInfo ?: return true
        val cur = old.signingInfo ?: return true
        val newNow = set(new.apkContentsSigners)
        val curNow = set(cur.apkContentsSigners)
        if (newNow.isEmpty() || curNow.isEmpty()) return true
        if (new.hasMultipleSigners() || cur.hasMultipleSigners()) return newNow == curNow
        // The history holds the current key and every key it was rotated from.
        return (newNow + set(new.signingCertificateHistory)).containsAll(curNow)
    }

    private fun set(s: Array<Signature>?): Set<Signature> = s?.toSet() ?: emptySet()

    @Suppress("DEPRECATION")
    private fun archive(pm: PackageManager, file: File, flags: Int): PackageInfo? =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(file.path, flags)
        }

    @Suppress("DEPRECATION")
    private fun installed(pm: PackageManager, pkg: String): PackageInfo? = try {
        val f = PackageManager.GET_SIGNING_CERTIFICATES
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(f.toLong()))
        } else {
            pm.getPackageInfo(pkg, f)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}

/** Needs ACCESS_NETWORK_STATE. */
object NetState {

    fun online(ctx: Context): Boolean =
        caps(ctx)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    /** With a VPN on, its capabilities also carry the transports of the network under it. */
    fun onWifi(ctx: Context): Boolean {
        val c = caps(ctx) ?: return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun caps(ctx: Context): NetworkCapabilities? = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)
    } catch (_: Exception) {
        null
    }
}
