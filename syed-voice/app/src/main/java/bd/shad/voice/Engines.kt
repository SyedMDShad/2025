package bd.shad.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import java.net.URLEncoder

class VoiceError(msg: String) : Exception(msg)

data class Account(val used: Long, val limit: Long, val tier: String) {
    val left get() = (limit - used).coerceAtLeast(0)
}

data class FoundVoice(val id: String, val name: String)

/** ElevenLabs. Your own key, your own account, the real Adam voice. */
object Eleven {
    private const val BASE = "https://api.elevenlabs.io"
    const val ADAM_NAME = "Adam - Dominant, Firm"
    private const val ADAM_PREMADE_ID = "pNInz6obpgDQGcFmaJgB"

    const val MODEL_V2 = "eleven_multilingual_v2"
    const val MODEL_V3 = "eleven_v3"
    const val MODEL_FLASH = "eleven_flash_v2_5"

    private fun call(method: String, path: String, key: String, body: JSONObject? = null): ByteArray {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000; c.readTimeout = 120000
        c.setRequestProperty("xi-api-key", key)
        c.setRequestProperty("Accept", if (path.startsWith("/v1/text-to-speech")) "audio/mpeg" else "application/json")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) {
                val err = runCatching { c.errorStream?.bufferedReader()?.readText() ?: "" }.getOrDefault("")
                throw VoiceError(explain(code, err))
            }
            return c.inputStream.use { it.readBytes() }
        } catch (e: VoiceError) { throw e
        } catch (e: Exception) { throw VoiceError("Could not reach ElevenLabs. Check the internet and try again.")
        } finally { c.disconnect() }
    }

    private fun explain(code: Int, body: String): String {
        val detail = runCatching {
            val d = JSONObject(body).opt("detail")
            when (d) { is JSONObject -> d.optString("message").ifBlank { d.optString("status") }; is String -> d; else -> "" }
        }.getOrDefault("")
        return when {
            code == 401 && detail.contains("quota", true) -> "Your ElevenLabs characters for this month are used up."
            code == 401 -> "ElevenLabs did not accept this key. Check the key in Settings." + if (detail.isNotBlank()) " ($detail)" else ""
            code == 429 -> "ElevenLabs is busy right now. Try again in a minute."
            detail.isNotBlank() -> "ElevenLabs: $detail"
            else -> "ElevenLabs answered with error $code."
        }
    }

    private fun json(b: ByteArray) = JSONObject(String(b))

    fun account(key: String): Account {
        val o = json(call("GET", "/v1/user/subscription", key))
        return Account(o.optLong("character_count"), o.optLong("character_limit"), o.optString("tier"))
    }

    private fun isAdam(name: String) = name.equals(ADAM_NAME, true) ||
        (name.startsWith("Adam", true) && name.contains("Dominant", true))

    /** Finds "Adam - Dominant, Firm": your account's voices first, then the Voice Library (and adds it to your account). */
    fun findAdam(key: String): FoundVoice {
        runCatching {
            val o = json(call("GET", "/v1/voices/$ADAM_PREMADE_ID", key))
            val n = o.optString("name")
            if (n.startsWith("Adam", true)) return FoundVoice(ADAM_PREMADE_ID, n)
        }
        val mine = json(call("GET", "/v2/voices?page_size=100&search=" + enc("Adam"), key)).optJSONArray("voices")
        if (mine != null) for (i in 0 until mine.length()) {
            val v = mine.getJSONObject(i)
            if (isAdam(v.optString("name"))) return FoundVoice(v.getString("voice_id"), v.getString("name"))
        }
        val lib = json(call("GET", "/v1/shared-voices?page_size=100&search=" + enc("Adam Dominant Firm"), key)).optJSONArray("voices")
        if (lib != null) for (i in 0 until lib.length()) {
            val v = lib.getJSONObject(i)
            if (isAdam(v.optString("name"))) {
                val owner = v.getString("public_owner_id"); val id = v.getString("voice_id")
                val added = json(call("POST", "/v1/voices/add/$owner/$id", key, JSONObject().put("new_name", v.getString("name"))))
                return FoundVoice(added.optString("voice_id", id), v.getString("name"))
            }
        }
        throw VoiceError("Could not find \"$ADAM_NAME\" in your ElevenLabs account or the Voice Library.")
    }

    /** Bangla text always uses Eleven v3, because the older models do not speak Bangla. */
    fun modelFor(text: String, english: String) = if (hasBangla(text)) MODEL_V3 else english

    fun speak(key: String, voiceId: String, text: String, englishModel: String, speed: Float, progress: (Int, Int) -> Unit): ByteArray {
        val model = modelFor(text, englishModel)
        val parts = splitText(text, if (model == MODEL_V3) 2500 else 4000)
        val out = ByteArrayOutputStream()
        parts.forEachIndexed { i, p ->
            progress(i + 1, parts.size)
            val settings = if (model == MODEL_V3) JSONObject().put("stability", 0.5)
            else JSONObject().put("stability", 0.5).put("similarity_boost", 0.75).put("style", 0.0)
                .put("use_speaker_boost", true).put("speed", speed.toDouble())
            val body = JSONObject().put("text", p).put("model_id", model).put("voice_settings", settings)
            out.write(call("POST", "/v1/text-to-speech/$voiceId?output_format=mp3_44100_128", key, body))
        }
        return out.toByteArray()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

/** The free voice that runs on your MacBook. The phone talks to it over your home Wi-Fi. */
object Laptop {
    const val PORT = 47900
    private const val KEY = "syed-voice-lan-8d41c7e2"

    /** The Wi-Fi network itself, so the phone can still reach the laptop while a VPN is on. */
    private fun wifi(ctx: Context): Network? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { n ->
            val cap = cm.getNetworkCapabilities(n) ?: return@firstOrNull false
            cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
    }

    private fun open(ctx: Context, url: String, timeout: Int, viaWifi: Boolean): HttpURLConnection {
        val n = if (viaWifi) wifi(ctx) else null
        val c = (if (n != null) n.openConnection(URL(url)) else URL(url).openConnection()) as HttpURLConnection
        c.connectTimeout = timeout; c.readTimeout = timeout
        c.setRequestProperty("X-Voice-Key", KEY)
        return c
    }

    private fun get(ctx: Context, url: String, timeout: Int): String? {
        for (via in listOf(true, false)) {
            val r = runCatching {
                val c = open(ctx, url, timeout, via)
                try { if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null } finally { c.disconnect() }
            }.getOrNull()
            if (r != null) return r
        }
        return null
    }

    /** Returns the laptop's name if the voice server answers at this address. */
    fun ping(ctx: Context, addr: String, timeout: Int = 2500): String? {
        val r = get(ctx, "http://$addr/ping", timeout) ?: return null
        return runCatching { JSONObject(r).takeIf { it.optString("app") == "syed-voice" }?.optString("name", "Laptop") }.getOrNull()
    }

    fun wifiIp(ctx: Context): String? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        val n = wifi(ctx) ?: return null
        return cm.getLinkProperties(n)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
    }

    /** Looks at every address on your Wi-Fi for the voice server. */
    suspend fun find(ctx: Context): String? = withContext(Dispatchers.IO) {
        val ip = wifiIp(ctx) ?: return@withContext null
        val prefix = ip.substringBeforeLast('.')
        val gate = Semaphore(48)
        coroutineScope {
            (1..254).map { i ->
                async {
                    gate.withPermit {
                        val a = "$prefix.$i:$PORT"
                        if (ping(ctx, a, 700) != null) a else null
                    }
                }
            }.awaitAll().firstOrNull { it != null }
        }
    }

    fun speak(ctx: Context, addr: String, text: String, progress: (Int, Int) -> Unit): ByteArray {
        val parts = splitText(text, 1200)
        val out = ByteArrayOutputStream()
        parts.forEachIndexed { i, p ->
            progress(i + 1, parts.size)
            var done = false
            var lastErr: Exception? = null
            for (via in listOf(true, false)) {
                if (done) break
                try {
                    val c = open(ctx, "http://$addr/speak", 300000, via)
                    c.requestMethod = "POST"; c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(JSONObject().put("text", p).toString().toByteArray()) }
                    try {
                        if (c.responseCode != 200) throw VoiceError("The laptop voice answered with error ${c.responseCode}.")
                        out.write(c.inputStream.use { it.readBytes() }); done = true
                    } finally { c.disconnect() }
                } catch (e: Exception) { lastErr = e }
            }
            if (!done) throw (lastErr as? VoiceError) ?: VoiceError("Could not reach the laptop. Check that the phone and laptop are on the same Wi-Fi and the laptop is on.")
        }
        return out.toByteArray()
    }
}
