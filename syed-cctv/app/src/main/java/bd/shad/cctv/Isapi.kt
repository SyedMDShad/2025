package bd.shad.cctv

import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

object X {
    fun tag(xml: String, name: String): String? =
        Regex("<(?:\\w+:)?$name(?:\\s[^>]*)?>([\\s\\S]*?)</(?:\\w+:)?$name>").find(xml)?.groupValues?.get(1)?.trim()

    fun all(xml: String, name: String): List<String> =
        Regex("<(?:\\w+:)?$name(?:\\s[^>]*)?>([\\s\\S]*?)</(?:\\w+:)?$name>").findAll(xml).map { it.groupValues[1] }.toList()

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
}

data class DevInfo(val name: String, val model: String, val fullSerial: String, val serial: String, val mac: String, val firmware: String)
data class Seg(val start: LocalDateTime, val end: LocalDateTime, val uri: String) {
    /** Size in bytes of the recorder's file holding this piece, when the recorder says it. */
    val size: Long get() = Regex("[?&]size=(\\d+)", RegexOption.IGNORE_CASE).find(uri)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
}

/** An open download and the request form that worked, so the same form can be asked again (for example from a byte offset). */
class DlOpen(val resp: HttpResp, val uri: String, val method: String)

sealed class Login {
    object Ok : Login()
    data class Wrong(val triesLeft: Int?, val lockedMin: Int?) : Login()
    data class Fail(val msg: String) : Login()
}

/** Talks to a Hikvision recorder over ISAPI (its built-in web interface). */
class Dvr(val ep: Endpoint, val auth: Auth) {
    private fun get(path: String): String {
        val r = Http.call(ep, auth, "GET", path)
        val t = r.text()
        if (r.code == 401) throw LoginError()
        if (r.code !in 200..299) throw IOException("Recorder answered ${r.code}")
        return t
    }

    class LoginError : IOException("The recorder refused the login")

    fun userCheck(): Login = try {
        val r = Http.call(ep, auth, "GET", "/ISAPI/Security/userCheck", timeoutMs = 12000)
        val t = r.text()
        when (r.code) {
            in 200..299 -> {
                val sv = X.tag(t, "statusValue")?.toIntOrNull()
                if (sv == null || sv == 200) Login.Ok else Login.Wrong(X.tag(t, "retryLoginTime")?.toIntOrNull(), null)
            }
            401 -> {
                val locked = X.tag(t, "lockStatus") == "lock"
                val unlock = X.tag(t, "unlockTime")?.toIntOrNull()
                Login.Wrong(X.tag(t, "retryLoginTime")?.toIntOrNull(), if (locked) ((unlock ?: 1800) + 59) / 60 else null)
            }
            403 -> Login.Wrong(0, 30)
            404 -> {
                // Older firmware: test the login on the device-info page instead.
                val r2 = Http.call(ep, auth, "GET", "/ISAPI/System/deviceInfo", timeoutMs = 12000)
                val c2 = r2.code; r2.close()
                when (c2) {
                    in 200..299 -> Login.Ok
                    401 -> Login.Wrong(null, null)
                    else -> Login.Fail("This recorder doesn't offer the web login (ISAPI). It can be turned on in the recorder's network settings.")
                }
            }
            else -> Login.Fail("The recorder answered ${r.code}.")
        }
    } catch (t: Throwable) {
        Login.Fail("Can't reach the recorder: ${t.message ?: "no answer"}")
    }

    fun deviceInfo(): DevInfo {
        val t = get("/ISAPI/System/deviceInfo")
        val full = X.tag(t, "serialNumber") ?: ""
        return DevInfo(X.tag(t, "deviceName") ?: "", X.tag(t, "model") ?: "", full, shortSerial(full),
            X.tag(t, "macAddress") ?: "", X.tag(t, "firmwareVersion") ?: "")
    }

    fun rtspPort(): Int = runCatching {
        val t = get("/ISAPI/Security/adminAccesses")
        X.all(t, "AdminAccessProtocol").firstOrNull { X.tag(it, "protocol").equals("RTSP", true) }
            ?.let { X.tag(it, "portNo")?.toIntOrNull() }
    }.getOrNull() ?: 554

