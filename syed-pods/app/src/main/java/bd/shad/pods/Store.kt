package bd.shad.pods

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64

/** Everything the user sets, kept in one preferences file. Survives app updates. */
class Store(ctx: Context) {
    val p: SharedPreferences = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun int(k: String, d: Int) = p.getInt(k, d)
    fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    fun str(k: String, d: String = "") = p.getString(k, d) ?: d
    fun put(k: String, v: Any?) {
        val e = p.edit()
        when (v) {
            null -> e.remove(k)
            is Int -> e.putInt(k, v)
            is Long -> e.putLong(k, v)
            is Boolean -> e.putBoolean(k, v)
            is String -> e.putString(k, v)
            is Float -> e.putFloat(k, v)
        }
        e.apply()
    }

    var theme: Int get() = int("theme", 1); set(v) = put("theme", v)          // 0 phone, 1 light (default), 2 dark
    var style: Int get() = int("style", 0); set(v) = put("style", v)          // Styles.PASTEL (default), BENTO, DASH
    var demo: Boolean get() = bool("demo", false); set(v) = put("demo", v)
    var deviceAddress: String get() = str("device"); set(v) = put("device", v)

    // Battery warnings
    var budAlert: Boolean get() = bool("bud_alert", true); set(v) = put("bud_alert", v)
    var budLevel: Int get() = int("bud_level", 20); set(v) = put("bud_level", v)
    var budLevel2: Int get() = int("bud_level2", 10); set(v) = put("bud_level2", v)
    var caseAlert: Boolean get() = bool("case_alert", true); set(v) = put("case_alert", v)
    var caseLevel: Int get() = int("case_level", 20); set(v) = put("case_level", v)
    var fullAlert: Boolean get() = bool("full_alert", false); set(v) = put("full_alert", v)
    var alertSound: Boolean get() = bool("alert_sound", true); set(v) = put("alert_sound", v)

    // Phone-side behaviour
    var popup: Boolean get() = bool("popup", true); set(v) = put("popup", v)
    var autoPause: Boolean get() = bool("auto_pause", true); set(v) = put("auto_pause", v)
    var autoResume: Boolean get() = bool("auto_resume", true); set(v) = put("auto_resume", v)
    var pauseOnOne: Boolean get() = bool("pause_one", true); set(v) = put("pause_one", v)
    var duckOnSpeak: Boolean get() = bool("duck", true); set(v) = put("duck", v)
    var duckPercent: Int get() = int("duck_pct", 30); set(v) = put("duck_pct", v)
    var statusNote: Boolean get() = bool("status_note", true); set(v) = put("status_note", v)
    var history: Boolean get() = bool("history", true); set(v) = put("history", v)

    /** Stem actions: key = "stem_<type>_<bud>", type 5..8, bud 1 left, 2 right. */
    fun stem(type: Int, bud: Int) = int("stem_${type}_$bud", Actions.DEFAULT)
    fun setStem(type: Int, bud: Int, a: Int) = put("stem_${type}_$bud", a)

    /** Last values of the AirPods settings, so the screens show something before the AirPods answer. */
    fun control(id: Int, d: Int) = int("ctl_$id", d)
    fun setControl(id: Int, v: Int) = put("ctl_$id", v)

    var irk: ByteArray? get() = bytes("irk"); set(v) = putBytes("irk", v)
    var encKey: ByteArray? get() = bytes("enc"); set(v) = putBytes("enc", v)
    var lastInfo: String get() = str("info"); set(v) = put("info", v)
    var lastBattery: String get() = str("last_batt"); set(v) = put("last_batt", v)
    var lastSpot: String get() = str("last_spot"); set(v) = put("last_spot", v)

    private fun bytes(k: String): ByteArray? = str(k).takeIf { it.isNotEmpty() }?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() }
    private fun putBytes(k: String, v: ByteArray?) = put(k, v?.let { Base64.encodeToString(it, Base64.NO_WRAP) })
}

object Actions {
    const val DEFAULT = 0
    const val PLAY_PAUSE = 1
    const val NEXT = 2
    const val PREVIOUS = 3
    const val ASSISTANT = 4
    const val NOISE = 5
    const val VOL_UP = 6
    const val VOL_DOWN = 7
    const val NOTHING = 8

    val names = listOf("AirPods default", "Play / Pause", "Next track", "Previous track", "Voice assistant",
        "Cycle noise control", "Volume up", "Volume down", "Do nothing")

    /** What Apple does when a press is left alone. */
    fun builtIn(type: Int) = when (type) { 5 -> PLAY_PAUSE; 6 -> NEXT; 7 -> PREVIOUS; else -> NOISE }

    val pressNames = mapOf(5 to "Press once", 6 to "Press twice", 7 to "Press three times", 8 to "Press and hold")
}
