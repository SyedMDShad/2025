package bd.shad.cctv

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Passwords that are tried when a recorder is added. They are never shown. */
@Composable
internal fun PasswordsCard() {
    var newPw by remember { mutableStateOf("") }
    Glass(Modifier.fillMaxWidth()) {
        InfoLine("When you add a recorder, these are tried one by one, slowly, so the recorder doesn't lock. They stay encrypted on this phone.")
        Gap(8)
        for ((i, _) in Store.savedPasswords.withIndex()) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Key, null, tint = Lime, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text("Password ${i + 1}", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
            RoundIcon(Icons.Rounded.Delete, "Delete", { Store.removePassword(i) }, tint = InkSoft, size = 34)
        }
        Gap(6)
        Field(newPw, { newPw = it }, "Add a password", password = true)
        Gap(14)
        GhostButton("Save password", Modifier.fillMaxWidth(), Icons.Rounded.Add) { Store.addPassword(newPw); newPw = "" }
    }
}
