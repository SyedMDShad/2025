package bd.shad.fatwa

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(update: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp)) {
        item { LargeTitle("Settings") }

        item { SectionLabel("Look") }
        item {
            GlassCard {
                Segmented(listOf("Phone", "Light", "Dark"), Store.theme, { Store.changeTheme(it) })
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Bubble(Icons.Filled.FormatSize, size = 34.dp); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Answer text size", style = MaterialTheme.typography.bodyLarge)
                        SmallNote("${(Store.fontScale * 100).toInt()}%")
                    }
                }
                Spacer(Modifier.height(10.dp))
                val sizes = listOf(0.9f, 1f, 1.15f, 1.3f, 1.5f)
                val sel = sizes.indexOfFirst { kotlin.math.abs(it - Store.fontScale) < 0.051f }
                Segmented(listOf("S", "M", "L", "XL", "XXL"), sel, { Store.changeFont(sizes[it]) })
                Spacer(Modifier.height(12.dp))
                Text("নামাযে সূরা ফাতিহা পড়া ওয়াজিব।", style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16.5 * Store.fontScale).sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item { SectionLabel("Fatwa websites") }
        item {
            GlassCard {
                Sources.ALL.forEachIndexed { i, src ->
                    if (i > 0) SoftDivider(Modifier.padding(vertical = 6.dp))
                    SettingRow(Icons.Filled.Verified, src.name, (if (src.hanafi) "Hanafi · " else "Not Hanafi · ") + src.by,
                        trailing = { FatwaSwitch(src.id in Store.enabled) { Store.setSource(src.id, it) } })
                }
                Spacer(Modifier.height(6.dp))
                SmallNote("SYED Fatwa reads answers live from these websites and links back to them. At least one stays on.")
            }
        }

        item { SectionLabel("App update") }
        item {
            GlassCard {
                SettingRow(Icons.Filled.SystemUpdate, "Version ${BuildConfig.VERSION_NAME}",
                    if (update.newRelease != null) "New version 1.0.${update.newRelease!!.build} is ready" else "Updates come from inside the app. Your saved answers stay.")
                Spacer(Modifier.height(10.dp))
                if (update.progress >= 0f) {
                    LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                }
                if (update.newRelease != null) PrimaryButton("Download and install", { update.install(ctx, scope) }, icon = Icons.Filled.SystemUpdate)
                else GhostButton(if (update.busy) "Checking…" else "Check for update", { update.check(scope, manual = true) })
                if (update.msg.isNotBlank()) { Spacer(Modifier.height(8.dp)); SmallNote(update.msg) }
            }
        }

        item { SectionLabel("About") }
        item {
            GlassCard {
                Text("SYED Fatwa", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(4.dp))
                SmallNote("Search Bangla fatwa and masail from trusted websites, mostly Hanafi. Every answer is shown with its source and a link to the original page. Answers you open are kept on this phone to read offline.")
                Spacer(Modifier.height(12.dp))
                MuftiNote()
                SoftDivider(Modifier.padding(vertical = 14.dp))
                Text("Developed by Syed MD Shad", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(6.dp))
                SettingRow(Icons.Filled.Email, "Shad.Linux@Gmail.Com")
                SettingRow(Icons.Filled.Phone, "+8801756684429")
            }
        }
        item { TabBarSpace() }
    }
}
