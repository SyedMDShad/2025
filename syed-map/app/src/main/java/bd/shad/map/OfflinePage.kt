package bd.shad.map

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The offline map, whole or by division. Opened from More. */
@Composable
fun OfflinePage() {
    val ctx = LocalContext.current
    var used by remember { mutableLongStateOf(0L) }
    var remove by remember { mutableStateOf(false) }
    LaunchedEffect(Pack.changed) { used = withContext(Dispatchers.IO) { Pack.used() } }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Pack.refresh(); if (Pack.have == 0 || Pack.parts != null) Pack.refreshSplit() } }
    val whole = Pack.have > 0 && Pack.parts == null
    val on = Pack.parts.orEmpty()
    val list = Pack.split?.divisions
    Paper("Offline map") {
        item {
            Card {
                Text("On this phone", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.dim)
                Row(Modifier.padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                    val n = on.count { it != "base" }
                    Text(if (whole) "All 8 divisions" else if (Pack.have == 0) "Nothing yet" else if (n == 1) "1 division" else "$n divisions", Modifier.weight(1f), fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                    if (Pack.have > 0) Dim("${sizeText(used)}, map of ${Pack.haveDate}", 12, modifier = Modifier.padding(bottom = 3.dp))
                }
                if (Pack.busy) {
                    Progress { if (Pack.total > 0) Pack.done.toFloat() / Pack.total else 0f }
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dim((if (Pack.doing.isEmpty()) "All Bangladesh" else Pack.doing) + ": " + if (Pack.total > 0) "${sizeText(Pack.done)} of ${sizeText(Pack.total)}" else "starting", 13, modifier = Modifier.weight(1f))
                        SoftButton("Stop") { Pack.cancel() }
                    }
                } else Progress { if (whole) 1f else on.count { it != "base" } / 8f }
                if (Pack.phase == Phase.ERROR) Text(Pack.error, color = C.red, fontSize = 13.5.sp, modifier = Modifier.padding(top = 10.dp))
                if (Pack.phase == Phase.NO_WIFI) Text("Waiting for Wi-Fi. It goes on when the app is open on Wi-Fi.", color = C.red, fontSize = 13.5.sp, modifier = Modifier.padding(top = 10.dp))
                if (!whole || Pack.hasUpdate()) SwitchLine("Only on Wi-Fi", "", Pack.wifiOnly) { Pack.chooseWifi(it) }
            }
        }
        if (Pack.hasUpdate() && !Pack.busy) item {
            PlainButton("Get the newer map" + (if (whole) Pack.info?.let { ", ${sizeText(it.size)}" } else Pack.split?.let { s -> ", ${sizeText(s.list.filter { it.id in on }.sumOf { it.size })}" }).orEmpty(), "down", Modifier.fillMaxWidth(), true) { if (whole) Pack.start(ctx) else Pack.renew(ctx) }
        }
        item {
            Card {
                val names = list?.map { Triple(it.id, it.name, it.size) } ?: bd.shad.map.tools.District.DIVISIONS.map { Triple(it.lowercase(), it, 0L) }
                names.forEachIndexed { i, (id, name, size) ->
                    val here = whole || id in on
                    if (i > 0) Thin(34.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icn(if (here) "check" else "down", if (here) C.ok else C.dim, 7.5.dp, lw = 2.2.dp, box = 22.dp)
                        Spacer(Modifier.width(13.dp))
                        Text(name, Modifier.weight(1f), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        if (here) Dim("On the phone", 12)
                        else {
                            if (size > 0) Dim(sizeText(size + if (Pack.have == 0) Pack.split!!.base.size else 0), 12, modifier = Modifier.padding(end = 10.dp))
                            if (list != null && !Pack.busy) Box(Modifier.height(36.dp).widthIn(min = 66.dp).glassy().raised(18.dp, 2.8.dp).tap("Get $name") { Pack.get(ctx, id) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text("Get", color = C.main, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
        if (!whole && !Pack.busy) item {
            val size = Pack.split?.takeIf { on.isNotEmpty() && it.version == Pack.have }?.let { s -> s.list.filter { it.id !in on }.sumOf { it.size } } ?: Pack.info?.size
            PlainButton("All Bangladesh" + (size?.let { ", ${sizeText(it)}" } ?: ""), "down", Modifier.fillMaxWidth()) { Pack.start(ctx) }
        }
        if (Pack.have > 0 && !Pack.busy) item { SoftButton("Remove the map", null, Modifier.fillMaxWidth(), true) { remove = true } }
        item { Foot(if (whole) "Map, search and directions work in the whole country without internet." else "Main roads and towns of the whole country are always there. Search finds places everywhere; small roads and directions on them need the division.") }
    }
    if (remove) Ask("Remove the map?", "Search, directions and small roads go too. Your saved places stay.", "Remove", { remove = false }) { Pack.removeAll() }
}