    fun channels(): List<Cam> {
        val cams = LinkedHashMap<Int, Cam>()
        runCatching {
            val t = get("/ISAPI/Streaming/channels")
            for (b in X.all(t, "StreamingChannel")) {
                val id = X.tag(b, "id")?.toIntOrNull() ?: continue
                if (id % 100 != 1) continue
                val ch = id / 100
                val name = X.tag(b, "channelName")?.let { X.unesc(it) }?.ifBlank { null } ?: "Camera $ch"
                cams[ch] = Cam(ch, name, X.tag(b, "videoResolutionWidth")?.toIntOrNull() ?: 0,
                    X.tag(b, "videoResolutionHeight")?.toIntOrNull() ?: 0)
            }
        }
        // Analog inputs: names, and which have no camera plugged in.
        runCatching {
            val t = get("/ISAPI/System/Video/inputs/channels")
            for (b in X.all(t, "VideoInputChannel")) {
                val ch = X.tag(b, "id")?.toIntOrNull() ?: continue
                val name = X.tag(b, "name")?.let { X.unesc(it) }?.ifBlank { null }
                val res = X.tag(b, "resDesc") ?: ""
                val noVideo = res.contains("NO VIDEO", true)
                val old = cams[ch]
                cams[ch] = (old ?: Cam(ch, name ?: "Camera $ch")).copy(name = name ?: old?.name ?: "Camera $ch", noVideo = noVideo)
            }
        }
        // IP cameras on the recorder.
        runCatching {
            val t = get("/ISAPI/ContentMgmt/InputProxy/channels")
            // Only IP cameras that are connected right now; empty IP slots are left out.
            val online = runCatching {
                X.all(get("/ISAPI/ContentMgmt/InputProxy/channels/status"), "InputProxyChannelStatus")
                    .filter { X.tag(it, "online").equals("true", true) }.mapNotNull { X.tag(it, "id")?.toIntOrNull() }.toSet()
            }.getOrNull()
            for (b in X.all(t, "InputProxyChannel")) {
                val ch = X.tag(b, "id")?.toIntOrNull() ?: continue
                if (online != null && ch !in online) { cams.remove(ch); continue }
                if (cams.containsKey(ch)) continue
                cams[ch] = Cam(ch, X.tag(b, "name")?.let { X.unesc(it) }?.ifBlank { null } ?: "IP camera $ch")
            }
        }
        if (cams.isEmpty()) throw IOException("The recorder didn't list any cameras")
        return cams.values.sortedBy { it.ch }
    }

    /** Recordings of one camera between two times (recorder's own clock). */
    fun search(ch: Int, from: LocalDateTime, to: LocalDateTime): List<Seg> {
        val out = ArrayList<Seg>()
        var pos = 0
        val sid = UUID.randomUUID().toString().uppercase()
        repeat(20) {
            val body = """<?xml version="1.0" encoding="utf-8"?>
<CMSearchDescription>
<searchID>$sid</searchID>
<trackList><trackID>${ch}01</trackID></trackList>
<timeSpanList><timeSpan><startTime>${isoZ(from)}</startTime><endTime>${isoZ(to)}</endTime></timeSpan></timeSpanList>
<maxResults>50</maxResults>
<searchResultPostion>$pos</searchResultPostion>
<metadataList><metadataDescriptor>//recordType.meta.std-cgi.com</metadataDescriptor></metadataList>
</CMSearchDescription>""".toByteArray()
            val r = Http.call(ep, auth, "POST", "/ISAPI/ContentMgmt/search", body)
            val t = r.text()
            if (r.code == 401) throw LoginError()
            if (r.code !in 200..299) throw IOException("Search failed (${r.code})")
            val items = X.all(t, "searchMatchItem")
            for (it in items) {
                val s = X.tag(it, "startTime")?.let { v -> parseIso(v) } ?: continue
                val e = X.tag(it, "endTime")?.let { v -> parseIso(v) } ?: continue
                out += Seg(s, e, X.unesc(X.tag(it, "playbackURI") ?: ""))
            }
            val st = X.tag(t, "responseStatusStrg") ?: ""
            if (!st.equals("MORE", true) || items.isEmpty()) return out.sortedBy { it.start }
            pos += items.size
        }
        return out.sortedBy { it.start }
    }

