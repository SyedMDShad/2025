package bd.shad.pods

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tells the AirPods which presses to hand over to the phone (only the ones the user changed). */
fun applyStemConfig(ctx: Context) {
    val st = Store(ctx)
    fun custom(type: Int) = st.stem(type, 1) != Actions.DEFAULT || st.stem(type, 2) != Actions.DEFAULT
    PodsHub.send(Aap.stemConfig(custom(5), custom(6), custom(7), custom(8)))
}

@Composable
fun ControlsScreen() {
    val ctx = LocalContext.current
    val s by PodsHub.state.collectAsState()
    val st = remember { Store(ctx) }
    val full = s.full
    fun ctl(id: Int, d: Int) = s.controls[id] ?: st.control(id, d)

    Page {
        BigTitle("Controls", if (full) "Changes go straight to your AirPods" else "Most of these need the control channel")
        if (!full) { Pane { Small(noControlsReason(s), color = P.sub) }; Spacer(Modifier.height(4.dp)) }

        Label("Stem buttons")
        var side by remember { mutableIntStateOf(1) }
        Pane(pad = 16.dp) {
            Pills(listOf("Left AirPod", "Right AirPod"), side - 1) { side = it + 1 }
            Spacer(Modifier.height(6.dp))
            var stems by remember { mutableStateOf(0) }
            listOf(5, 6, 7, 8).forEachIndexed { i, type ->
                if (i > 0) Hairline()
                var open by remember { mutableStateOf(false) }
                val cur = remember(side, stems) { st.stem(type, side) }
                NavRow(Actions.pressNames[type]!!, if (cur == Actions.DEFAULT) "Default" else Actions.names[cur], enabled = full) { open = true }
                if (open) ChoiceDialog(Actions.pressNames[type]!! + " · " + (if (side == 1) "left" else "right"), Actions.names, cur,
                    onPick = { st.setStem(type, side, it); stems++; applyStemConfig(ctx) }, onDismiss = { open = false })
            }
            Spacer(Modifier.height(4.dp))
            Small("Default keeps Apple's own action: once play/pause, twice next, three times previous, hold for noise control.", color = P.faint)
        }

        Label("Press and hold cycles through")
        Pane(pad = 16.dp) {
            val mask = ctl(Aap.Id.MODE_CYCLE, Aap.CYCLE_ANC or Aap.CYCLE_TRANSPARENCY or Aap.CYCLE_ADAPTIVE)
            listOf(Aap.CYCLE_OFF to "Off", Aap.CYCLE_ANC to "Noise Cancellation", Aap.CYCLE_TRANSPARENCY to "Transparency", Aap.CYCLE_ADAPTIVE to "Adaptive")
                .forEachIndexed { i, (bit, name) ->
                    if (i > 0) Hairline()
                    val on = mask and bit != 0
                    val count = Integer.bitCount(mask)
                    ToggleRow(name, on = on, enabled = full && !(on && count <= 2)) {
                        val nm = if (it) mask or bit else mask and bit.inv()
                        PodsHub.setControl(ctx, Aap.Id.MODE_CYCLE, nm)
                        if (bit == Aap.CYCLE_OFF && it) PodsHub.setControl(ctx, Aap.Id.ALLOW_OFF, 1)
                    }
                }
            Small("At least two must stay on.", color = P.faint)
        }

        Label("Press speed")
        Pane(pad = 16.dp) {
            Small("Press speed")
            Spacer(Modifier.height(6.dp))
            Pills(listOf("Default", "Slower", "Slowest"), ctl(Aap.Id.PRESS_SPEED, 0).coerceIn(0, 2), full) { PodsHub.setControl(ctx, Aap.Id.PRESS_SPEED, it) }
            Spacer(Modifier.height(14.dp))
            Small("Press and hold duration")
            Spacer(Modifier.height(6.dp))
            Pills(listOf("Default", "Shorter", "Shortest"), ctl(Aap.Id.HOLD_DURATION, 0).coerceIn(0, 2), full) { PodsHub.setControl(ctx, Aap.Id.HOLD_DURATION, it) }
        }

        Label("Volume")
        Pane(pad = 16.dp) {
            ToggleRow("Volume swipe", "Swipe up or down on the stem", on = ctl(Aap.Id.SWIPE, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.SWIPE, if (it) 1 else 2)
            }
            Hairline(); Spacer(Modifier.height(8.dp))
            Small("Swipe speed")
            Spacer(Modifier.height(6.dp))
            Pills(listOf("Default", "Longer", "Longest"), (ctl(Aap.Id.SWIPE_INTERVAL, 1) - 1).coerceIn(0, 2), full && ctl(Aap.Id.SWIPE, 1) == 1) {
                PodsHub.setControl(ctx, Aap.Id.SWIPE_INTERVAL, it + 1)
            }
            Spacer(Modifier.height(10.dp)); Hairline()
            ToggleRow("Personalized Volume", on = ctl(Aap.Id.PERSONAL_VOLUME, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.PERSONAL_VOLUME, if (it) 1 else 2)
            }
        }

        Label("Listening")
        Pane(pad = 16.dp) {
            ToggleRow("Conversation Awareness", on = ctl(Aap.Id.CONVERSATION, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.CONVERSATION, if (it) 1 else 2)
            }
            Hairline()
            var duck by remember { mutableStateOf(st.duckOnSpeak) }
            ToggleRow("Lower phone volume while I talk", "SYED Pods lowers the music when the AirPods hear you speak", on = duck) { duck = it; st.duckOnSpeak = it }
            if (duck) {
                var pct by remember { mutableFloatStateOf(st.duckPercent.toFloat()) }
                Small("Lower to ${pct.toInt()}% of the volume")
                MintSlider(pct, 10f..70f, onChange = { pct = it }, onDone = { st.duckPercent = pct.toInt() })
            }
            Hairline()
            ToggleRow("Noise cancellation with one AirPod", on = ctl(Aap.Id.ONE_BUD_ANC, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.ONE_BUD_ANC, if (it) 1 else 2)
            }
            Hairline()
            ToggleRow("Allow Off mode", "Adds Off to noise control", on = ctl(Aap.Id.ALLOW_OFF, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.ALLOW_OFF, if (it) 1 else 2)
            }
            Hairline()
            ToggleRow("Sleep detection", "Pauses media when the AirPods sense you fell asleep", on = ctl(Aap.Id.SLEEP_DETECT, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.SLEEP_DETECT, if (it) 1 else 2)
            }
        }

        Label("Microphone")
        Pane(pad = 16.dp) {
            val mic = ctl(Aap.Id.MIC, 0).coerceIn(0, 2)
            Pills(listOf("Automatic", "Always left", "Always right"), when (mic) { 2 -> 1; 1 -> 2; else -> 0 }, full) {
                PodsHub.setControl(ctx, Aap.Id.MIC, when (it) { 1 -> 2; 2 -> 1; else -> 0 })
            }
        }

        Label("Ear detection")
        Pane(pad = 16.dp) {
            var pause by remember { mutableStateOf(st.autoPause) }
            var one by remember { mutableStateOf(st.pauseOnOne) }
            var resume by remember { mutableStateOf(st.autoResume) }
            ToggleRow("Pause when taken out", on = pause) { pause = it; st.autoPause = it }
            Hairline()
            ToggleRow("Pause when one AirPod is out", "Off: pause only when both are out", on = one, enabled = pause) { one = it; st.pauseOnOne = it }
            Hairline()
            ToggleRow("Resume when put back", on = resume, enabled = pause) { resume = it; st.autoResume = it }
        }

        Label("Sounds and charging")
        Pane(pad = 16.dp) {
            var vol by remember(s.controls[Aap.Id.TONE_VOLUME]) { mutableFloatStateOf(ctl(Aap.Id.TONE_VOLUME, 75).toFloat().coerceIn(15f, 100f)) }
            Small("Tone volume: ${vol.toInt()}%")
            MintSlider(vol, 15f..100f, enabled = full, onChange = { vol = it }, onDone = { PodsHub.setControl(ctx, Aap.Id.TONE_VOLUME, vol.toInt()) })
            Hairline()
            ToggleRow("Optimized Battery Charging", "Slows charging past 80% to protect the battery", on = ctl(Aap.Id.OPTIMIZED_CHARGE, 1) == 1, enabled = full) {
                PodsHub.setControl(ctx, Aap.Id.OPTIMIZED_CHARGE, if (it) 1 else 2)
            }
        }
    }
}
