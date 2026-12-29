package bd.shad.cam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Recordings that are on a camera phone. */
@Composable
fun RemoteClipsScreen(camId: String, onBack: () -> Unit, onPlay: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var err by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        val c = camOf(camId) ?: return@LaunchedEffect
        val r = withContext(Dispatchers.IO) { runCatching { JSONArray(Net.get(c, "/clips", 20_000).text()) } }
        r.onSuccess { a -> list = (0 until a.length()).map { a.getJSONObject(it) }; err = "" }.onFailure { err = "Could not reach the camera." }
    }
    fun act(what: String, name: String) {
        val c = camOf(camId) ?: return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Net.getJson(c, "/cmd?do=$what&name=${Net.enc(name)}") } }
            reload++
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item { PageHeader("Recordings on camera", camOf(camId)?.name ?: "", onBack) }
        if (err.isNotEmpty()) item { SmallNote(err, color = RecRed) }
        if (note.isNotEmpty()) item { SmallNote(note, Modifier.padding(bottom = 8.dp), color = LiveMint) }
        val l = list
        if (l == null && err.isEmpty()) item { CircularProgressIndicator(Modifier.padding(20.dp), color = MaterialTheme.colorScheme.primary) }
        if (l != null && l.isEmpty()) item { GlassCard { Text("No recordings on this camera yet.") } }
        items(l ?: emptyList(), key = { it.optString("name") }) { o ->
            val name = o.optString("name")
            var thumb by remember(name) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(name) {
                val c = camOf(camId) ?: return@LaunchedEffect
                thumb = withContext(Dispatchers.IO) { runCatching { val b = Net.get(c, "/thumb/${Net.enc(name)}").bytes(); BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
            }
            ClipRow(thumb, Mode.of(o.optString("mode")), o.optLong("start"), o.optLong("dur"), o.optLong("size"), o.optBoolean("locked"),
                onPlay = { onPlay(name) },
                actions = listOf(
                    (if (o.optBoolean("locked")) "Unlock" else "Lock") to { act(if (o.optBoolean("locked")) "unlockclip" else "lockclip", name) },
                    "Save to this phone" to {
                        note = "Saving…"
                        scope.launch {
                            val c = camOf(camId)
                            val ok = c != null && withContext(Dispatchers.IO) { runCatching { Clips.saveStream(ctx, name) { Net.get(c, "/clip/${Net.enc(name)}", 30_000) } }.getOrDefault(false) }
                            note = if (ok) "Saved to your gallery (Movies/SYED Cam)." else "Could not save it."
                        }
                    },
                    "Delete" to { act("delete", name) }
                ))
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}
