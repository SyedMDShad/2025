package com.shad.photosearch

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** the app is removed and comes back: nothing may have to be read again */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = android.app.Application::class)
class BackupTest {
    private val c: Context get() = org.robolectric.RuntimeEnvironment.getApplication()
    private fun fill(d: Db, from: Int, n: Int) { val l = d.listing(); for (i in 0 until n) l.found("content://media/external/images/media/${from + i}", "IMG_$i.jpg", "DCIM/Camera/", "image/jpeg", 1000L + i, 5000L + i); l.save(true) }
    @Test fun comesBack() { com.shad.syed.core.Api.init(c); val a = Db(c, "old.db"); fill(a, 100, 30); for (x in a.pending("en", 50)) a.setLatin(x.id, "word${x.uri.substringAfterLast('/')}", true, false); val f = File(c.cacheDir, "snap.db"); a.writableDatabase.execSQL("VACUUM INTO '${f.path}'"); assertTrue(f.length() > 0)
        val old = android.database.sqlite.SQLiteDatabase.openDatabase(f.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
        // the phone gave other numbers to the pictures, and half of them were listed already
        val b = Db(c, "new.db"); fill(b, 900, 15); assertEquals(30, Backup.docs(b.writableDatabase, old)); fill(b, 900, 30); assertEquals(0, b.count("en=0 AND gone=0")); assertEquals(30, b.count("en=1 AND gone=0")); assertEquals("content://media/external/images/media/907", b.search("word107")[0].uri)
        // the same numbers as before
        val e = Db(c, "same.db"); Backup.docs(e.writableDatabase, old); fill(e, 100, 30); assertEquals(30, e.count("en=1 AND gone=0")); assertEquals(1, e.search("word107").size); old.close() }
    @Test fun wholeWay() { com.shad.syed.core.Api.init(c); com.shad.syed.core.Api.sp = c.getSharedPreferences("mp", 0) /* not the one of a test that ran before */; val d = File(c.cacheDir, "hidden"); Backup.place = { d }; val db = Db.get(c); fill(db, 1, 20); for (x in db.pending("en", 50)) db.setLatin(x.id, "hello", true, false); com.shad.syed.core.Api.sp.edit().putString("look_id", "neon").putString("pin_sum", "secret").apply(); Backup.after(c)
        assertTrue(File(d, "index.db").length() > 0); assertTrue(File(d, "faces.db").length() > 0); assertFalse(File(d, "settings.json").readText().contains("secret")); assertFalse("not twice", Backup.back(c))
        db.writableDatabase.execSQL("DELETE FROM docs"); com.shad.syed.core.Api.sp.edit().clear().commit(); assertTrue(Backup.back(c)); assertEquals(20, db.count("en=1")); assertEquals("neon", com.shad.syed.core.Api.sp.getString("look_id", "")) }
}
