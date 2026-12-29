package bd.shad.cctv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun DownloadsScreen() {
    val ctx = LocalContext.current
    val list = Downloads.jobs.toList().reversed()
    PageColumn {
        TopBar("Downloads", sub = "Saved in " + Downloads.folderName(ctx), onBack = { Nav.back() }) {
            if (list.any { it.state == "done" }) RoundIcon(Icons.Rounded.Close, "Clear finished", { Downloads.clearDone() }, tint = InkSoft)
        }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                InfoLine("No downloads yet. Open a camera, then Playback and download.")
            }
            return@PageColumn
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { j -> JobCard(j, ctx) }
        }
    }
}
