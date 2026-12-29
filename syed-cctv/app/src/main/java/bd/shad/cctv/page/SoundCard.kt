package bd.shad.cctv

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import bd.shad.look.Tone

/** How much of the background noise goes, 0 to 10. */
@Composable
internal fun SoundCard() {
    var n by remember { mutableIntStateOf(Store.quietLevel()) }
    Glass(Modifier.fillMaxWidth(), pad = 16) {
        Row(Modifier.fillMaxWidth()) {
            Text("Reduce background noise", color = Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (n == 0) "Off" else "Level $n", color = Lime, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(n.toFloat(), { n = Math.round(it) }, valueRange = 0f..10f, steps = 9, onValueChangeFinished = { Store.setQuietLevel(n) },
            colors = SliderDefaults.colors(thumbColor = Tone.fill, activeTrackColor = Tone.fill, inactiveTrackColor = Tone.track, activeTickColor = Tone.fill, inactiveTickColor = Tone.stroke))
        InfoLine("For new downloads and while watching. Voices stay clear up to about level 6.")
    }
}
