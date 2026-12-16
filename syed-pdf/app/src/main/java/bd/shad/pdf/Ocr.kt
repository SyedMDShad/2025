package bd.shad.pdf

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads text from page pictures, fully on the phone.
 * English: Google's on-device reader. Bangla (+ English): Tesseract with the Bangla and English language packs
 * that come inside the app.
 */
object Ocr {
    private val tessLock = Mutex()

    suspend fun read(ctx: Context, bmp: Bitmap, lang: String): String =
        if (lang == "eng") readLatin(bmp) else readTess(ctx, bmp, lang)

    private suspend fun readLatin(bmp: Bitmap): String {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val r = client.process(InputImage.fromBitmap(bmp, 0)).await()
            return r.textBlocks.joinToString("\n\n") { it.text }.trim()
        } finally { client.close() }
    }

    private fun dataDir(ctx: Context): File {
        val root = File(ctx.filesDir, "tess")
        val td = File(root, "tessdata").apply { mkdirs() }
        for (name in listOf("ben.traineddata", "eng.traineddata")) {
            val out = File(td, name)
            val size = try { ctx.assets.openFd("tessdata/$name").use { it.length } } catch (e: Exception) { -1L }
            if (!out.exists() || (size > 0 && out.length() != size)) {
                val tmp = File(td, "$name.part")
                ctx.assets.open("tessdata/$name").use { i -> tmp.outputStream().use { i.copyTo(it) } }
                out.delete(); tmp.renameTo(out)
            }
        }
        return root
    }

    private suspend fun readTess(ctx: Context, bmp: Bitmap, lang: String): String = withContext(Dispatchers.Default) {
        tessLock.withLock {
            val root = dataDir(ctx)
            val api = TessBaseAPI()
            try {
                if (!api.init(root.absolutePath, lang)) error("Bangla reader could not start")
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                // Tesseract reads best with dark text on white around 300 dpi; big phone photos are fine.
                val input = if (bmp.config != Bitmap.Config.ARGB_8888) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
                api.setImage(input)
                val text = api.getUTF8Text().orEmpty()
                if (input != bmp) input.recycle()
                tidy(text)
            } catch (e: Throwable) {
                Log.e(TAG, "tesseract", e); throw e
            } finally { api.recycle() }
        }
    }

    private fun tidy(t: String): String = t.lines().joinToString("\n") { it.trimEnd() }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}
