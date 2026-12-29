package bd.shad.cctv

import java.time.LocalDateTime

data class DevInfo(val name: String, val model: String, val fullSerial: String, val serial: String, val mac: String, val firmware: String)

data class Seg(val start: LocalDateTime, val end: LocalDateTime, val uri: String) {
    /** Size in bytes of the recorder's file holding this piece, when the recorder says it. */
    val size: Long get() = Regex("[?&]size=(\\d+)", RegexOption.IGNORE_CASE).find(uri)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
}

/** An open download and the request form that worked, so the same form can be asked again (for example from a byte offset). */
class DlOpen(val resp: HttpResp, val uri: String, val method: String)

sealed class Login {
    object Ok : Login()
    data class Wrong(val triesLeft: Int?, val lockedMin: Int?) : Login()
    data class Fail(val msg: String) : Login()
}