    /** Days of a month that have recordings on this camera. Asks the recorder's day list, or searches the month. */
    fun recordDays(ch: Int, month: java.time.YearMonth): Set<Int> {
        val body = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><trackDailyParam><year>${month.year}</year>" +
            "<monthOfYear>${month.monthValue}</monthOfYear></trackDailyParam>").toByteArray()
        val viaList = runCatching {
            val r = Http.call(ep, auth, "POST", "/ISAPI/ContentMgmt/record/tracks/${ch}01/dailyDistribution", body)
            val t = r.text()
            if (r.code == 401) throw LoginError()
            if (r.code !in 200..299 || !t.contains("dayList", true)) null
            else X.all(t, "day").mapNotNull { d ->
                val n = X.tag(d, "dayOfMonth")?.trim()?.toIntOrNull()
                val rec = X.tag(d, "record")?.trim()?.equals("true", true) == true
                if (n != null && rec) n else null
            }.toSet()
        }
        viaList.exceptionOrNull()?.let { if (it is LoginError) throw it }
        viaList.getOrNull()?.let { return it }
        val days = HashSet<Int>()
        val start = month.atDay(1).atStartOfDay()
        val end = month.atEndOfMonth().atTime(23, 59, 59)
        for (sg in search(ch, start, end)) {
            var d = maxOf(sg.start, start).toLocalDate()
            val e = minOf(sg.end, end).toLocalDate()
            while (!d.isAfter(e)) { days += d.dayOfMonth; d = d.plusDays(1) }
        }
        return days
    }

    @Volatile private var myIp: String? = null

    /** The recorder's own address on its network (needed inside download requests, also when reached from far away). */
    fun ownIp(): String {
        myIp?.let { return it }
        val ip = runCatching {
            val t = get("/ISAPI/System/Network/interfaces")
            X.tag(X.tag(t, "IPAddress") ?: t, "ipAddress")
        }.getOrNull()?.takeIf { it.count { c -> c == '.' } == 3 } ?: ep.host
        myIp = ip
        return ip
    }

    /**
     * Starts a download of recorded video between two times. Hikvision sends it as an MPEG-PS stream.
     * Recorders differ in what they accept, so several request forms are tried until one works.
     */
    fun openDownload(ch: Int, from: LocalDateTime, to: LocalDateTime, segUri: String? = null): DlOpen {
        val ip = ownIp()
        val times = "starttime=${compactZ(from)}&endtime=${compactZ(to)}"
        val uris = LinkedHashSet<String>()
        if (segUri != null) uris += withTimes(segUri, from, to)
        uris += "rtsp://$ip/Streaming/tracks/${ch}01/?$times"
        uris += "rtsp://$ip:554/Streaming/tracks/${ch}01?$times"
        if (segUri != null) uris += segUri
        var last = "no answer"
        for (uri in uris) for (method in listOf("GET", "POST")) {
            val r = try { openUri(uri, method, null) } catch (e: LoginError) { throw e } catch (e: Throwable) { last = e.message ?: "no answer"; continue }
            if (r.code in 200..299) return DlOpen(r, uri, method)
            val t = runCatching { r.text() }.getOrDefault("")
            last = "${r.code} ${X.tag(t, "subStatusCode") ?: X.tag(t, "statusString") ?: ""}".trim()
        }
        throw IOException("The recorder refused the download ($last)")
    }

    /**
     * One download request. [range] like "bytes=1000-" asks for the file from that byte. Returns the answer when it is
     * video (200 or 206); any other answer is returned as is for the caller to read.
     */
    fun openUri(uri: String, method: String, range: String?): HttpResp {
        val body = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><downloadRequest version=\"1.0\" " +
            "xmlns=\"http://www.isapi.org/ver20/XMLSchema\"><playbackURI>${X.esc(uri)}</playbackURI></downloadRequest>").toByteArray()
        val r = Http.call(ep, auth, method, "/ISAPI/ContentMgmt/download", body, timeoutMs = 60000,
            extra = range?.let { "Range: $it\r\n" })
        if (r.code == 401) { r.close(); throw LoginError() }
        val ct = r.header("content-type") ?: ""
        if (r.code in 200..299 && (ct.contains("xml", true) || ct.contains("html", true))) {
            // An XML answer with a 200 code is a refusal in disguise.
            val t = runCatching { r.text() }.getOrDefault("")
            return HttpResp(500, mapOf("x-text" to listOf(t)), java.io.ByteArrayInputStream(t.toByteArray()), java.net.Socket())
        }
        return r
    }

    companion object {
        private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
        private val COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        fun isoZ(t: LocalDateTime) = ISO.format(t) + "Z"
        fun compactZ(t: LocalDateTime) = COMPACT.format(t) + "Z"
        fun parseIso(v: String): LocalDateTime? = runCatching { LocalDateTime.parse(v.trim().take(19), ISO) }.getOrNull()

        fun withTimes(uri: String, from: LocalDateTime, to: LocalDateTime): String {
            var u = uri.replace(Regex("starttime=[0-9T]+Z?", RegexOption.IGNORE_CASE), "starttime=${compactZ(from)}")
            u = u.replace(Regex("endtime=[0-9T]+Z?", RegexOption.IGNORE_CASE), "endtime=${compactZ(to)}")
            return u
        }

        /** "DS-7108HGHI-K10820191020CCRRAW5786180WCVU" -> "AW5786180" (the serial printed on the label). */
        fun shortSerial(full: String): String {
            Regex("([A-Z]{1,2}\\d{7,9})[A-Z]{3,5}$").find(full.trim())?.let { return it.groupValues[1] }
            Regex("([A-Z]{1,2}\\d{7,9})").findAll(full).lastOrNull()?.let { return it.groupValues[1] }
            return full.takeLast(9)
        }
    }
}
