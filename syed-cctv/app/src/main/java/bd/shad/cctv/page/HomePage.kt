package bd.shad.cctv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(update: UpdateState) {
    ReachWatcher()
    val running = Downloads.jobs.count { it.state == "wait" || it.state == "run" || it.state == "convert" }
    Column(Modifier.fillMaxSize()) {
        TopBar("CCTV", sub = if (Store.sites.isEmpty()) "Your recorders, live" else "${Store.sites.size} recorder${if (Store.sites.size > 1) "s" else ""}" +
            if (running > 0) " · $running downloading" else "") {
            Box {
                val waiting = Notes.pending().size
                RoundIcon(Icons.Rounded.Bookmark, "Saved times", { Nav.go(Page.Notes) }, tint = if (waiting > 0) Amber else Ink)
                if (waiting > 0) Box(Modifier.size(18.dp).clip(CircleShape).background(Amber).align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
                    Text("$waiting", color = Night, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            RoundIcon(Icons.Rounded.CloudDownload, "Downloads", { Nav.go(Page.Downloads) }, tint = if (running > 0) Lime else Ink)
            Box {
                RoundIcon(Icons.Rounded.Settings, "Settings", { Nav.go(Page.Settings) })
                if (update.newRelease != null) Box(Modifier.size(10.dp).clip(CircleShape).background(LiveRed).align(Alignment.TopEnd))
            }
        }
        if (Store.sites.isEmpty()) { EmptyHome(); return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 100.dp)) {
            for (site in Store.sites.toList()) {
                item(key = "h" + site.serial) { SiteHeader(site) }
                val r = Nav.reach[site.serial]
                val ep = r?.ep
                if (ep == null) {
                    item(key = "o" + site.serial) { OfflineCard(site, r) }
                } else {
                    val rows = site.shownCams().chunked(2)
                    items(rows, key = { row -> site.serial + "_" + row.first().ch + "_" + ep.remote }) { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in row) CamTile(site, ep, c, Modifier.weight(1f))
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item(key = "add") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Add recorder", Modifier.weight(1f), Icons.Rounded.Add) { Nav.go(Page.Add) }
                }
                Gap(14)
                PhoneCams()
            }
        }
    }
}

@Composable
private fun SiteHeader(site: Site) {
    val r = Nav.reach[site.serial]
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(site.name, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${site.model} · ${site.serial}", color = InkDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when {
            r == null || (r.busy && r.ep == null) -> Chip("Connecting", Amber)
            r.ep == null -> Chip("Offline", InkDim)
            r.ep.remote -> Chip("Remote", Cyan)
            else -> Chip("On this Wi-Fi", Lime)
        }
    }
}

@Composable
private fun OfflineCard(site: Site, r: Reach?) {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (r == null || r.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Lime, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                InfoLine("Looking for ${site.name}…")
            }
        } else {
            val err = Remote.lastError[site.serial]
            InfoLine(when {
                Store.links.isEmpty() -> "Not on this recorder's Wi-Fi. To watch from far away, pair the phone that shares it (Settings, Remote access)."
                err != null -> err
                else -> "Can't reach it right now. The sharing phone may be off or away from the Wi-Fi."
            })
            Gap(12)
            val scope = rememberCoroutineScope()
            GhostButton("Try again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) {
                Conn.forget(site.serial)
                Nav.reach[site.serial] = Reach(null, true)
                scope.launch {
                    val ep = withContext(Dispatchers.IO) { runCatching { Conn.resolve(ctx, site.serial) }.getOrNull() }
                    Nav.reach[site.serial] = Reach(ep, false)
                }
            }
        }
    }
}
