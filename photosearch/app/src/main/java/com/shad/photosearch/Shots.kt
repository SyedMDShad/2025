package com.shad.photosearch

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face as Seen
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.shad.syed.core.*
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** What the owner had chosen when the button was pressed. */
class Wish(val style: Style, val look: Look3?, val sticker: Sticker?, val square: Boolean, /** the background becomes soft here, not in the camera */ val portrait: Boolean) { val plain get() = style.plain && !square && !portrait }

/** Finishes the photos behind the camera, one after the other, so the button is free again at once. */
object Shots {
    private val line = Executors.newSingleThreadExecutor(); val waiting = java.util.concurrent.atomic.AtomicInteger()
    fun dir(c: Context) = File(c.filesDir, "shots").apply { mkdirs() }
    fun next(c: Context) = File(dir(c), "shot-${System.nanoTime()}.jpg")
    /** [l] are the takes of one moment; the best one is kept */
    fun finish(c: Context, l: List<File>, o: Wish, done: (Uri?) -> Unit) { val app = c.applicationContext; waiting.incrementAndGet(); line.execute { val f = if (l.size > 1) try { best(app, l) } catch (x: Throwable) { android.util.Log.e("SyedGallery", "best", x); l[0] } else l[0]
        val u = try { if (o.plain || Build.VERSION.SDK_INT < 33) keep(app, f) else try { val x = work(app, f, o); keep(app, x).also { x.delete() } } catch (x: Throwable) { android.util.Log.e("SyedGallery", "photo", x); keep(app, f) } } catch (x: Throwable) { android.util.Log.e("SyedGallery", "keep", x); null }
        if (u != null) l.forEach { it.delete() }; waiting.decrementAndGet(); ui { done(u) } } }
    /** photos that were not finished because the phone closed the app: they come into the gallery as they are */
    fun rescue(c: Context) { val app = c.applicationContext; val old = dir(app).listFiles()?.filter { it.name.startsWith("shot-") && System.currentTimeMillis() - it.lastModified() > 60_000 && it.length() > 0 } ?: return; if (old.isNotEmpty() && waiting.get() == 0) line.execute { for (f in old) try { if (keep(app, f) != null) f.delete() } catch (_: Throwable) { } } }

    @androidx.annotation.RequiresApi(33)
    private fun work(c: Context, f: File, o: Wish): File { var b = Tools.load(c, Uri.fromFile(f), 8200).copy(Bitmap.Config.ARGB_8888, false); if (o.square) { val s = minOf(b.width, b.height); b = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s) }
        fun all(p: Bitmap): Bitmap { var x = p; if (!o.style.plain) { val m = if (o.style.faces) places(x, o.style.fine) else null; val pic = o.sticker?.takeIf { it.whole || m?.main != null }?.let { Pack.art(c, it, 1400) }; if (!o.style.plainPicture || pic != null) x = Darkness.lens(x, o.style, o.look, m, if (pic == null) null else o.sticker, pic) }; if (o.portrait) soft(x)?.let { x = it }; return x }
        val out = try { all(b) } catch (x: Throwable) { if (maxOf(b.width, b.height) <= 4096) throw x; val k = 4096f / maxOf(b.width, b.height); all(Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)) }
        val to = File(dir(c), "done-${System.nanoTime()}.jpg"); FileOutputStream(to).use { if (!out.compress(Bitmap.CompressFormat.JPEG, 96, it)) error("not written"); it.fd.sync() }; tags(f, to); return to }
    private fun places(b: Bitmap, fine: Boolean): FaceMap? { val k = scale(b); val w = b.width * k; val h = b.height * k; return FaceMap.of(heads(b, false, fine), w, h, false)?.on(b.width.toFloat(), b.height.toFloat()) }
    private fun scale(b: Bitmap) = minOf(1f, 1600f / maxOf(b.width, b.height))
    /** faces in a copy of at most 1600 pixels */
    private fun heads(b: Bitmap, moods: Boolean, lines: Boolean = false): List<Seen> { val k = scale(b); val s = if (k < 1f) Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true) else b; val d = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(if (lines) 0.1f else 0.05f).apply { if (lines) setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL); if (moods) setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) }.build()); return try { Tasks.await(d.process(InputImage.fromBitmap(s, 0)), 15, TimeUnit.SECONDS) } catch (_: Exception) { emptyList() } finally { d.close() } }
    @androidx.annotation.RequiresApi(33)
    private fun soft(b: Bitmap): Bitmap? { val k = minOf(1f, 1200f / maxOf(b.width, b.height)); val s = Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true); val g = com.google.mlkit.vision.segmentation.Segmentation.getClient(com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions.Builder().setDetectorMode(com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        val m = try { val r = Tasks.await(g.process(InputImage.fromBitmap(s, 0)), 20, TimeUnit.SECONDS); PersonMask.of(r.buffer, r.width, r.height) } finally { g.close() } ?: return null; return Darkroom(b, m).render(Edit().apply { person[Edit.BLUR] = 0.6f }) }

    /** open eyes and a smile count most, then sharpness */
    private fun best(c: Context, l: List<File>): File { val s = l.map { f -> val b = Tools.load(c, Uri.fromFile(f), 1600).copy(Bitmap.Config.ARGB_8888, false); val h = heads(b, true); val mood = if (h.isEmpty()) 0f else h.map { x -> minOf(x.leftEyeOpenProbability ?: 0.5f, x.rightEyeOpenProbability ?: 0.5f).coerceAtLeast(0f) * 2 + (x.smilingProbability ?: 0f).coerceAtLeast(0f) }.average().toFloat(); mood to sharp(b) }
        val top = s.maxOf { it.second }.coerceAtLeast(0.0001f); return l[s.indices.maxByOrNull { s[it].first + s[it].second / top }!!] }
    /** how strong the fine edges are */
    fun sharp(b: Bitmap): Float { val w = 320; val h = maxOf(8, 320 * b.height / b.width); val x = Bitmap.createScaledBitmap(b, w, h, true); val p = IntArray(w * h); x.getPixels(p, 0, w, 0, 0, w, h); fun g(i: Int) = ((p[i] shr 16 and 255) * 3 + (p[i] shr 8 and 255) * 6 + (p[i] and 255)) / 10
        var s = 0L; for (yy in 1 until h - 1) for (xx in 1 until w - 1) { val i = yy * w + xx; s += abs(4 * g(i) - g(i - 1) - g(i + 1) - g(i - w) - g(i + w)) }; return s.toFloat() / ((w - 2) * (h - 2)) }

    private val TAGS = arrayOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_DIGITIZED, ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE)
    private fun tags(from: File, to: File) { try { val a = ExifInterface(from.path); val b = ExifInterface(to.path); for (t in TAGS) a.getAttribute(t)?.let { b.setAttribute(t, it) }; b.saveAttributes() } catch (_: Exception) { } }
    /** beside the photos of the phone's own camera */
    private fun keep(c: Context, f: File): Uri? { if (f.length() == 0L) error("empty"); val r = c.contentResolver; val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US).format(java.util.Date())}.jpg"); put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg"); put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/Camera"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val u = r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) ?: return null; try { r.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }; r.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); return u } catch (x: Exception) { r.delete(u, null, null); throw x } }
}
