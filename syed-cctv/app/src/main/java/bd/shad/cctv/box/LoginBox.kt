package bd.shad.cctv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LoginDialog(title: String, sub: String, ep: Endpoint, found: Found?, preset: SharedDvr?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(preset?.user?.ifEmpty { null } ?: Store.site(found?.serial ?: "")?.user ?: "admin") }
    var pw by remember { mutableStateOf("") }
    var useSaved by remember { mutableStateOf(Store.savedPasswords.isNotEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var show by remember { mutableStateOf(false) }
    val hasPreset = !preset?.pass.isNullOrEmpty()
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, containerColor = NightHi,
        title = { Column { Text(title, color = Ink); Text(sub, color = InkSoft, fontSize = 13.sp) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (hasPreset) { InfoLine("The sharing phone already has this recorder's login. It will be tried first."); Gap(10) }
                Field(user, { user = it.trim() }, "User name")
                Gap(8)
                Box {
                    Field(pw, { pw = it }, "Password", password = !show)
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp, top = 6.dp)) {
                        RoundIcon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password", { show = !show }, size = 36)
                    }
                }
                if (Store.savedPasswords.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(useSaved, { useSaved = it }, colors = CheckboxDefaults.colors(checkedColor = Lime, checkmarkColor = Night))
                        Text("Also try my ${Store.savedPasswords.size} saved password${if (Store.savedPasswords.size > 1) "s" else ""}", color = Ink, fontSize = 14.sp)
                    }
                }
                InfoLine("Passwords are tried one at a time with a pause, and the app stops before the recorder locks.", InkDim)
                if (busy) { Gap(10); Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Lime, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); InfoLine(msg ?: "") } }
                else if (msg != null) { Gap(10); InfoLine(msg!!, Amber) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val list = buildList {
                    if (hasPreset) add(preset!!.pass)
                    if (pw.isNotEmpty()) add(pw)
                    if (useSaved) addAll(Store.passwords())
                }
                busy = true
                scope.launch {
                    val r = LoginRunner.run(ep, found, user.ifEmpty { "admin" }, list, sub) { m -> scope.launch { msg = m } }
                    busy = false
                    when (r) {
                        is TryResult.Ok -> {
                            if (pw.isNotEmpty()) Store.addPassword(pw)
                            Store.putSite(r.site)
                            Nav.reach[r.site.serial] = Reach(if (ep.remote) ep else Conn.local(r.site), false)
                            onClose(); Nav.home()
                        }
                        is TryResult.Stop -> msg = r.msg
                    }
                }
            }) { Text("Connect", color = Lime) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel", color = InkSoft) } })
}
