package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.TabSpace

@Composable
internal fun EmptyHome() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Gap(12)
        Glass(Modifier.fillMaxWidth(), pad = 22) {
            IconSpot(Icons.Outlined.Videocam, size = 54)
            Gap(16)
            Text("Add your recorder", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Gap(6)
            InfoLine("At the recorder's place, join its Wi-Fi and the app finds it by itself. From far away, add it through the phone that shares it.")
            Gap(18)
            SignalButton("Find on this Wi-Fi", Modifier.fillMaxWidth(), icon = Icons.Rounded.Wifi) { Nav.go(Page.Add) }
            Gap(14)
            GhostButton("Add from a sharing phone", Modifier.fillMaxWidth(), Icons.Rounded.Link) { Nav.go(Page.AddRemote) }
        }
        Spacer(Modifier.height(TabSpace + 40.dp))
    }
}
