package bd.shad.live

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Sports tab, "Free channels": only channels that their own broadcaster streams free (Catalog.sports). */
@Composable
fun FreeSportsPage(onPlay: (Channel) -> Unit) {
    val list = Catalog.sports.filter { Store.settings.showOffline || it.working }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
        item { SectionLabel(if (list.isEmpty()) "Free channels" else "${list.size} free sports channels") }
        if (list.isEmpty()) item { EmptyNote("No list yet", "Open Settings and press \"Update channel list now\".") }
        itemsIndexed(list, key = { _, c -> c.id }) { i, c -> ChannelRow(c, i == 0, i == list.lastIndex) { onPlay(c) } }
        item {
            SmallNote("Each one comes straight from its own broadcaster. Some open only in certain countries, so with a VPN a different country can help. Big matches are often on pay channels, which are not here.",
                Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp))
        }
    }
}
