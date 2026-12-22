package bd.shad.cctv

import android.app.Application
import java.io.File

/** Keeps a note of any crash, so the app can show what went wrong the next time it opens. */
class CctvApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                File(filesDir, "last-crash.txt").writeText(
                    "SYED CCTV build ${BuildConfig.VERSION_CODE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n" +
                    "Thread: ${t.name} · ${java.time.LocalDateTime.now()}\n\n" + sw.toString().take(12000))
            }
            prev?.uncaughtException(t, e)
        }
    }

    companion object {
        fun lastCrash(ctx: android.content.Context): String? = File(ctx.filesDir, "last-crash.txt").takeIf { it.exists() }?.readText()
        fun clearCrash(ctx: android.content.Context) { File(ctx.filesDir, "last-crash.txt").delete() }
    }
}
