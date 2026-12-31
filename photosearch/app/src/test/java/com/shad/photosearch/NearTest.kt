package com.shad.photosearch

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest

/** Real sending over real connections of the build machine: big files, broken connections, wrong codes. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class NearTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "near-${System.nanoTime()}").apply { mkdirs() }; private val doors = ArrayList<ServerSocket>()
    @After fun clean() { doors.forEach { it.close() }; dir.deleteRecursively() }
    private class Net(val s: Socket) : Pipe { override val input = s.getInputStream(); override val output = s.getOutputStream(); override fun close() = s.close() }
    private fun make(n: String, size: Int, seed: Int): File { val f = File(dir, n); val r = java.util.Random(seed.toLong()); f.outputStream().use { o -> var left = size; val b = ByteArray(1 shl 20); while (left > 0) { r.nextBytes(b); val k = minOf(left, b.size); o.write(b, 0, k); left -= k } }; return f }
    private fun door(work: (Socket) -> Unit): Int { val s = ServerSocket(0); doors += s; Thread { while (!s.isClosed) try { val c = s.accept(); Thread { try { work(c) } catch (_: Exception) { } finally { c.close() } }.start() } catch (_: Exception) { } }.start(); return s.localPort }
    private class Got(val code: Int, val h: Map<String, String>, val body: ByteArray)
    private fun ask(port: Int, t: String, way: String = "GET", extra: String = "", only: Int = Int.MAX_VALUE): Got = Socket("127.0.0.1", port).use { s -> s.getOutputStream().write("$way $t HTTP/1.1\r\nHost: x\r\n$extra\r\n".toByteArray()); val i = BufferedInputStream(s.getInputStream()); val c = Round.line(i)!!.split(" ")[1].toInt(); val h = Round.headers(i); val len = h["content-length"]!!.toInt(); val n = minOf(len, only); val b = ByteArray(n); java.io.DataInputStream(i).readFully(b); Got(c, h, b) }
    private fun round(vararg f: File) = Round(f.toList(), "Test phone", { "page".toByteArray() })

    @Test fun browserTakesAll() { val a = make("film ঢাকা.mp4", 130_000_001, 1); val b = make("empty.txt", 0, 2); val r = round(a, b); val port = door { r.serve(Net(it)) }; val k = "?k=" + r.code
        assertEquals("page", String(ask(port, "/").body)); val l = JSONObject(String(ask(port, "/list$k").body)); assertEquals(2, l.getJSONArray("files").length()); assertEquals("film ঢাকা.mp4", l.getJSONArray("files").getJSONObject(0).getString("name"))
        for (g in r.gives) { val all = MessageDigest.getInstance("SHA-256"); val to = File(dir, "got${g.i}"); to.outputStream().use { o -> for (c in 0 until maxOf(1L, (g.size + Round.PIECE - 1) / Round.PIECE).toInt()) {
                if (c == 7) ask(port, "/p/${g.i}$k&c=$c", only = 700_000)   // the connection breaks in the middle of a piece
                val x = ask(port, "/p/${g.i}$k&c=$c"); assertEquals(200, x.code); val s = Round.sha(x.body); assertEquals(Round.hex(s), x.h["x-sum"]); all.update(s); o.write(x.body) } }
            assertEquals(Give.WAIT, g.state); assertEquals(409, ask(port, "/ok/${g.i}$k&sum=abc", "POST").code); assertFalse(r.checked); assertEquals(200, ask(port, "/ok/${g.i}$k&sum=" + Round.hex(all.digest()), "POST").code); assertEquals(Give.ARRIVED, g.state)
            assertArrayEquals(Round.sha(g.file.readBytes()), Round.sha(to.readBytes())) }
        assertTrue(r.checked); assertEquals(r.bytes, r.sent); r.close("done"); assertTrue(try { ask(port, "/list$k"); false } catch (_: Exception) { true }) }

    @Test fun ownDownloadGoesOn() { val a = make("a.pdf", 9_000_000, 3); val r = round(a); val port = door { r.serve(Net(it)) }; val u = "/d/0/a.pdf?k=" + r.code; val x = ask(port, u, only = 4_000_000); val tag = x.h["etag"]!!
        val y = ask(port, u, extra = "Range: bytes=4000000-\r\nIf-Range: $tag\r\n"); assertEquals(206, y.code); assertArrayEquals(a.readBytes(), x.body + y.body); Thread.sleep(300); assertEquals(Give.HANDED, r.gives[0].state); assertFalse(r.checked); assertEquals(416, ask(port, u, extra = "Range: bytes=9000000-\r\n").code) }

    @Test fun onlyWithTheCode() { val a = make("a.jpg", 5000, 4); val r = round(a); val port = door { r.serve(Net(it)) }; assertEquals(403, ask(port, "/list").code); assertEquals(403, ask(port, "/p/0?c=0").code); assertEquals(404, ask(port, "/p/7?k=${r.code}&c=0").code); assertEquals(404, ask(port, "/../a.jpg?k=${r.code}").code)
        for (i in 1..12) try { assertEquals(403, ask(port, "/list?k=wrong$i").code) } catch (_: Exception) { assertEquals(12, i) }; assertTrue(r.over) }

    @Test fun changedFileIsNotSent() { val a = make("a.jpg", 5000, 5); val r = round(a); val port = door { r.serve(Net(it)) }; a.appendBytes(byteArrayOf(1)); assertEquals(409, ask(port, "/p/0?k=${r.code}&c=0").code); assertEquals(Give.FAILED, r.gives[0].state); assertFalse(r.checked) }

    /** receives the way SYED Drop does it; the first try of the second file breaks off half way */
    private fun drop(into: File, broken: Int): Int { var seen = 0; return door { s -> val i = BufferedInputStream(s.getInputStream()); val q = Round.query(Round.line(i)!!.split(" ")[1]); var left = Round.headers(i)["content-length"]!!.toLong(); val k = synchronized(this) { ++seen }; val md = MessageDigest.getInstance("SHA-256"); val f = File(into, q["name"]!!); val stop = if (k == broken) left / 2 else -1
        f.outputStream().use { o -> val b = ByteArray(65536); while (left > 0) { if (left < stop) { s.close(); f.delete(); return@door }; val n = i.read(b, 0, minOf(left, 65536L).toInt()); if (n < 0) return@door; o.write(b, 0, n); md.update(b, 0, n); left -= n } }
        val b = JSONObject().put("ok", true).put("sha256", Round.hex(md.digest())).toString().toByteArray(); s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: ${b.size}\r\n\r\n".toByteArray()); write(b); flush() } } }
    @Test fun toDrop() { val got = File(dir, "got").apply { mkdirs() }; val l = arrayOf(make("one two&three.jpg", 300_000, 6), make("film.mov", 120_000_000, 7), make("list.txt", 12, 8)); val r = round(*l); val port = drop(got, 2)
        r.push({ Net(Socket("127.0.0.1", port)) }, "x", "Me & you", "id1", 20); assertTrue(r.checked); assertEquals("done", r.end); for (f in l) assertArrayEquals(Round.sha(f.readBytes()), Round.sha(File(got, f.name).readBytes())) }
    @Test fun declined() { val port = door { s -> val i: InputStream = BufferedInputStream(s.getInputStream()); Round.line(i); Round.headers(i); i.skip(100000); s.getOutputStream().write("HTTP/1.1 403 No\r\nContent-Length: 2\r\n\r\n{}".toByteArray()); Thread.sleep(200) }
        val r = round(make("a.jpg", 100_000, 9), make("b.jpg", 10, 10)); r.push({ Net(Socket("127.0.0.1", port)) }, "x", "Me", "id", 10); assertTrue(r.over); assertEquals(0, r.done); assertTrue(r.end!!.contains("did not accept"))
        val s = round(make("c.jpg", 100, 11)); s.push({ throw IOException("no") }, "x", "Me", "id", 1); assertFalse(s.checked); assertTrue(s.over) }
    @Test fun roads() { assertTrue(Lan.local("wlan0") && Lan.local("swlan0") && Lan.local("ap0") && Lan.local("rndis0")); assertFalse(Lan.local("tun0") || Lan.local("rmnet_data1") || Lan.local("lo") || Lan.local("v4-rmnet0")); assertEquals(6, Round.newCode().length) }

    // ── receiving ──
    private fun inbox(yes: Boolean = true) = Inbox(File(dir, "part").apply { mkdirs() }, "My phone", "me1", { "page".toByteArray() }, { _, _, _ -> yes }, { f, n, _ -> val to = Safe.free(File(dir, "in").apply { mkdirs() }, n); assertTrue(f.renameTo(to)); to })
    private fun give(port: Int, t: String, way: String, body: ByteArray = ByteArray(0), only: Int = body.size): Int = Socket("127.0.0.1", port).use { s -> val o = s.getOutputStream(); o.write("$way $t HTTP/1.1\r\nHost: x\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray()); o.write(body, 0, only); o.flush(); if (only < body.size) return 0; Round.line(BufferedInputStream(s.getInputStream()))!!.split(" ")[1].toInt() }
    @Test fun galleryToGallery() { val b = inbox(); val port = door { b.serve(Net(it)) }; assertEquals("SyedPlus", JSONObject(String(ask(port, "/hello").body)).getString("app")); val l = arrayOf(make("ছবি 1.jpg", 300_000, 20), make("film.mov", 90_000_000, 21), make("empty.txt", 0, 22)); val r = round(*l)
        r.push({ Net(Socket("127.0.0.1", port)) }, "x", "Other", "id9", 20); assertTrue(r.end, r.checked); for (f in l) assertArrayEquals(Round.sha(f.readBytes()), Round.sha(File(dir, "in/" + f.name).readBytes())); assertEquals(3, b.gots.count { it.state == Give.ARRIVED }); assertEquals(0, File(dir, "part").list()!!.size) }
    /** a folder arrives as a folder, on a phone and on the MacBook; two files of the same name stay two */
    /** 3.0 drew folders as files: the phone's media list holds rows for folders too, 3 KB each and with no kind. */
    @Test fun foldersAsInMyFiles() { org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone"); val c = org.robolectric.RuntimeEnvironment.getApplication(); val top = Safe.storage.path; val d = File(top, "Pick").apply { deleteRecursively(); mkdirs() }
        fun put(p: String, k: Int) { val f = File(d, p); f.parentFile!!.mkdirs(); f.writeBytes(ByteArray(k)) }; put("Trip/Day 1/Beach/a.jpg", 9000); put("Trip/b.jpg", 500); put("7. Adobe/setup.bin", 700); put("B/deep/note", 5); put("4-2kw.PDF", 3000); put("no ending", 40); put("Album.jpg/x.jpg", 60); put(".hidden/x.txt", 3); File(d, "Empty").mkdirs(); File(d, "Trip/Nothing here").mkdirs(); File(d, "Android/data").mkdirs(); File(d, "Empty").setLastModified(1_000_000_000_000)
        val rows = d.walkTopDown().filter { it != d }.map { listOf(it.path, if (it.isDirectory) 3452L else it.length(), 1_790_000_000L, if (it.isDirectory) null else if (it.name.endsWith("jpg")) "image/jpeg" else if (it.name.endsWith("PDF")) "application/pdf" else "application/octet-stream") }.toList(); assertTrue(rows.count { it[3] == null } >= 9); Rows.has = rows; org.robolectric.Robolectric.setupContentProvider(Rows::class.java, "media")
        val all = AllPage.all(c); assertEquals("only files are files", listOf("4-2kw.PDF", "a.jpg", "b.jpg", "no ending", "note", "setup.bin", "x.jpg"), all.map { it.name }.sorted())
        val l = AllPage.content(d.path)!!; assertEquals(listOf("7. Adobe", "Album.jpg", "Android", "B", "Empty", "Trip"), l.filter { it.folder }.map { it.name }.sorted()); assertEquals(listOf("4-2kw.PDF", "no ending"), l.filter { !it.folder }.map { it.name }.sorted())
        val m = l.associateBy { it.name }; assertEquals(0, m["Empty"]!!.items); assertEquals(1_000_000_000_000, m["Empty"]!!.time); assertEquals(3, m["Trip"]!!.items); assertEquals(1, m["7. Adobe"]!!.items); assertEquals(3000L, m["4-2kw.PDF"]!!.size)
        assertEquals(listOf("Day 1" to true, "Nothing here" to true, "b.jpg" to false), AllPage.content(d.path + "/Trip")!!.map { it.name to it.folder }.sortedBy { it.first }); assertEquals(emptyList<AllPage.F>(), AllPage.content(d.path + "/Empty")); assertNull(AllPage.content(d.path + "/not there"))
        val b = AllPage.below(d.path) { true }!!; assertEquals(d.walkTopDown().onEnter { !it.name.startsWith(".") }.filter { it != d }.map { it.path to it.isDirectory }.toSet(), b.map { it.path to it.folder }.toSet()); assertEquals(3, b.first { it.name == "Trip" }.items); assertEquals(0, b.first { it.name == "Nothing here" }.items); assertNull(AllPage.below(d.path) { false })
        for (n in listOf("Trip", "Empty", "B", "Album.jpg")) { val (x, _) = AllPage.inside(listOf(File(d, n))); val s = AllPage.measure(d.path + "/" + n) { true }!!; assertEquals("$n: what is counted is what goes", x.size to x.sumOf { it.length() }, s.count to s.size) }; d.deleteRecursively() }
    @Test fun foldersStayFolders() { val d = File(dir, "Trip/Day 1").apply { mkdirs() }; File(dir, "Trip/.x").mkdirs(); File(dir, "Trip/.x/no").writeText("no"); File(dir, "Trip/a.txt").writeText("one"); File(d, "a.txt").writeText("two"); val (l, at) = AllPage.inside(listOf(File(dir, "Trip"))); assertEquals(listOf("Trip", "Trip/Day 1"), at.values.sorted())
        fun r(): Round { return Round(l, "Test phone", { "page".toByteArray() }, place = { at[it.path] ?: "" }) }; val b = Inbox(File(dir, "part").apply { mkdirs() }, "My phone", "me1", { "page".toByteArray() }, { _, _, _ -> true }, { f, n, _ -> val to = File(dir, "in/$n"); to.parentFile!!.mkdirs(); assertTrue(f.renameTo(to)); to }); val port = door { b.serve(Net(it)) }
        val p = r(); p.push({ Net(Socket("127.0.0.1", port)) }, "x", "Other", "id9", 20); assertTrue(p.checked); assertEquals("one", File(dir, "in/Trip/a.txt").readText()); assertEquals("two", File(dir, "in/Trip/Day 1/a.txt").readText())
        assertEquals("x/y/", Inbox.places("../x/./..\\y")); assertEquals("", Inbox.places("..")); val home = gallery("mac9"); val to = home.path + "/Downloads/Gallery"; val c = computer(home, pieces = true); val m = r(); m.haul("Mac", { way(c) }, to, pause = 20); assertEquals("done", m.end); assertEquals("one", File(to, "Trip/a.txt").readText()); assertEquals("two", File(to, "Trip/Day 1/a.txt").readText())
        val s = File(dir, "Trip"); val f = AllPage.folders(listOf(AllPage.F("/storage/emulated/9/A/B/x.jpg", 5, 7), AllPage.F("/storage/emulated/9/A/y.jpg", 6, 3))).associateBy { it.path }; assertEquals(2, f["/storage/emulated/9/A"]!!.count); assertEquals(11L, f["/storage/emulated/9/A"]!!.size); assertEquals(1, f["/storage/emulated/9/A/B"]!!.count); assertTrue(s.isDirectory); assertEquals(listOf("a", "B", "part 2", "part 10"), listOf("part 10", "B", "part 2", "a").sortedWith { x, y -> AllPage.names(x, y) }) }
    @Test fun receiverSaysNo() { val b = inbox(false); val port = door { b.serve(Net(it)) }; val r = round(make("a.jpg", 100_000, 23)); r.push({ Net(Socket("127.0.0.1", port)) }, "x", "Other", "id9", 10); assertEquals(0, r.done); assertTrue(r.end!!, r.end!!.contains("did not accept")); assertFalse(File(dir, "in").exists()) }
    @Test fun browserSends() { val b = inbox(); val port = door { b.serve(Net(it)) }; val k = "?k=" + b.code; val f = make("a b.mp4", 9_500_000, 24); val all = f.readBytes(); assertEquals(403, ask(port, "/info").code); val new = "/new$k&name=" + Round.enc("../../a b.mp4") + "&size=${all.size}&time=5"
        val u = JSONObject(String(ask(port, new, "POST").body)).getString("u")
        fun piece(c: Int) = all.copyOfRange(c * Round.PIECE, minOf(all.size, (c + 1) * Round.PIECE))
        fun put(c: Int, sum: String = Round.hex(Round.sha(piece(c))), only: Int = piece(c).size) = give(port, "/piece$k&u=$u&c=$c&sum=$sum", "PUT", piece(c), only)
        assertEquals(200, put(2)); assertEquals(0, put(0, only = 1_000_000)); assertEquals(409, put(1, "00")); assertEquals(409, ask(port, "/end$k&u=$u", "POST").code); assertEquals("[2]", JSONObject(String(ask(port, new, "POST").body)).getJSONArray("have").toString()); assertEquals(200, put(0)); assertEquals(200, put(1)); assertEquals(200, ask(port, "/end$k&u=$u", "POST").code)
        assertArrayEquals(all, File(dir, "in/a b.mp4").readBytes()); assertTrue(JSONObject(String(ask(port, new, "POST").body)).getBoolean("done")); b.close("x"); assertTrue(try { ask(port, "/info$k"); false } catch (_: Exception) { true }) }
    @Test fun cleanNames() { assertEquals("a.jpg", Inbox.clean("../../x/a.jpg")); assertEquals("hidden", Inbox.clean("..hidden")); assertEquals("File", Inbox.clean("")); assertEquals("a_b.txt", Inbox.clean("a:b.txt")); assertTrue(Inbox.clean("x".repeat(300) + ".jpeg").let { it.length < 90 && it.endsWith(".jpeg") }) }

    // ── the MacBook ──
    /** answers the way SyedPlus does on a Mac: 6 numbers give a key, files lie in folders */
    private fun computer(home: File, broken: Int = -1, pieces: Boolean = false, forget: Boolean = false, wrong: Boolean = false): Int { var seen = 0; val jobs = java.util.concurrent.ConcurrentHashMap<String, java.util.TreeMap<Long, Long>>(); val names = java.util.concurrent.ConcurrentHashMap<String, String>(); var forgot = !forget; return door { s -> val i = BufferedInputStream(s.getInputStream()); val l = Round.line(i)!!.split(" "); val h = Round.headers(i); val q = Round.query(l[1]); val size = h["content-length"]?.toLong() ?: 0L; val len = minOf(size, 9_999_999L).toInt(); val o = s.getOutputStream()
        fun say(c: Int, b: ByteArray) { o.write("HTTP/1.1 $c X\r\nContent-Length: ${b.size}\r\n\r\n".toByteArray()); o.write(b); o.flush() }; fun json(j: JSONObject) { say(200, j.toString().toByteArray()) }; val path = l[1].substringBefore('?')
        if (path == "/api/pair") { java.io.DataInputStream(i).readFully(ByteArray(len)); if (q["k"] == "123456") json(JSONObject().put("token", "key&1").put("mac", "Shad Mac").put("home", home.path)) else say(403, "{}".toByteArray()); return@door }
        if (q["t"] != "key&1") { say(403, "{}".toByteArray()); return@door }
        // the real one keeps its folders closed to a request that does not say this (cause of "It did not work", Dec 26 2026)
        if (path != "/api/app/version" && q["files"] != "1") { say(403, "Browsing this Mac from the phone is turned off".toByteArray()); return@door }
        when (path) { "/api/app/version" -> json(JSONObject().put("version", "8.4"))
            "/api/fs" -> { val d = File(q["path"]!!); if (!d.isDirectory) json(JSONObject().put("error", "no such folder")) else json(JSONObject().put("path", d.path).put("items", org.json.JSONArray().apply { d.listFiles()!!.forEach { put(JSONObject().put("name", it.name).put("dir", it.isDirectory).put("size", it.length()).put("mtime", it.lastModified() / 1000.0)) } })) }
            "/api/mkdir" -> { val b = ByteArray(len); java.io.DataInputStream(i).readFully(b); val j = JSONObject(String(b)); File(j.getString("dir"), j.getString("name")).mkdirs(); json(JSONObject().put("ok", true)) }
            "/api/caps" -> json(JSONObject().apply { if (pieces) put("pieces", true) })
            "/api/hash" -> json(JSONObject().put("sha256", hash(File(q["path"]!!))))
            "/api/upload/end" -> { val b = ByteArray(len); java.io.DataInputStream(i).readFully(b); val j = JSONObject(String(b)); val id = j.getString("job"); val have = synchronized(this) { if (!forgot) { forgot = true; jobs[id]?.let { it.remove(it.firstKey()) } }; jobs[id]?.toMap() ?: emptyMap() }; val (nm, all) = names[id]?.let { it.substringBefore('/') to it.substringAfter('/').toLong() } ?: ("" to 0L)
                val part = File(home, id); if (j.optBoolean("drop")) { part.delete(); json(JSONObject().put("ok", true)); return@door }; val miss = org.json.JSONArray(); var at = 0L; for ((x, n) in have.toSortedMap()) { if (x > at) miss.put(org.json.JSONArray(listOf(at, x - at))); at = x + n }; if (at < all) miss.put(org.json.JSONArray(listOf(at, all - at)))
                if (miss.length() > 0) json(JSONObject().put("ok", false).put("missing", miss)) else { part.renameTo(File(home, "Downloads/Gallery/$nm")); json(JSONObject().put("ok", true).put("name", nm).put("size", all)) } }
            "/api/upload" -> { val k = synchronized(this) { ++seen }
                q["job"]?.let { id -> val at = q["at"]!!.toLong(); names[id] = q["name"] + "/" + q["size"]; val md = java.security.MessageDigest.getInstance("SHA-256"); var n = 0L; val b = ByteArray(1 shl 18); java.io.RandomAccessFile(File(home, id), "rw").use { f -> f.setLength(maxOf(f.length(), at + size)); f.seek(at); while (n < size) { if (k == broken && n > size / 2) { s.close(); return@door }; val m = i.read(b, 0, minOf(b.size.toLong(), size - n).toInt()); if (m < 0) return@door; md.update(b, 0, m); if (q["size"]!!.toLong() < 1_000_000_000L) f.write(b, 0, m); n += m } }
                    synchronized(this) { jobs.getOrPut(id) { java.util.TreeMap() }[at] = size }; json(JSONObject().put("ok", true).put("sha256", if (wrong) "0" else Round.hex(md.digest()))); return@door }
                if (size > 1_000_000_000L) { var n = 0L; val b = ByteArray(1 shl 20); while (n < size) { val m = i.read(b, 0, minOf(b.size.toLong(), size - n).toInt()); if (m < 0) return@door; n += m }; java.io.RandomAccessFile(File(q["dir"]!!, q["name"]!!), "rw").use { it.setLength(n) }; json(JSONObject().put("ok", true)); return@door }; var left = len; val f = File(q["dir"]!!, q["name"]!!); f.outputStream().use { w -> val b = ByteArray(65536); while (left > 0) { if (k == broken && left < len / 2) { s.close(); f.delete(); return@door }; val n = i.read(b, 0, minOf(left, b.size)); if (n < 0) return@door; w.write(b, 0, n); left -= n } }; json(JSONObject().put("ok", true)) }
            "/api/file" -> { val b = File(q["path"]!!).readBytes(); if (q["path"]!!.endsWith(".chunked")) { o.write("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray()); for (p in b.toList().chunked(70_000)) { o.write((Integer.toHexString(p.size) + "\r\n").toByteArray()); o.write(p.toByteArray()); o.write("\r\n".toByteArray()) }; o.write("0\r\n\r\n".toByteArray()); o.flush() } else say(200, b) }
            else -> say(404, ByteArray(0)) } } }
    @Test fun toTheMacAndBack() { val home = File(dir, "mac").apply { File(this, "Downloads").mkdirs() }; val port = computer(home, 2); fun talk(k: String): MacTalk { return MacTalk(k) { Net(Socket("127.0.0.1", port)) } }
        assertNull(talk("").pair("111111", "Me")); val j = talk("").pair("123456", "Me")!!; assertEquals("Shad Mac", j.getString("mac")); assertFalse(talk("x").here()); val t = talk(j.getString("token")); assertTrue(t.here())
        val down = home.path + "/Downloads"; try { t.folder("$down/Gallery"); fail() } catch (_: IOException) { }; t.make(down, "Gallery"); val at = "$down/Gallery"; File(at, "one two&3.jpg").writeText("old")
        val l = arrayOf(make("one two&3.jpg", 300_000, 21), make("film ঢাকা.mov", 9_000_000, 22), make("empty.txt", 0, 23)); val r = round(*l); r.haul("Mac", { t }, at, pause = 20)
        assertEquals("done", r.end); assertEquals(3, r.done); assertTrue(r.checked); assertEquals("old", File(at, "one two&3.jpg").readText()); assertArrayEquals(l[0].readBytes(), File(at, "one two&3 (1).jpg").readBytes()); assertArrayEquals(l[1].readBytes(), File(at, "film ঢাকা.mov").readBytes())
        val x = t.folder(at).first { it.name.startsWith("film") }; val to = File(dir, "back"); var n = 0L; t.take(x.path, x.size, to) { n += it }; assertEquals(9_000_000L, n); assertArrayEquals(l[1].readBytes(), to.readBytes())
        File(at, "a.chunked").writeBytes(l[0].readBytes()); t.take("$at/a.chunked", 300_000, to) { }; assertArrayEquals(l[0].readBytes(), to.readBytes()); try { t.take("$at/a.chunked", 300_001, to) { }; fail() } catch (_: IOException) { } }

    private fun hash(f: File): String { val md = java.security.MessageDigest.getInstance("SHA-256"); f.inputStream().use { i -> val b = ByteArray(1 shl 20); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }; return Round.hex(md.digest()) }
    private fun gallery(n: String) = File(dir, n).apply { File(this, "Downloads/Gallery").mkdirs() }
    private fun way(port: Int) = MacTalk("key&1") { Net(Socket("127.0.0.1", port)) }
    /** three lines, one of them breaks in the middle, the network goes for a while, and the app there forgets a piece: the film is whole and the same */
    @Test fun aBreakCostsOnlyOnePiece() { val home = gallery("mac3"); val at = home.path + "/Downloads/Gallery"; val port = computer(home, 4, pieces = true, forget = true); val f = make("film ঢাকা.mov", 21_000_000, 41); val g = make("a.jpg", 200_000, 42); val r = round(f, g); var asked = 0
        r.haul("Mac", { if (++asked in 2..4) null else way(port) }, at, pause = 20, big = 2_000_000); assertEquals("done", r.end); assertTrue(r.checked); assertTrue(asked > 4); assertArrayEquals(f.readBytes(), File(at, f.name).readBytes()); assertArrayEquals(g.readBytes(), File(at, "a.jpg").readBytes()); assertEquals(21_200_000L, r.sent) }
    /** nothing may be offered for deleting when the copy is another one, or when the way did not come back */
    @Test fun onlyASameCopyCounts() { val home = gallery("mac4"); val at = home.path + "/Downloads/Gallery"; val r = round(make("x.mov", 5_000_000, 43)); val port = computer(home, pieces = true, wrong = true); r.haul("Mac", { way(port) }, at, pause = 1, big = 2_000_000); assertEquals(0, r.done); assertEquals(Give.FAILED, r.gives[0].state); assertEquals(0, File(at).list()!!.size)
        val q = round(make("y.mov", 5_000_000, 44)); var n = 0; val p2 = computer(gallery("mac5"), 2, pieces = true); q.haul("Mac", { if (n++ == 0) way(p2) else null }, File(dir, "mac5").path + "/Downloads/Gallery", patience = 200, pause = 10, big = 2_000_000); assertEquals(0, q.done); assertTrue(q.end!!, q.end!!.contains("did not come back")) }

    /** a whole film: more than 2 GB, so no number may be too small for it */
    @Test fun aLongFilmReachesTheMac() { val home = File(dir, "mac2").apply { File(this, "Downloads/Gallery").mkdirs() }; val port = computer(home, pieces = true); val at = home.path + "/Downloads/Gallery"; val t = MacTalk("key&1") { Net(Socket("127.0.0.1", port)) }
        val f = File(dir, "movie.mkv"); java.io.RandomAccessFile(f, "rw").use { it.setLength(2_600_000_000L) }; val r = round(f); r.haul("Mac", { t }, at, pause = 20)
        assertEquals("done", r.end); assertTrue(r.checked); assertEquals(2_600_000_000L, r.moved.get()); assertEquals(2_600_000_000L, File(at, "movie.mkv").length()); f.delete() }
    @Test fun aRefusalSaysWhy() { com.shad.syed.core.Api.init(org.robolectric.RuntimeEnvironment.getApplication()); assertTrue(Mac.reason(MacTalk.No(403, "x")).contains("refused")); assertTrue(Mac.reason(IOException("timed out")).contains("timed out")) }
    @Test fun aClearedHistoryKeepsTheFiles() { val c = org.robolectric.RuntimeEnvironment.getApplication(); val a = make("a.jpg", 10, 31); val b = make("b.jpg", 20, 32); assertEquals(2, Past.left(c, "x", listOf(a, b)).size); Past.clear(c, "x", listOf(a, b)); assertEquals(0, Past.left(c, "x", listOf(a, b)).size); assertTrue(a.isFile && b.isFile)
        val d = make("d.jpg", 5, 33); assertEquals(listOf(d), Past.left(c, "x", listOf(a, b, d))); Past.came(c, d, 77); assertEquals(77L, Past.times(c)[d.path]) }
}

/** the phone's media list as it is on a real phone: with rows for folders */
class Rows : android.content.ContentProvider() {
    companion object { @Volatile var has: List<List<Any?>> = emptyList() }
    override fun onCreate() = true
    override fun query(u: android.net.Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor { val c = android.database.MatrixCursor(p!!); for (r in has) c.addRow(p.map { when (it) { "_data" -> r[0]; "_size" -> r[1]; "date_modified" -> r[2]; "mime_type" -> r[3]; else -> null } }); return c }
    override fun getType(u: android.net.Uri): String? = null
    override fun insert(u: android.net.Uri, v: android.content.ContentValues?): android.net.Uri? = null
    override fun delete(u: android.net.Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
}
