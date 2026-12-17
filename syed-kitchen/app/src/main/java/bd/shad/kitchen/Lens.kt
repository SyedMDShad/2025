package bd.shad.kitchen

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * Barcode scanning and label reading, both done on the phone.
 * The barcode scanner is Google's own scanner screen, so the app needs no camera permission.
 */
object Lens {
    sealed class Scan {
        data class Code(val value: String) : Scan()
        data object Cancelled : Scan()
        data class Failed(val why: String) : Scan()
    }

    suspend fun scanBarcode(ctx: Context): Scan = runCatching {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_ITF)
            .build()
        val b = GmsBarcodeScanning.getClient(ctx, opts).startScan().await()
        val v = b?.rawValue?.trim().orEmpty()
        if (v.isEmpty()) Scan.Cancelled else Scan.Code(v)
    }.getOrElse { e ->
        val m = e.message.orEmpty()
        when {
            e is kotlinx.coroutines.CancellationException || m.contains("cancel", true) -> Scan.Cancelled
            m.contains("download", true) || m.contains("module", true) ->
                Scan.Failed("The scanner is still being set up by Google Play services. Try again in a minute, with internet on.")
            else -> Scan.Failed("The scanner could not start. You can type the barcode number instead.")
        }
    }

    /** Reads the text on a photo of a label. Returns null when nothing could be read. */
    suspend fun readText(ctx: Context, uri: Uri): String? = runCatching {
        val img = InputImage.fromFilePath(ctx, uri)
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try { client.process(img).await().text.trim().ifBlank { null } } finally { client.close() }
    }.getOrNull()
}
