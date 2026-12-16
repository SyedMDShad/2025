package bd.shad.madrasa

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed class Screen {
    data object Home : Screen()
    data object Money : Screen()
    data object Settings : Screen()
    data object Profile : Screen()
    data object Backup : Screen()
    data class List(val key: String, val preset: Map<String, String> = emptyMap()) : Screen()
    data class Detail(val key: String, val id: Long) : Screen()
    /** target = a module key or a child collection name. */
    data class Form(val target: String, val id: Long = 0L, val preset: Map<String, String> = emptyMap()) : Screen()
    data object Posters : Screen()
    data class PosterEdit(val id: Long) : Screen()
    data object Seal : Screen()
    data object Attendance : Screen()
    data object Hifz : Screen()
    data class HifzStudent(val id: Long) : Screen()
    data object Guardians : Screen()
    data class Certificate(val studentId: Long = 0L) : Screen()
    data object IdCards : Screen()
    data object Fees : Screen()
    data object Salary : Screen()
    data object Building : Screen()
    data class Marks(val examId: Long) : Screen()
    data class Results(val examId: Long) : Screen()
}

enum class Tab(val label: String) { HOME("Home"), STUDENTS("Students"), MONEY("Money"), SETTINGS("Settings") }

object Nav {
    var tab by mutableStateOf(Tab.HOME)
    val stack = mutableStateListOf<Screen>(Screen.Home)

    fun root(t: Tab): Screen = when (t) {
        Tab.HOME -> Screen.Home
        Tab.STUDENTS -> Screen.List("students")
        Tab.MONEY -> Screen.Money
        Tab.SETTINGS -> Screen.Settings
    }

    fun pick(t: Tab) { tab = t; stack.clear(); stack.add(root(t)) }
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; if (tab != Tab.HOME) { pick(Tab.HOME); return true }; return false }
    /** Replaces the top page (used after saving a new record, to show it). */
    fun replace(s: Screen) { if (stack.isNotEmpty()) stack[stack.lastIndex] = s else stack.add(s) }
    val top: Screen get() = stack.last()
}

/** Small helpers that need the running activity. */
object Ui {
    lateinit var act: MainActivity

    fun toast(msg: String) = Toast.makeText(act, msg, Toast.LENGTH_SHORT).show()

    fun call(phone: String) {
        if (phone.isBlank()) { toast("No phone number saved"); return }
        runCatching { act.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' }))) }
            .onFailure { toast("No phone app found") }
    }

    fun sms(phones: kotlin.collections.List<String>, text: String = "") {
        val nums = phones.map { p -> p.filter { it.isDigit() || it == '+' } }.filter { it.isNotBlank() }.distinct()
        if (nums.isEmpty()) { toast("No phone number saved"); return }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + nums.joinToString(";")))
        if (text.isNotBlank()) i.putExtra("sms_body", text)
        runCatching { act.startActivity(i) }.onFailure { toast("No messages app found") }
    }

    fun shareText(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        act.startActivity(Intent.createChooser(i, "Share"))
    }

    fun copy(text: String) {
        val cm = act.getSystemService(android.content.ClipboardManager::class.java)
        cm.setPrimaryClip(android.content.ClipData.newPlainText("SYED Madrasa", text))
        toast("Copied")
    }
}
