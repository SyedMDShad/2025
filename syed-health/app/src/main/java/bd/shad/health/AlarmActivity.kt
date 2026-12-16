package bd.shad.health

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The big alarm page: shows over the lock screen with very large words, so it's easy to read and answer. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { getSystemService(KeyguardManager::class.java) }
        Fmt.init(this)
        Alarms.loadRinging(this)
        val st = Store.get(this)
        setContent {
            HealthTheme(textScale = maxOf(st.textScale, 1.15f)) { AlarmPage(this) }
        }
    }
}

@Composable
fun AlarmPage(act: AlarmActivity) {
    val ctx = act.applicationContext
    val st = remember { Store.get(ctx) }
    val rings by Alarms.ringing.collectAsStateWithLifecycle()
    val data by st.data.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    LaunchedEffect(rings.isEmpty()) { if (rings.isEmpty()) { delay(400); act.finish() } }
    BackHandler { /* answer the alarm with the buttons */ }

    fun mark(r: Ring, status: String) = scope.launch {
        withContext(Dispatchers.IO) {
            st.markDose(r.medId, r.at, status)
            Alarms.dropSnooze(ctx, setOf(r.key))
            Alarms.answered(ctx, setOf(r.key))
        }
    }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            Bubble(Icons.Filled.Medication, size = 76.dp, filled = true)
            Spacer(Modifier.height(16.dp))
            Text(Fmt.time(now), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
            Text("Time for your medicine", style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
                color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(22.dp))
            rings.forEach { r ->
                if (r.medId == Alarms.TEST_ID) {
                    GlassCard(strong = true, padding = 20.dp) {
                        Text("Test alarm", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp), color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("This is how a medicine alarm looks and sounds. Press \"I took it\" to stop it.",
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    return@forEach
                }
                val m = data.med(r.medId) ?: return@forEach
                val p = data.person(m.personId)
                GlassCard(strong = true, padding = 20.dp) {
                    if (p != null) Text(p.name.uppercase(), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = personColor(p))
                    Text(m.name + if (m.strength.isNotBlank()) " ${m.strength}" else "",
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp), color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(doseText(m) + if (m.meal.isNotBlank()) " · ${m.meal}" else "",
                        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Due at ${Fmt.time(r.at)}" + if (r.repeats > 0) " · reminder ${r.repeats + 1}" else "",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (rings.size > 1) {
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryButton("Taken", { mark(r, "taken") }, Modifier.weight(1f), icon = Icons.Filled.Check)
                            GhostButton("Skip", { mark(r, "skipped") }, Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(10.dp))
            if (rings.size <= 1) {
                PrimaryButton("I took it", {
                    rings.firstOrNull()?.let { mark(it, "taken") }
                }, icon = Icons.Filled.Check, height = 72.dp)
            } else {
                PrimaryButton("I took them all", { scope.launch { withContext(Dispatchers.IO) { Alarms.takeAll(ctx) } } },
                    icon = Icons.Filled.Check, height = 72.dp)
            }
            Spacer(Modifier.height(12.dp))
            GhostButton("Remind me in ${st.snoozeMinutes} minutes", {
                scope.launch { withContext(Dispatchers.IO) { Alarms.snoozeAll(ctx) } }
            }, icon = Icons.Filled.Snooze)
            if (rings.size == 1) {
                Spacer(Modifier.height(12.dp))
                GhostButton("Skip this dose", { mark(rings[0], "skipped") }, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
