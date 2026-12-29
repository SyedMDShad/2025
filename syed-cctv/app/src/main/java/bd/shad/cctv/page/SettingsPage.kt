package bd.shad.cctv

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(update: UpdateState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var newPw by remember { mutableStateOf("") }
    var unpair by remember { mutableStateOf<Link?>(null) }
    var flow by remember { mutableStateOf(false) }
    if (flow) KeepAliveFlow(all = true) { flow = false }
    PageColumn {
        TopBar("Settings", onBack = { Nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle("Recorders")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (s in Store.sites) RowItem(Icons.Rounded.Videocam, s.name, "${s.model} · ${s.serial} · ${s.shownCams().size} cameras",
                    onClick = { Nav.go(Page.Edit(s.serial)) })
                RowItem(Icons.Rounded.Add, "Add recorder on this Wi-Fi", tint = Cyan, onClick = { Nav.go(Page.Add) })
            }

            SectionTitle("Remote access")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (l in Store.links) RowItem(Icons.Rounded.Link, l.name,
                    if (l.serials.isEmpty()) "Paired" else "Shares " + l.serials.joinToString { Store.site(it)?.name ?: it },
                    tint = Cyan) { RoundIcon(Icons.Rounded.LinkOff, "Unpair", { unpair = l }, tint = InkSoft, size = 36) }
                RowItem(Icons.Rounded.Link, "Pair a sharing phone", "Watch, play back and download from far away", tint = Cyan,
                    onClick = { Nav.go(Page.AddRemote) })
                RowItem(Icons.Rounded.WifiTethering, "Share this place", if (Store.shareOn.value) "On. This phone lets your paired phone reach the recorder here."
                    else "Use this phone as the link at the recorder's place", onClick = { Nav.go(Page.Share) }) {
                    if (Store.shareOn.value) Chip("On", Lime)
                }
            }

            SectionTitle("Look")
            Glass(Modifier.fillMaxWidth()) {
                Text("Pastel", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Gap(8)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((l, d) in listOf("Light" to false, "Dark" to true)) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (Look.dark == d) Lime else GlassFill2)
                            .clickable { Look.set(ctx, d); (ctx as? MainActivity)?.bars() }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(l, color = if (Look.dark == d) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                }
            }

            SectionTitle("Background")
            Glass(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Run 24 hours in background", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        InfoLine(if (Store.keepAlive.value) "On. Keeps running after you leave the app, restarts if it is swiped away or the phone restarts."
                                 else "Turn on for the phone that stays at the recorder")
                    }
                    Switch(Store.keepAlive.value, { v ->
                        Store.setKeepAlive(v)
                        if (v) { flow = true; if (Store.shareOn.value) ShareService.start(ctx) }
                    }, colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Lime))
                }
                if (Store.keepAlive.value) {
                    Gap(10)
                    Text("Wake up and check the recorder every", color = InkSoft, fontSize = 13.sp)
                    Gap(6)
                    var wm by remember { mutableStateOf(Store.wakeMinutes()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((l, v) in listOf("15 min" to 15, "1 hour" to 60, "3 hours" to 180)) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (wm == v) Lime else GlassFill2)
                                .clickable { wm = v; Store.setWakeMinutes(v); ShareWatch.schedule(ctx) }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center) {
                                Text(l, color = if (wm == v) Night else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                    Gap(8)
                    if (!Store.shareOn.value) InfoLine("Sharing is off on this phone. On the phone at the recorder, also turn on Share this place.", Amber)
                    Gap(4)
                    GhostButton("Check permissions again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { flow = true }
                }
            }

            SectionTitle("Google Drive")
            DriveSettings()

            SectionTitle("Saved recorder passwords")
            Glass(Modifier.fillMaxWidth()) {
                InfoLine("When you add a recorder, these are tried one by one, slowly, so the recorder doesn't lock. They stay encrypted on this phone.")
                Gap(8)
                for ((i, _) in Store.savedPasswords.withIndex()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, tint = Lime)
                        Spacer(Modifier.width(10.dp))
                        Text("Password ${i + 1}   ••••••••", color = Ink, modifier = Modifier.weight(1f))
                        RoundIcon(Icons.Rounded.Delete, "Delete", { Store.removePassword(i) }, tint = InkSoft, size = 34)
                    }
                }
                Gap(6)
                Field(newPw, { newPw = it }, "Add a password", password = true)
                Gap(8)
                GhostButton("Save password", Modifier.fillMaxWidth(), Icons.Rounded.Add) { Store.addPassword(newPw); newPw = "" }
            }

            SectionTitle("App update")
            Glass(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto update", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        InfoLine("New versions download and install by themselves. Your data stays.")
                    }
                    Switch(Store.autoUpdate.value, { v -> Store.setAutoUpdate(v); Updater.schedule(ctx)
                        if (v && !Updater.canInstall(ctx)) Updater.askInstallPermission(ctx) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Lime))
                }
                Gap(10)
                val nr = update.newRelease
                if (nr != null) {
                    InfoLine("A new version is ready (build ${nr.build}). Your recorders, passwords and settings stay.", Lime)
                    Gap(10)
                    if (update.progress >= 0f) LinearProgressIndicator(progress = { update.progress }, Modifier.fillMaxWidth(), color = Lime)
                    else SignalButton("Update now", Modifier.fillMaxWidth(), icon = Icons.Rounded.SystemUpdate) { update.install(ctx, scope) }
                } else {
                    InfoLine("Version ${BuildConfig.VERSION_NAME}")
                    Gap(10)
                    GhostButton("Check for updates", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { update.check(scope, true) }
                }
                if (update.msg.isNotEmpty()) { Gap(8); InfoLine(update.msg) }
            }

            Gap(30)
            Text("Developed by Syed MD Shad", color = InkSoft, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("Shad.Linux@Gmail.Com", color = InkDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("+8801756684429", color = InkDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Gap(30)
        }
    }
    unpair?.let { l ->
        AlertDialog(onDismissRequest = { unpair = null }, containerColor = NightHi,
            title = { Text("Unpair ${l.name}?", color = Ink) },
            text = { InfoLine("This phone stops using it to reach recorders from far away.") },
            confirmButton = { TextButton(onClick = { Store.removeLink(l.id); l.serials.forEach { Conn.forget(it); Nav.reach.remove(it) }; unpair = null }) { Text("Unpair", color = LiveRed) } },
            dismissButton = { TextButton(onClick = { unpair = null }) { Text("Cancel", color = InkSoft) } })
    }
}
