package bd.shad.store

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** [exact] = [size] is the true byte count, not an estimate. */
class Source(val url: String, val size: Long, val exact: Boolean, val sha256: String?)

enum class Fault { NET, SERVER, GONE, SPACE, BAD, CANCEL }

class DownloadError(val fault: Fault, msg: String) : Exception(msg)

/** Resumable download. Partial data stays in "<out>.part" until it is checked. */
object Download {
    private const val STEP = 128 * 1024L
    private const val MAX_STALLED = 5
    private const val MAX_TRIES = 40
    private val WAITS = longArrayOf(1000, 2000, 4000, 8000, 15000)
    private val RANGE = Regex("""bytes\s+(\d+)-\d+/(\d+|\*)""", RegexOption.IGNORE_CASE)
    private val RANGE_END = Regex("""bytes\s+\*/(\d+)""", RegexOption.IGNORE_CASE)

    private class Retry(val fault: Fault) : Exception()
    private class Mismatch : Exception()

    fun part(out: File) = File(out.path + ".part")

    fun trusted(url: URL): Boolean {
        val host = url.host.lowercase()
        return url.protocol.equals("https", true) && (url.port == -1 || url.port == 443) &&
            (host == "github.com" || host.endsWith(".githubusercontent.com") || host == "cdn.jsdelivr.net")
    }

    fun fetch(
        src: Source,
        out: File,
        cancelled: () -> Boolean,
        allowed: (URL) -> Boolean = { trusted(it) },
        sleep: (Long) -> Unit = { Thread.sleep(it) },
        progress: (done: Long, total: Long) -> Unit
    ): File = Job(src, out, cancelled, allowed, sleep, progress).run()

