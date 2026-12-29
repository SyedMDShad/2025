package bd.shad.look

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** A wheel to turn: [n] values, the one in the middle counts. With [loop] it goes round and round. */
@Composable
fun Wheel(n: Int, value: Int, label: (Int) -> String, name: String, modifier: Modifier = Modifier, loop: Boolean = true, onChange: (Int) -> Unit) {
    val rows = if (loop) n * 400 else n
    val list = rememberLazyListState(if (loop) n * 200 + value else value)
    val row = 46.dp
    val mid by remember { derivedStateOf { middle(list) } }
    val want by rememberUpdatedState(value); val tell by rememberUpdatedState(onChange)
    val scope = rememberCoroutineScope()
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { moving -> if (!moving) { val v = middle(list) % n; if (v != want) tell(v) } } }
    LaunchedEffect(value) { if (!list.isScrollInProgress && middle(list) % n != value) list.scrollToItem(if (loop) middle(list) / n * n + value else value) }
    Box(modifier.height(row * 3 + 12.dp).well(20.dp, 4.dp).semantics { contentDescription = "$name ${label(value)}" }) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 5.dp).offset(y = row + 6.dp).height(row).raised(14.dp, 2.6.dp))
        LazyColumn(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(row * 3).clipToBounds(), list, PaddingValues(vertical = row), flingBehavior = rememberSnapFlingBehavior(list)) {
            items(rows) { i ->
                val on = i == mid
                Box(Modifier.fillMaxWidth().height(row).tap { scope.launch { list.animateScrollToItem(i) } }, contentAlignment = Alignment.Center) {
                    Text(label(i % n), color = if (on) Tone.ink else Tone.muted, fontSize = if (on) 20.sp else 15.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

private fun middle(l: LazyListState): Int {
    val h = l.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return l.firstVisibleItemIndex
    return l.firstVisibleItemIndex + if (l.firstVisibleItemScrollOffset > h / 2) 1 else 0
}
