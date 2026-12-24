package bd.shad.madrasa.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun Root() = Box(Modifier.fillMaxSize().background(C.bg)) {
    val keep = rememberSaveableStateHolder()
    LaunchedEffect(Nav.closed.size) { Nav.closed.toList().forEach { keep.removeState(it) }; Nav.closed.clear() }
    var depth by remember { mutableStateOf(1) }; val top = Nav.top; val deeper = Nav.stack.size > depth; SideEffect { depth = Nav.stack.size }
    AnimatedContent(top, transitionSpec = { (fadeIn(tween(170)) + slideInHorizontally(tween(210)) { if (deeper) it / 14 else -it / 20 }) togetherWith fadeOut(tween(90)) }, contentKey = { it.key }, label = "page") { r -> keep.SaveableStateProvider(r.key) { Open(r) } }
    if (!Nav.deep) TabBar(Modifier.align(Alignment.BottomCenter))
    OverHost()
    if (Busy.text.isNotBlank()) Box(Modifier.fillMaxSize().background(Color(0xCC0D1322)).clickable(remember { MutableInteractionSource() }, null) { }, contentAlignment = Alignment.Center) { Text(Busy.text, style = T.title, color = Color(0xFFFBF5E6), textAlign = TextAlign.Center, modifier = Modifier.padding(40.dp)) }
}

@Composable
fun Open(r: Route) { when (r.name) {
    "home" -> HomePage(); "students" -> StudentsPage(true); "money" -> MoneyPage(true); "tools" -> ToolsPage(true); "settings" -> SettingsPage(true)
    "list" -> ListPage(r); "record" -> if (r["kind"] == "student") StudentPage(r) else RecordPage(r); "form" -> FormPage(r); "search" -> SearchPage()
    "student" -> StudentPage(r); "student-form" -> StudentForm(r); "attendance" -> AttendancePage(r); "attendance-student" -> AttendanceStudent(r); "guardians" -> GuardiansPage(); "idcards" -> IdCardsPage()
    "hifz" -> HifzPage(); "hifz-student" -> HifzStudent(r); "exams" -> ExamsPage(); "exam" -> ExamPage(r); "subjects" -> SubjectsPage(r); "marks" -> MarksPage(r); "results" -> ResultsPage(r)
    "fees" -> FeesPage(); "fee-student" -> FeeStudent(r); "salary" -> SalaryPage(r); "salary-staff" -> SalaryStaff(r); "funds" -> FundsPage(); "fund" -> FundPage(r); "book" -> BookPage(r); "menu" -> MenuPage()
    "posters" -> PostersPage(); "poster" -> PosterPage(r); "seal" -> SealPage()
    "details" -> DetailsPage(r); "edit-classes" -> EditClasses(); "edit-funds" -> EditFunds(); "grades" -> GradesPage(); "years" -> YearsPage(); "new-year" -> NewYearPage(r); "backup" -> BackupPage(); "trash" -> TrashPage(); "moved" -> MovedPage(); "update" -> UpdatePage()
    else -> Page("Not here") { }
} }

@Composable
private fun TabBar(m: Modifier) { val line = C.line
    Row(m.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) { }.background(C.card).drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.navigationBarsPadding().height(70.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab.entries.forEach { t -> val on = Nav.tab == t; val icon = when (t) { Tab.HOME -> Icons.Rounded.Home; Tab.STUDENTS -> Icons.Rounded.School; Tab.MONEY -> Icons.Rounded.AccountBalanceWallet; Tab.TOOLS -> Icons.Rounded.GridView; Tab.SETTINGS -> Icons.Rounded.Settings }
            Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { Nav.pick(t) }.semantics { role = Role.Tab; selected = on }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(34.dp, 34.dp).clip(Arch).background(if (on) C.lapis else Color.Transparent), contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (on) Color(0xFFFFFDF6) else C.soft, modifier = Modifier.padding(top = if (on) 5.dp else 0.dp).size(if (on) 19.dp else 23.dp)) }
                Text(t.label, style = T.tiny, color = if (on) C.lapisText else C.soft, maxLines = 1) } } }
}
