package bd.shad.health

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Copies photos of prescriptions and reports into the app, a little smaller so they don't fill the phone. */
object Photos {
    private val cache = LruCache<String, Bitmap>(24)

    fun import(ctx: Context, uri: Uri): String? = runCatching {
        val st = Store.get(ctx)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 2400) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rot = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        val turned = if (rot != 0) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true) else bmp
        val name = "p_" + System.currentTimeMillis() + "_" + newId().take(6) + ".jpg"
        File(st.photoDir, name).outputStream().use { turned.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        name
    }.onFailure { Log.e(TAG, "photo import failed", it) }.getOrNull()

    fun file(ctx: Context, name: String) = File(Store.get(ctx).photoDir, name)

    fun load(ctx: Context, name: String, maxSide: Int): Bitmap? {
        val key = "$name@$maxSide"
        cache.get(key)?.let { return it }
        val f = file(ctx, name)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        cache.put(key, b)
        return b
    }
}

@Composable
fun PhotoImage(name: String, modifier: Modifier = Modifier, maxSide: Int = 400, crop: Boolean = true) {
    val ctx = LocalContext.current
    var img by remember(name, maxSide) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(name, maxSide) { img = withContext(Dispatchers.IO) { Photos.load(ctx, name, maxSide)?.asImageBitmap() } }
    val i = img
    if (i != null) Image(i, null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
    else Box(modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)))
}
