package com.shad.photosearch

import com.shad.syed.core.*
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Speaks with the app SYED MacBook (before 8.5: SyedPlus) on a MacBook. [dial] opens a new connection, [key] is what the computer gave when the 6 numbers were written. No part of the phone in here, so every build can try it. */
class MacTalk(private val key: String, private val dial: (Long) -> Pipe) {
    class No(val code: Int, t: String) : IOException(t)
    private fun <T> ask(way: String, path: String, size: Long, give: (OutputStream) -> Unit, wait: Long, take: (InputStream, Long) -> T): T { val p = dial(wait); try { val o = p.output; o.write("$way $path HTTP/1.1\r\nHost: mac\r\n${if (size >= 0) "Content-Length: $size\r\n" else ""}Connection: close\r\n\r\n".toByteArray()); var broke: IOException? = null; try { give(o); o.flush() } catch (e: IOException) { broke = e }
        val i = BufferedInputStream(p.input, 65536); val code = (try { Round.line(i) } catch (e: IOException) { null } ?: throw broke ?: IOException("no answer")).split(" ").getOrNull(1)?.toIntOrNull() ?: 0; val h = Round.headers(i); if (code != 200) throw No(code, "The MacBook answered with $code")
        val len = h["content-length"]?.toLongOrNull() ?: -1L; return take(if (h["transfer-encoding"]?.contains("chunked") == true) Chunks(i) else i, len) } finally { p.close() } }
    private class Chunks(private val i: InputStream) : InputStream() { private var left = 0; private var over = false; private var first = true
        private fun next() { if (!first) Round.line(i); first = false; left = Round.line(i)?.substringBefore(';')?.trim()?.toIntOrNull(16) ?: throw IOException("broke off"); if (left == 0) over = true }
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
        override fun read(b: ByteArray, o: Int, n: Int): Int { if (over) return -1; if (left == 0) next(); if (over) return -1; val k = i.read(b, o, minOf(n, left)); if (k < 0) throw IOException("broke off"); left -= k; return k } }
    private fun text(i: InputStream, len: Long): String { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65536); var left = if (len < 0) Long.MAX_VALUE else len; while (left > 0) { val k = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (k < 0) break; o.write(b, 0, k); left -= k; if (o.size() > 40_000_000) throw IOException("too long") }; return o.toString("UTF-8") }
    private fun sign(path: String) = path + (if ('?' in path) "&" else "?") + "t=" + Round.enc(key) + "&files=1"   // without the last part the Mac keeps its folders closed and takes nothing
    private fun json(path: String, body: JSONObject? = null, signed: Boolean = true, wait: Long = 20_000): JSONObject { val b = body?.toString()?.toByteArray(); return ask(if (b == null) "GET" else "POST", if (signed) sign(path) else path, b?.size?.toLong() ?: -1, { o -> b?.let { o.write(it) } }, wait) { i, l -> val t = text(i, l); try { JSONObject(t) } catch (_: Exception) { JSONObject() } } }

    /** the 6 numbers for a key; null = these numbers are wrong or too old */
    fun pair(pin: String, me: String): JSONObject? = try { json("/api/pair?k=" + Round.enc(pin), JSONObject().put("name", me), false, 8000).takeIf { it.optString("token").isNotEmpty() } } catch (e: No) { null }
    fun here(): Boolean = try { json("/api/app/version", wait = 3000); true } catch (_: Exception) { false }
    class Item(val path: String, val name: String, val dir: Boolean, val size: Long, val time: Long)
    private fun items(j: JSONObject, at: String): List<Item> { val a = j.optJSONArray("items") ?: return emptyList(); return (0 until a.length()).map { a.getJSONObject(it) }.map { Item(it.optString("path").ifEmpty { at.trimEnd('/') + "/" + it.getString("name") }, it.getString("name"), it.optBoolean("dir"), it.optLong("size"), (it.optDouble("mtime", 0.0) * 1000).toLong()) } }
    fun folder(path: String): List<Item> { val j = json("/api/fs?path=" + Round.enc(path)); if (j.has("error")) throw IOException(j.optString("error")); return items(j, j.optString("path").ifEmpty { path }) }
    fun recent(): List<Item> = items(json("/api/recent?limit=300", wait = 60_000), "/").filter { !it.dir }
    fun make(dir: String, name: String) { json("/api/mkdir", JSONObject().put("dir", dir).put("name", name)) }
    /** reads [len] bytes of [f] from [at] on and writes them out, with their finger print; big bites, because every small one costs a trip into the system */
    private fun pour(f: File, at: Long, len: Long, o: OutputStream, moved: (Int) -> Unit): String { val md = java.security.MessageDigest.getInstance("SHA-256"); java.io.RandomAccessFile(f, "r").use { i -> i.seek(at); val b = ByteArray(BITE); var left = len; while (left > 0) { val k = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (k < 0) throw IOException("short"); o.write(b, 0, k); md.update(b, 0, k); left -= k; moved(k) } }; return Round.hex(md.digest()) }
    private fun answer(i: InputStream, l: Long) = try { JSONObject(text(i, l)) } catch (_: org.json.JSONException) { JSONObject() }
    /** a whole file; gives the finger print of the copy, or "" when the app there is older than 8.5. [mine] gets the one of what was sent */
    fun put(f: File, dir: String, name: String, mine: (String) -> Unit = {}, moved: (Int) -> Unit): String { val size = f.length(); return ask("PUT", sign("/api/upload?dir=${Round.enc(dir)}&name=${Round.enc(name)}"), size, { o -> mine(pour(f, 0, size, o, moved)) }, 120_000) { i, l -> answer(i, l).optString("sha256") } }
    /** can it take a file in pieces? (the app there from 8.5 on) */
    fun pieces(): Boolean = try { json("/api/caps").optBoolean("pieces") } catch (e: No) { false }
    /** one piece of a big file; true when the copy of it is the same */
    fun piece(f: File, dir: String, name: String, job: String, size: Long, at: Long, len: Long, moved: (Int) -> Unit): Boolean { var mine = "?"; return ask("PUT", sign("/api/upload?dir=${Round.enc(dir)}&name=${Round.enc(name)}&job=$job&size=$size&at=$at"), len, { o -> mine = pour(f, at, len, o, moved) }, 60_000) { i, l -> answer(i, l).optString("sha256") } == mine }
    /** all pieces are sent: {"name","size"} or {"missing":[[from,length]…]}. With [drop] the unfinished file goes away there */
    fun end(job: String, drop: Boolean = false): JSONObject = json("/api/upload/end", JSONObject().put("job", job).put("drop", drop), wait = 60_000)
    fun print(path: String): String = json("/api/hash?path=" + Round.enc(path), wait = 180_000).optString("sha256")
    private companion object { const val BITE = 512 shl 10 }
    fun take(path: String, size: Long, to: File, moved: (Int) -> Unit) = ask("GET", sign("/api/file") + "&path=" + Round.enc(path), -1, {}, 60_000) { i, len -> val want = if (len >= 0) len else size; var got = 0L; to.outputStream().use { o -> val b = ByteArray(65536); while (len < 0 || got < len) { val k = i.read(b, 0, if (len < 0) b.size else minOf(b.size.toLong(), len - got).toInt()); if (k < 0) break; o.write(b, 0, k); got += k; moved(k) }; o.fd.sync() }; if (got != want) throw IOException("it broke off") }
}
