package bd.shad.cctv

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Opens the part that was the app SYED Cam: a phone as a camera, and watching such phones (bd/shad/cam). */
@Composable
internal fun PhoneCams() {
    val ctx = LocalContext.current
    Glass(Modifier.fillMaxWidth(), pad = 8) {
        RowItem(Icons.Rounded.PhoneAndroid, "Phone cameras", "Use a spare phone as a CCTV camera, baby monitor or dashcam, and watch it here", tint = Cyan,
            onClick = { ctx.startActivity(Intent(ctx, bd.shad.cam.MainActivity::class.java)) })
    }
}

@Composable
internal fun EmptyHome() {
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.Center) {
        Glass(Modifier.fillMaxWidth(), pad = 22) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(SignalBrush), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Wifi, null, tint = Night, modifier = Modifier.size(30.dp))
            }
            Gap(16)
            Text("Add your recorder", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Gap(6)
            InfoLine("At the recorder's place, join its Wi-Fi and the app finds it by itself. From far away, add it through the phone that shares it.")
            Gap(18)
            SignalButton("Find on this Wi-Fi", Modifier.fillMaxWidth(), icon = Icons.Rounded.Wifi) { Nav.go(Page.Add) }
            Gap(10)
            GhostButton("Add from a sharing phone", Modifier.fillMaxWidth(), Icons.Rounded.Link) { Nav.go(Page.AddRemote) }
        }
        Gap(14)
        PhoneCams()
    }
}