    private class Job(
        val src: Source,
        val out: File,
        val cancelled: () -> Boolean,
        val allowed: (URL) -> Boolean,
        val sleep: (Long) -> Unit,
        val progress: (Long, Long) -> Unit
    ) {
        val part: File = Download.part(out)
        val sha = src.sha256?.trim()?.lowercase()?.removePrefix("sha256:")?.ifEmpty { null }
        var known: Long? = if (src.exact) src.size else null

        fun run(): File {
            stopIfCancelled()
            // With neither a size nor a hash an old file cannot be checked, so it is fetched again.
            if (out.isFile && (src.exact || sha != null) && passes(out)) {
                progress(out.length(), out.length())
                return out
            }
            out.absoluteFile.parentFile?.mkdirs()
            for (round in 0..1) {
                try {
                    download()
                    if (passes(part)) return finish()
                } catch (e: Mismatch) {
                    // handled below, the same as a failed check
                }
                part.delete()
                if (!src.exact) known = null
            }
            throw DownloadError(Fault.BAD, "The downloaded file is damaged. Please try again later.")
        }

        private fun finish(): File {
            if (!part.renameTo(out)) {
                out.delete()
                if (!part.renameTo(out)) {
                    throw DownloadError(Fault.SPACE, "The file could not be saved. Please check your phone's storage.")
                }
            }
            return out
        }

        private fun passes(f: File): Boolean {
            val want = known
            if (want != null && f.length() != want) return false
            return sha == null || hash(f) == sha
        }

        private fun hash(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            f.inputStream().use { s ->
                while (true) {
                    stopIfCancelled()
                    val n = s.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
        }

        private fun download() {
            var stalled = 0
            var tries = 0
            var best = part.length()
            while (true) {
                stopIfCancelled()
                val fault = try {
                    if (attempt()) return
                    Fault.NET
                } catch (e: Retry) {
                    e.fault
                } catch (e: IOException) {
                    if (noSpace(e)) throw spaceError()
                    Fault.NET
                }
                stopIfCancelled()
                val now = part.length()
                if (now > best) {
                    best = now
                    stalled = 0
                }
                stalled++
                tries++
                if (stalled > MAX_STALLED || tries >= MAX_TRIES) {
                    throw if (fault == Fault.SERVER) {
                        DownloadError(Fault.SERVER, "The download server is busy. Please try again in a few minutes.")
                    } else {
                        DownloadError(Fault.NET, "The internet connection was lost. The download will continue from where it stopped.")
                    }
                }
                pause(WAITS[minOf(stalled, WAITS.size) - 1])
            }
        }

        /** True when the whole file is in the part, false when the stream ended early. */
        private fun attempt(): Boolean {
            var have = part.length()
            known?.let {
                if (have > it) {
                    part.delete()
                    have = 0
                }
                if (have == it && it > 0) return true
            }
            val c = open(have)
            try {
                val code = c.responseCode
                var start = 0L
                val total: Long?
                when {
                    code == 200 -> total = c.getHeaderField("Content-Length")?.trim()?.toLongOrNull()
                    code == 206 -> {
                        val m = RANGE.find(c.getHeaderField("Content-Range") ?: "")
                        start = m?.groupValues?.get(1)?.toLongOrNull() ?: -1L
                        if (start != have) {
                            part.delete()
                            throw Retry(Fault.SERVER)
                        }
                        total = m?.groupValues?.get(2)?.toLongOrNull()
                    }
                    code == 416 -> {
                        val end = known ?: RANGE_END.find(c.getHeaderField("Content-Range") ?: "")
                            ?.groupValues?.get(1)?.toLongOrNull()
                        if (end != null && end > 0 && have == end) {
                            known = end
                            return true
                        }
                        part.delete()
                        throw Retry(Fault.SERVER)
                    }
                    code == 404 || code == 410 ->
                        throw DownloadError(Fault.GONE, "This file is no longer available. Please refresh the Store.")
                    code == 403 || code == 408 || code == 429 || code >= 500 -> throw Retry(Fault.SERVER)
                    else -> throw DownloadError(Fault.SERVER, "The download server gave an unexpected answer ($code).")
                }
                if (total != null) {
                    if (src.exact && total != src.size) throw Mismatch()
                    known = total
                }
                return save(c, start)
            } finally {
                c.disconnect()
            }
        }

        private fun save(c: HttpURLConnection, start: Long): Boolean {
            val total = known
            val shown = total ?: src.size
            // Bytes that a restart from zero will overwrite count as free.
            val reuse = if (start == 0L) part.length() else 0L
            val room = (part.absoluteFile.parentFile ?: part).usableSpace + reuse
            if (shown > 0 && room < shown - start) throw spaceError()
            var done = start
            var told = start
            progress(done, shown)
            c.inputStream.use { input ->
                FileOutputStream(part, start > 0).use { file ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        stopIfCancelled()
                        val n = input.read(buf)
                        if (n < 0) break
                        file.write(buf, 0, n)
                        done += n
                        if (total != null && done > total) throw Mismatch()
                        if (done - told >= STEP) {
                            told = done
                            progress(done, shown)
                        }
                        if (done == total) break
                    }
                    file.fd.sync()
                }
            }
            if (total != null && done < total) return false
            if (done != told) progress(done, total ?: done)
            return true
        }

        /** Follows redirects by hand so that every address is checked before it is opened. */
        private fun open(from: Long): HttpURLConnection {
            var url = URL(src.url)
            for (hop in 0..6) {
                stopIfCancelled()
                if (!allowed(url)) {
                    throw DownloadError(Fault.SERVER, "The download was stopped because it led to an unknown website.")
                }
                val c = url.openConnection() as HttpURLConnection
                var keep = false
                try {
                    c.instanceFollowRedirects = false
                    c.useCaches = false
                    c.connectTimeout = 15_000
                    c.readTimeout = 30_000
                    c.setRequestProperty("Accept-Encoding", "identity")
                    c.setRequestProperty("User-Agent", "SYED-Store-Android")
                    if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
                    if (c.responseCode !in intArrayOf(301, 302, 303, 307, 308)) {
                        keep = true
                        return c
                    }
                    url = URL(url, c.getHeaderField("Location") ?: throw Retry(Fault.SERVER))
                } finally {
                    if (!keep) c.disconnect()
                }
            }
            throw DownloadError(Fault.SERVER, "The download server sent the Store in circles. Please try again later.")
        }

        private fun pause(ms: Long) {
            var left = ms
            while (left > 0) {
                stopIfCancelled()
                val slice = minOf(left, 250L)
                try {
                    sleep(slice)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw cancelError()
                }
                left -= slice
            }
        }

        private fun stopIfCancelled() {
            if (cancelled()) throw cancelError()
        }

        private fun cancelError() = DownloadError(Fault.CANCEL, "The download was cancelled.")

        private fun spaceError() =
            DownloadError(Fault.SPACE, "There is not enough free space on your phone. Please free some space and try again.")

        private fun noSpace(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(5).any {
            val m = it.message ?: ""
            m.contains("ENOSPC") || m.contains("No space left", true)
        }
    }
}
