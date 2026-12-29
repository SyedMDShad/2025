package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.look.Clock
import bd.shad.look.Segments
import bd.shad.look.Style
import bd.shad.look.TabSpace

/** Settings. The update stands first, the owner's name last. */
@Composable
fun SettingsScreen(update: UpdateState) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionTitle("Update", Modifier.offset(y = (-10).dp))
            Box(Modifier.offset(y = (-10).dp)) { UpdateCard(update) }

            SectionTitle("Look", Modifier.offset(y = (-6).dp))
            Glass(Modifier.fillMaxWidth(), pad = 14) {
                Segments(Style.STYLES, Style.style, Modifier.fillMaxWidth()) { Style.set(ctx, it, Style.mode) }
                Gap(12)
                Segments(Style.MODES, Style.mode, Modifier.fillMaxWidth()) { Style.set(ctx, Style.style, it) }
            }

            SectionTitle("Clock")
            Glass(Modifier.fillMaxWidth(), pad = 14) {
                Segments(listOf("12 hours, 6:10 PM", "24 hours, 18:10"), if (Clock.h24) 1 else 0, Modifier.fillMaxWidth()) { Clock.set(ctx, it == 1) }
            }

            SectionTitle("Connection")
            ConnectionCard()

            SectionTitle("Background")
            BackgroundCard()

            SectionTitle("Recorders")
            Glass(Modifier.fillMaxWidth(), pad = 8) {
                for (s in Store.sites) RowItem(Icons.Outlined.Dns, s.name, "${s.model} · ${s.shownCams().size} cameras", onClick = { Nav.go(Page.Edit(s.serial)) })
                RowItem(Icons.Rounded.Add, "Add a recorder", "At its place, on its Wi-Fi", onClick = { Nav.go(Page.Add) })
            }

            SectionTitle("Google Drive")
            DriveSettings()

            SectionTitle("Saved recorder passwords")
            PasswordsCard()

            Gap(30)
            for ((i, t) in listOf("Developed by Syed MD Shad", "Shad.Linux@Gmail.Com", "+8801756684429").withIndex())
                Text(t, color = InkSoft, fontSize = if (i == 0) 13.sp else 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.navigationBarsPadding().height(TabSpace + 20.dp))
        }
    }
}
