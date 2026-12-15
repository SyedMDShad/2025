package bd.shad.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.File

/** Test build only: starts a night that hears the test sound file instead of the microphone. */
class TestFeed : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val store = Store.get(ctx)
        val wav = File(ctx.filesDir, "test.wav")
        if (!wav.exists()) wav.writeBytes(wavBytes(TestSound.night()))
        if (store.active == null) store.startNight(true)
        Log.i(TAG, "test feed starting from ${wav.length()} bytes")
        SleepService.start(ctx, wav.absolutePath)
    }
}
