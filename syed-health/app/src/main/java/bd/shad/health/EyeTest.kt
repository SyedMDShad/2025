package bd.shad.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.random.Random

/** Sizes shown, as the bottom number of 6/x (6/60 is the biggest letter, 6/6 is normal sight). */
private val Levels = listOf(60, 36, 24, 18, 12, 9, 6)

fun eyeText(v: Int) = if (v <= 0) "below 6/60" else "6/$v"

private enum class EyeStep { INTRO, RIGHT, LEFT, DONE }

/**
 * A simple near-vision screening with the "tumbling E": the person says which way the E points.
 * Letter sizes are worked out from the screen's real size so they match a chart held at 40 cm.
 */
@Composable
fun EyeTestScreen(s: AppState, data: HealthData, personId0: String) {
    var personId by remember { mutableStateOf(personId0.ifBlank { data.people.firstOrNull()?.id ?: "" }) }
    var step by remember { mutableStateOf(EyeStep.INTRO) }
    var right by remember { mutableIntStateOf(-1) }
    var left by remember { mutableIntStateOf(-1) }
    var saved by remember { mutableStateOf(false) }
    PageColumn {
        PageHeader("Eye test", data.person(personId)?.name ?: "", onBack = { s.back() })
        when (step) {
            EyeStep.INTRO -> {
                if (data.people.size > 1) {
                    SectionLabel("Who is taking the test?")
                    FlowChips(data.people.map { it.name }, { n -> data.people.firstOrNull { it.name == n }?.id == personId },
                        { n -> data.people.firstOrNull { it.name == n }?.let { personId = it.id } })
                    Spacer(Modifier.height(16.dp))
                }
                GlassCard(strong = true) {
                    Text("How it works", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "Sit in good light. Wear your reading glasses if you use them.",
                        "Hold the phone about 40 cm from your eyes (one long ruler, or elbow to fingertips).",
                        "Cover one eye with your palm. Test one eye at a time.",
                        "An E appears. Press the arrow that matches the way its open side points."
                    ).forEachIndexed { i, t ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("${i + 1}.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                            Text(t, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SmallNote("This is a simple screening, not an eye exam. It can't find eye diseases. See an eye doctor for a real check.",
                    Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(18.dp))
                PrimaryButton("Start with the right eye", { step = EyeStep.RIGHT }, icon = Icons.Filled.Visibility)
            }
            EyeStep.RIGHT -> EyeRun("Cover your LEFT eye", "Testing the right eye") { right = it; step = EyeStep.LEFT }
            EyeStep.LEFT -> EyeRun("Cover your RIGHT eye", "Testing the left eye") { left = it; step = EyeStep.DONE }
            EyeStep.DONE -> {
                GlassCard(strong = true) {
                    Text("Result", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(12.dp))
                    EyeLine("Right eye", right)
                    Spacer(Modifier.height(8.dp))
                    EyeLine("Left eye", left)
                    Spacer(Modifier.height(14.dp))
                    val worst = listOf(right, left).maxOf { if (it <= 0) 999 else it }
                    Text(when {
                        worst <= 6 -> "Both eyes read the smallest letters. Good."
                        worst <= 12 -> "Small letters were hard to read. An eye check is a good idea, especially for reading glasses."
                        else -> "Reading was hard. Please see an eye doctor soon."
                    }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    SmallNote("Screening only, at reading distance. A doctor's test is the real answer.")
                }
                Spacer(Modifier.height(18.dp))
                if (personId.isNotBlank()) {
                    PrimaryButton(if (saved) "Saved" else "Save to ${data.person(personId)?.name ?: "profile"}", {
                        if (!saved) { s.store.saveEye(EyeResult(personId = personId, right = right, left = left)); saved = true }
                    }, enabled = !saved, icon = Icons.Filled.Check)
                    Spacer(Modifier.height(10.dp))
                }
                GhostButton("Test again", { right = -1; left = -1; saved = false; step = EyeStep.INTRO }, icon = Icons.Filled.Refresh)
            }
        }
        BottomSpace()
    }
}

@Composable
private fun EyeLine(label: String, v: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(when { v in 1..6 -> OkColor; v in 7..12 -> WarnColor; else -> MissColor }, size = 12.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(eyeText(v), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Runs one eye from the biggest letter down. Calls [done] with the smallest size passed (0 if none). */
@Composable
private fun EyeRun(cover: String, title: String, done: (Int) -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    var level by remember(title) { mutableIntStateOf(0) }
    var tries by remember(title) { mutableIntStateOf(0) }
    var right by remember(title) { mutableIntStateOf(0) }
    var best by remember(title) { mutableIntStateOf(0) }
    var dir by remember(title) { mutableIntStateOf(Random.nextInt(4)) }
    // Real pixels per millimetre on this screen (falls back to the usual value if the phone reports something odd).
    val pxPerMm = remember {
        val dm = ctx.resources.displayMetrics
        val dpi = if (dm.ydpi > 100 && abs(dm.ydpi - dm.densityDpi) / dm.densityDpi < 0.35f) dm.ydpi else dm.densityDpi.toFloat()
        dpi / 25.4f
    }
    val heightPx = 0.5818f * Levels[level] / 6f * pxPerMm
    fun answer(a: Int) {
        val ok = a == dir
        val r = right + if (ok) 1 else 0
        val t = tries + 1
        val wrong = t - r
        when {
            r >= 2 -> { // passed this size
                best = Levels[level]
                if (level == Levels.lastIndex) { done(best); return }
                level++; tries = 0; right = 0
            }
            wrong >= 2 -> { done(best); return } // failed this size
            else -> { tries = t; right = r }
        }
        var n = Random.nextInt(4); if (n == dir) n = (n + 1 + Random.nextInt(3)) % 4
        dir = n
    }
    Text(cover, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    SmallNote("$title · size ${level + 1} of ${Levels.size} · phone at 40 cm", Modifier.fillMaxWidth().padding(top = 4.dp))
    Spacer(Modifier.height(16.dp))
    GlassCard(strong = true) {
        Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
            val sizeDp = with(density) { heightPx.toDp() }
            val ink = MaterialTheme.colorScheme.onSurface
            Canvas(Modifier.size(sizeDp)) {
                val u = size.width / 5f
                rotate(dir * 90f) {
                    // E with its open side to the right (dir 0); turned 90 degrees per step: 1 = down, 2 = left, 3 = up.
                    drawRect(ink, Offset(0f, 0f), Size(u, 5 * u))
                    drawRect(ink, Offset(0f, 0f), Size(5 * u, u))
                    drawRect(ink, Offset(0f, 2 * u), Size(5 * u, u))
                    drawRect(ink, Offset(0f, 4 * u), Size(5 * u, u))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    SmallNote("Which way do the E's arms point?", Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        GlassCircleButton(Icons.Filled.ArrowUpward, "Up", { answer(3) }, size = 64.dp)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        GlassCircleButton(Icons.Filled.ArrowBack, "Left", { answer(2) }, size = 64.dp)
        GlassCircleButton(Icons.Filled.ArrowForward, "Right", { answer(0) }, size = 64.dp)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        GlassCircleButton(Icons.Filled.ArrowDownward, "Down", { answer(1) }, size = 64.dp)
    }
    Spacer(Modifier.height(16.dp))
    GhostButton("I can't see it", { answer(-1) })
}
