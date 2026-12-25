package bd.shad.tax

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) bd.shad.movein.MoveIn.atStart(this)
        enableEdgeToEdge()
        Repo.init(this)
        setContent {
            var theme by remember { mutableIntStateOf(Repo.theme) }
            TaxTheme(theme) { App(onTheme = { theme = it; Repo.theme = it }) }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    CALC("Calculate", Icons.Filled.Calculate), SAVED("Saved", Icons.Filled.FolderOpen),
    RATES("Tax Rates", Icons.Filled.Percent), SETTINGS("Settings", Icons.Filled.Settings)
}

/** A page opened on top of the tabs. */
sealed class Page {
    data class EditRates(val ay: String?) : Page()   // null = add a new tax year
}

@Composable
fun App(onTheme: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<Page?>(null) }
    var ratesAy by rememberSaveable { mutableStateOf(Repo.draft.ay) }
    var pdfFor by remember { mutableStateOf<TaxInput?>(null) }
    val update = remember { UpdateState() }

    LaunchedEffect(Unit) { update.check(scope, manual = false) }
    BackHandler(enabled = page != null || tab != 0) { if (page != null) page = null else tab = 0 }

    Box(Modifier.fillMaxSize()) {
        MeshBackground()
        AnimatedContent(targetState = page to tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { (p, t) ->
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (p) {
                    is Page.EditRates -> EditRatesScreen(p.ay, onDone = { ay -> if (ay != null) ratesAy = ay; page = null })
                    null -> when (Tab.entries[t]) {
                        Tab.CALC -> CalcScreen(onPdf = { pdfFor = it }, onRates = { ratesAy = Repo.draft.ay; tab = Tab.RATES.ordinal })
                        Tab.SAVED -> SavedScreen(onOpen = { Repo.open(it); tab = Tab.CALC.ordinal }, onPdf = { pdfFor = it },
                            onNew = { Repo.newDraft(); tab = Tab.CALC.ordinal })
                        Tab.RATES -> RatesScreen(ratesAy, onYear = { ratesAy = it }, onEdit = { page = Page.EditRates(it) },
                            onAdd = { page = Page.EditRates(null) }, onUse = { ay -> Repo.updateDraft(Repo.draft.copy(ay = ay)); tab = Tab.CALC.ordinal })
                        Tab.SETTINGS -> SettingsScreen(update, onTheme = onTheme)
                    }
                }
            }
        }
        if (page == null) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)) {
                TabBar(tab) { tab = it }
            }
        }
        pdfFor?.let { PdfDialog(it, onDismiss = { pdfFor = null }) }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier.padding(horizontal = 22.dp).fillMaxWidth()
            .shadow(if (isDark()) 0.dp else 18.dp, shape, ambientColor = Color(0x44557A10), spotColor = Color(0x44557A10))
            .clip(shape).background(if (isDark()) Color(0xF0161C12) else Color(0xF2FCFEF6)).border(1.dp, Glass.edge(), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Tab.entries.forEachIndexed { i, t ->
            val sel = i == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                    .background(if (sel) AccentBrushH else SolidColor(Color.Transparent))
                    .clickable { onSelect(i) }.padding(vertical = 7.dp).semantics { contentDescription = t.label },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(t.icon, null, tint = if (sel) OnAccent else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Text(t.label, fontSize = 10.5.sp, maxLines = 1, color = if (sel) OnAccent else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Space at the bottom of each tab so the last card is not hidden behind the tab bar. */
@Composable
fun TabBarSpace() = Spacer(Modifier.height(110.dp))
