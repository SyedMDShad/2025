package bd.shad.voice

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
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

    const val MODEL_V4 = "eleven_v4"
    const val MODEL_V4_TURBO = "eleven_v4_turbo"
    const val MODEL_V2 = "eleven_multilingual_v2"
    const val MODEL_V3 = "eleven_v3"
    const val MODEL_FLASH = "eleven_flash_v2_5"
    /** the models in the order of the page, with their short names */
    val MODELS = listOf("v4" to MODEL_V4, "v4 Turbo" to MODEL_V4_TURBO, "v3" to MODEL_V3, "v2" to MODEL_V2, "Flash" to MODEL_FLASH)
    /** the two older ones do not speak Bangla, but can go faster and slower */
    fun old(model: String) = model == MODEL_V2 || model == MODEL_FLASH

    private fun call(method: String, path: String, key: String, body: JSONObject? = null): ByteArray {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20000; c.readTimeout = 300000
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
        val all = (detail + " " + body).lowercase()
        return when {
            code == 402 || all.contains("free_users_not_allowed") || all.contains("payment_required") ||
                (all.contains("free") && all.contains("library")) ->
                "This account is on the ElevenLabs free plan, and ElevenLabs does not let free accounts use this Voice Library voice through the API. Pick another account in Settings, or upgrade this one."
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

    /** Bangla text goes to Eleven v3 when the chosen model is an older one, which does not speak Bangla. */
    fun modelFor(text: String, chosen: String) = if (hasBangla(text) && old(chosen)) MODEL_V3 else chosen

    fun speak(key: String, voiceId: String, text: String, chosen: String, speed: Float, progress: (Int, Int) -> Unit): ByteArray {
        val model = modelFor(text, chosen)
        val parts = splitText(text, when (model) { MODEL_V3 -> 2500; MODEL_V4, MODEL_V4_TURBO -> 8000; else -> 4000 })
        val out = ByteArrayOutputStream()
        parts.forEachIndexed { i, p ->
            progress(i + 1, parts.size)
            val settings = if (model == MODEL_V3) JSONObject().put("stability", 0.5)
            else JSONObject().put("stability", 0.5).put("similarity_boost", 0.75).put("style", 0.0)
                .put("use_speaker_boost", true).put("speed", speed.toDouble())
            val body = JSONObject().put("text", p).put("model_id", model).apply { if (model != MODEL_V4 && model != MODEL_V4_TURBO) put("voice_settings", settings) }
            out.write(call("POST", "/v1/text-to-speech/$voiceId?output_format=mp3_44100_128", key, body))
        }
        return out.toByteArray()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
