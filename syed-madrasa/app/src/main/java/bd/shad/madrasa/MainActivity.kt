package bd.shad.madrasa

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private var onPhoto: ((String) -> Unit)? = null
    private var onSaveZip: ((Uri?) -> Unit)? = null
    private var onOpenZip: ((Uri?) -> Unit)? = null

    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val cb = onPhoto; onPhoto = null
        if (uri != null && cb != null) {
            runCatching { savePhoto(uri) }.onSuccess(cb).onFailure { Ui.toast("Could not use that photo") }
        }
    }
    private val zipSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { onSaveZip?.invoke(it); onSaveZip = null }
    private val zipOpener = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onOpenZip?.invoke(it); onOpenZip = null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Ui.act = this
        Db.init(applicationContext)
        setContent { MadrasaTheme { Root() } }
    }

    override fun onResume() { super.onResume(); Ui.act = this }

    fun pickPhoto(cb: (String) -> Unit) {
        onPhoto = cb
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun saveZip(name: String, cb: (Uri?) -> Unit) { onSaveZip = cb; zipSaver.launch(name) }
    fun openZip(cb: (Uri?) -> Unit) { onOpenZip = cb; zipOpener.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }

    /** Copies a picked photo into the app (small, square-ish), so it stays even if the original is deleted. */
    private fun savePhoto(uri: Uri): String {
        val src = ImageDecoder.createSource(contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            val w = info.size.width; val h = info.size.height
            val scale = 700f / maxOf(w, h)
            if (scale < 1f) dec.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val name = "photo_${Db.newId()}.jpg"
        FileOutputStream(File(Db.photoDir, name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return name
    }
}

@Composable
fun Root() {
    BackHandler(enabled = Nav.stack.size > 1 || Nav.tab != Tab.HOME) { Nav.back() }
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        val top = Nav.top
        AnimatedContent(targetState = top, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { s ->
            Box(Modifier.fillMaxSize()) { ScreenFor(s) }
        }
        if (Nav.stack.size == 1) {
            TabBar(Nav.tab, Modifier.align(Alignment.BottomCenter)) { Nav.pick(it) }
        }
    }
    }
}

@Composable
fun ScreenFor(s: Screen) {
    when (s) {
        Screen.Home -> HomeScreen()
        Screen.Money -> MoneyScreen()
        Screen.Settings -> SettingsScreen()
        Screen.Profile -> ProfileScreen()
        Screen.Backup -> BackupScreen()
        is Screen.List -> ListScreen(Modules.byKey(s.key), s.preset)
        is Screen.Detail -> DetailScreen(Modules.byKey(s.key), s.id)
        is Screen.Form -> FormScreen(s.target, s.id, s.preset)
        Screen.Posters -> PostersScreen()
        is Screen.PosterEdit -> PosterEditScreen(s.id)
        Screen.Seal -> SealScreen()
        Screen.Attendance -> AttendanceScreen()
        Screen.Hifz -> HifzScreen()
        is Screen.HifzStudent -> HifzStudentScreen(s.id)
        Screen.Guardians -> GuardiansScreen()
        is Screen.Certificate -> CertificateScreen(s.studentId)
        Screen.IdCards -> IdCardScreen()
        Screen.Fees -> FeesScreen()
        Screen.Salary -> SalaryScreen()
        Screen.Building -> BuildingScreen()
        is Screen.Marks -> MarksScreen(s.examId)
        is Screen.Results -> ResultsScreen(s.examId)
    }
}

@Composable
fun TabBar(current: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 22.dp, vertical = 10.dp).fillMaxWidth().height(66.dp)
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x33B0284F), spotColor = Color(0x33B0284F))
            .clip(shape).background(if (isDark()) Color(0xF2301018) else Color(0xF5FFF7F9)).border(1.dp, Glass.edge(), shape).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Tab.entries.forEach { t ->
            val sel = t == current
            val icon = when (t) { Tab.HOME -> Icons.Filled.Home; Tab.STUDENTS -> Icons.Filled.School; Tab.MONEY -> Icons.Filled.Payments; Tab.SETTINGS -> Icons.Filled.Settings }
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onPick(t) }.semantics { contentDescription = t.label + " tab" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Icon(icon, null, tint = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 11.sp, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
