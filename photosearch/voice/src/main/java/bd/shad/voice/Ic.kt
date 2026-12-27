package bd.shad.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import bd.shad.skin.Skin

/** The signs of this part: thin lines in the look of Gallery, else its own full ones. */
object Ic {
    private val thin get() = Skin.now != null
    val CheckCircle get() = if (thin) Icons.Outlined.CheckCircle else Icons.Rounded.CheckCircle
    val ChevronRight get() = if (thin) Icons.Outlined.ChevronRight else Icons.Rounded.ChevronRight
    val Close get() = if (thin) Icons.Outlined.Close else Icons.Rounded.Close
    val ContentPaste get() = if (thin) Icons.Outlined.ContentPaste else Icons.Rounded.ContentPaste
    val DeleteOutline get() = if (thin) Icons.Outlined.DeleteOutline else Icons.Rounded.DeleteOutline
    val Download get() = if (thin) Icons.Outlined.Download else Icons.Rounded.Download
    val EditNote get() = if (thin) Icons.Outlined.EditNote else Icons.Rounded.EditNote
    val ErrorOutline get() = if (thin) Icons.Outlined.ErrorOutline else Icons.Rounded.ErrorOutline
    val GraphicEq get() = if (thin) Icons.Outlined.GraphicEq else Icons.Rounded.GraphicEq
    val History get() = if (thin) Icons.Outlined.History else Icons.Rounded.History
    val Key get() = if (thin) Icons.Outlined.Key else Icons.Rounded.Key
    val Pause get() = if (thin) Icons.Outlined.Pause else Icons.Rounded.Pause
    val PlayArrow get() = if (thin) Icons.Outlined.PlayArrow else Icons.Rounded.PlayArrow
    val RadioButtonUnchecked get() = if (thin) Icons.Outlined.RadioButtonUnchecked else Icons.Rounded.RadioButtonUnchecked
    val RecordVoiceOver get() = if (thin) Icons.Outlined.RecordVoiceOver else Icons.Rounded.RecordVoiceOver
    val Share get() = if (thin) Icons.Outlined.Share else Icons.Rounded.Share
    val Tune get() = if (thin) Icons.Outlined.Tune else Icons.Rounded.Tune
}
