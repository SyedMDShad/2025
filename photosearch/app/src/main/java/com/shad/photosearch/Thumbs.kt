package com.shad.photosearch

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.util.Size
import com.bumptech.glide.Glide
import com.bumptech.glide.Priority
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.signature.ObjectKey

/** A small picture for the grid. Android keeps one ready for every photo and video, so a 200 megapixel photo is never opened just to fill a small square. */
class Thumb(val uri: Uri, val stamp: String) { override fun equals(other: Any?) = other is Thumb && other.uri == uri && other.stamp == stamp; override fun hashCode() = uri.hashCode() * 31 + stamp.hashCode() }

class ThumbLoader(private val r: ContentResolver) : ModelLoader<Thumb, Bitmap> {
    override fun handles(m: Thumb) = true
    override fun buildLoadData(m: Thumb, w: Int, h: Int, o: Options) = ModelLoader.LoadData(ObjectKey("${m.uri}#${m.stamp}"), object : DataFetcher<Bitmap> {
        private val stop = CancellationSignal()
        override fun loadData(p: Priority, back: DataFetcher.DataCallback<in Bitmap>) { try { back.onDataReady(r.loadThumbnail(m.uri, Size(512, 512), stop)) } catch (e: Exception) { back.onLoadFailed(e) } }
        override fun cleanup() {}
        override fun cancel() = stop.cancel()
        override fun getDataClass() = Bitmap::class.java
        override fun getDataSource() = DataSource.LOCAL })
    class Factory(private val c: Context) : ModelLoaderFactory<Thumb, Bitmap> { override fun build(f: MultiModelLoaderFactory): ModelLoader<Thumb, Bitmap> = ThumbLoader(c.contentResolver); override fun teardown() {} }
    companion object { fun plug(c: Context) { Glide.get(c).registry.prepend(Thumb::class.java, Bitmap::class.java, Factory(c.applicationContext)).prepend(Heic::class.java, Bitmap::class.java, HeicLoader.Factory(c.applicationContext)) } }
}
/** An iPhone picture (HEIC). Android's own reader opens it, which also knows which way is up. */
data class Heic(val uri: Uri, val stamp: String, val max: Int)
class HeicLoader(private val c: Context) : ModelLoader<Heic, Bitmap> {
    override fun handles(m: Heic) = true
    override fun buildLoadData(m: Heic, w: Int, h: Int, o: Options) = ModelLoader.LoadData(ObjectKey("${m.uri}#${m.stamp}#${m.max}"), object : DataFetcher<Bitmap> {
        override fun loadData(p: Priority, back: DataFetcher.DataCallback<in Bitmap>) { try { back.onDataReady(Tools.load(c, m.uri, m.max)) } catch (e: Throwable) { back.onLoadFailed(Exception(e)) } }
        override fun cleanup() {}
        override fun cancel() {}
        override fun getDataClass() = Bitmap::class.java
        override fun getDataSource() = DataSource.LOCAL })
    class Factory(private val c: Context) : ModelLoaderFactory<Heic, Bitmap> { override fun build(f: MultiModelLoaderFactory): ModelLoader<Heic, Bitmap> = HeicLoader(c); override fun teardown() {} }
}
val Media.heic get() = !video && (mime.contains("heic") || mime.contains("heif") || name.endsWith(".heic", true) || name.endsWith(".heif", true))
/** what to load for the full screen */
fun Media.full(): Any = if (heic) Heic(uri, "$modified-$size", 3600) else uri
fun Media.thumb(): Any = if (uri.scheme == "content" && uri.authority == "media") Thumb(uri, "$modified-$size") else if (heic) Heic(uri, "$modified-$size", 512) else uri
