package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.TabSpace

/** The page "Cameras": every recorder with its way to this phone and its cameras. */
@Composable
fun HomeScreen() {
    LaunchedEffect(Store.sites.map { it.serial }) { LinkKeeper.sync() }
    Column(Modifier.fillMaxSize()) {
        TopBar("Cameras") { RoundIcon(Icons.Rounded.Add, "Add a recorder", { Nav.go(Page.Add) }) }
        if (Store.sites.isEmpty()) { EmptyHome(); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = TabSpace + 40.dp)) {
            for (site in Store.sites.toList()) {
                val r = Nav.reach[site.serial]
                val ep = r?.ep
                val far = ep?.remote == true || (ep == null && Store.links.any { site.serial in it.serials })
                item(key = "h" + site.serial) { SiteHeader(site, r) }
                if (far) item(key = "l" + site.serial) { LinkStrip(site, r); Gap(16) }
                if (ep == null) item(key = "o" + site.serial) { OfflineCard(site, r) }
                else if (site.cams.isEmpty()) item(key = "c" + site.serial) { NoCamsCard(site, ep) }
                else {
                    val rows = site.shownCams().chunked(2)
                    items(rows, key = { row -> site.serial + "_" + row.first().ch + "_" + ep.remote }) { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in row) CamTile(site, ep, c, Modifier.weight(1f))
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (Store.sites.size == 1) item(key = "more") {
                Glass(Modifier.fillMaxWidth().padding(top = 6.dp), pad = 8) {
                    RowItem(Icons.Rounded.Link, "Another place", "A phone on that place's own Wi-Fi must share its recorder. Pair that phone here.", onClick = { Nav.go(Page.AddRemote) })
                }
            }
        }
    }
}

/** Reached, but its cameras are not known yet: they are being read, or the login is missing. */
@Composable
private fun NoCamsCard(site: Site, ep: Endpoint) {
    var login by remember { mutableStateOf(false) }
    val err = Nav.camsErr[site.serial]
    Glass(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (site.passEnc.isNotEmpty() && err == null) Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Lime, strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            InfoLine("Reading the cameras…")
        } else {
            InfoLine(err ?: "Reached. Type this recorder's password once to see its cameras.", if (err != null) Amber else InkSoft)
            Gap(14)
            GhostButton("Type the password", Modifier.fillMaxWidth()) { login = true }
        }
    }
    if (login) LoginDialog(site.name, site.serial, ep, Found(site.ip, site.model, site.fullSerial, site.serial, site.http), null) { login = false }
}

@Composable
private fun SiteHeader(site: Site, r: Reach?) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(site.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        when {
            r == null || (r.busy && r.ep == null) -> Chip(if (r?.tried == true) "Joining again" else "Connecting", Amber)
            r.ep == null -> Chip("Not reached", InkDim)
            r.ep.remote -> Chip("Linked from afar", Good)
            else -> Chip("On this Wi-Fi", Good)
        }
    }
}

@Composable
private fun OfflineCard(site: Site, r: Reach?) {
    Glass(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (r == null || r.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Lime, strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                InfoLine(Remote.step[site.serial] ?: "Looking for ${site.name}. It joins by itself.")
            }
        } else {
            val err = Remote.lastError[site.serial]
            InfoLine(when {
                Store.links.isEmpty() -> "Not on this recorder's Wi-Fi. To watch from far away, pair the phone that shares it (Settings, Connection)."
                err != null -> err
                else -> "Can't reach it right now. The sharing phone may be off or away from the Wi-Fi."
            })
            InfoLine("The app keeps trying while it is open.")
            Gap(14)
            GhostButton("Try now", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) {
                Conn.forget(site.serial); Remote.now(site.serial)
                Nav.reach[site.serial] = Reach(null, true)
                LinkKeeper.kick(site.serial)
            }
        }
    }
}
