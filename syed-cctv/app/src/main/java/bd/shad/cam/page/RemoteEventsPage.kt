package bd.shad.cam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Alerts saved on a camera phone. */
@Composable
fun RemoteEventsScreen(camId: String, onBack: () -> Unit) {
    var list by remember { mutableStateOf<List<CamEvent>?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val c = camOf(camId) ?: return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { runCatching { JSONArray(Net.get(c, "/events/list", 20_000).text()) } }
        r.onSuccess { a -> list = (0 until a.length()).map { CamEvent.from(a.getJSONObject(it)) } }.onFailure { err = "Could not reach the camera." }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { PageHeader("Alerts", camOf(camId)?.name ?: "", onBack) }
        if (err.isNotEmpty()) item { SmallNote(err, color = RecRed) }
        val l = list
        if (l == null && err.isEmpty()) item { CircularProgressIndicator(Modifier.padding(20.dp), color = MaterialTheme.colorScheme.primary) }
        if (l != null && l.isEmpty()) item { GlassCard { Text("No alerts yet.") } }
        items(l ?: emptyList(), key = { it.time.toString() + it.type }) { e ->
            var pic by remember(e) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(e) {
                val c = camOf(camId) ?: return@LaunchedEffect
                if (e.snap.isNotEmpty()) pic = withContext(Dispatchers.IO) { runCatching { val b = Net.get(c, "/event/${e.snap}").bytes(); BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
            }
            EventRow(e, pic)
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
fun EventRow(e: CamEvent, pic: Bitmap?) {
    Spacer(Modifier.height(10.dp))
    GlassCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.width(96.dp).height(64.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            else Bubble(eventIcon(e.type), size = 44.dp, red = e.type == "motion" || e.type == "cry")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                SmallNote("${Fmt.day(e.time)} · ${Fmt.clockSec(e.time)}")
            }
        }
    }
}
