package bd.shad.cctv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bd.shad.look.Segments

/** The phones this one watches through, pairing a new one, and sharing the recorder at this place. */
@Composable
internal fun ConnectionCard() {
    var unpair by remember { mutableStateOf<Link?>(null) }
    Glass(Modifier.fillMaxWidth(), pad = 8) {
        for (l in Store.links) {
            val joined = l.serials.any { Nav.reach[it]?.ep?.remote == true }
            val names = l.serials.mapNotNull { Store.site(it)?.name }
            RowItem(Icons.Outlined.PhoneAndroid, l.name, (if (joined) "Linked" else "Paired") + ", joins again by itself" + if (names.isEmpty()) "" else ". Shares " + names.joinToString()) {
                RoundIcon(Icons.Rounded.LinkOff, "Unpair", { unpair = l }, tint = InkSoft, size = 36)
            }
        }
        RowItem(Icons.Rounded.Link, "Pair a sharing phone", "Watch, play back and download from far away", onClick = { Nav.go(Page.AddRemote) })
        Box(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Segments(listOf("Automatic", "Phone to phone only"), if (Store.linkAuto.value) 0 else 1, Modifier.fillMaxWidth()) { Store.setLinkAuto(it == 0); Remote.fresh(); LinkKeeper.kick() }
        }
        Box(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 6.dp)) {
            InfoLine(if (Store.linkAuto.value) "Phone to phone always comes first. Only when a network blocks that, the video goes over a free server, sealed so that nobody else can watch it." else "The video never goes over a server. On some mobile networks and VPNs the phones may not connect this way.")
        }
        RowItem(Icons.Rounded.Wifi, "Share this place", if (Store.shareOn.value) "On. Your paired phone reaches the recorder through this one" else "Off on this phone", onClick = { Nav.go(Page.Share) })
    }
    unpair?.let { l ->
        AlertDialog(onDismissRequest = { unpair = null }, containerColor = NightHi,
            title = { Text("Unpair ${l.name}?", color = Ink) },
            text = { InfoLine("This phone stops using it to reach recorders from far away.") },
            confirmButton = { TextButton(onClick = { Store.removeLink(l.id); l.serials.forEach { Conn.forget(it); Nav.reach.remove(it) }; unpair = null }) { Text("Unpair", color = LiveRed) } },
            dismissButton = { TextButton(onClick = { unpair = null }) { Text("Cancel", color = InkSoft) } })
    }
}
