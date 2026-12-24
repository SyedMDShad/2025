package bd.shad.madrasa.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily

/** What only a phone can do. The test bench has its own, quiet version. */
interface Platform {
    val versionName: String
    val sans: FontFamily
    val serif: FontFamily
    fun toast(msg: String)
    fun call(phone: String)
    fun sms(phones: List<String>, text: String)
    fun share(text: String)
    fun print(name: String, html: String, landscape: Boolean)
    /** Opens the photo picker; the name of the saved photo arrives in [Picked] under [key]. */
    fun pickPhoto(key: String)
    /** A saved photo at about this size, or null. Slow: call it off the main thread. */
    fun photo(name: String, px: Int): ImageBitmap?
    fun poster(f: Map<String, String>, width: Int): ImageBitmap?
    fun seal(f: Map<String, String>, width: Int): ImageBitmap?
    /** what: png, pdf, share or print */
    fun picture(kind: String, f: Map<String, String>, what: String)
    fun saveBackup()
    fun openBackup()
    fun chooseFolder()
    val folderName: String
    val update: UpdateInfo
    fun checkUpdate(byHand: Boolean)
    fun installUpdate()
    fun open(url: String)
}
data class UpdateInfo(val ready: String = "", val progress: Float = -1f, val busy: Boolean = false, val msg: String = "")

lateinit var P: Platform
