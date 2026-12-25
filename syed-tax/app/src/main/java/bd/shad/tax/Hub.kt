package bd.shad.tax

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The parts that came from other apps. Each is its own Activity in its own package, with its own data folder. */
private class Door(val label: String, val icon: ImageVector, val screen: Class<*>)

private val doors = listOf(
    Door("Loan Book", Icons.Filled.Handshake, bd.shad.loanbook.MainActivity::class.java),
    Door("Gold", Icons.Filled.Diamond, bd.shad.gold.MainActivity::class.java),
    Door("Bazar", Icons.Filled.ShoppingBasket, bd.shad.bazar.MainActivity::class.java)
)

/** One row at the top of the first page: tap to open that part, Back returns here. */
@Composable
fun AppDoors(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        doors.forEach { d ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Glass.fill())
                    .clickable { ctx.startActivity(Intent(ctx, d.screen)) }.padding(vertical = 12.dp, horizontal = 4.dp)
                    .semantics { contentDescription = "Open ${d.label}" },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Bubble(d.icon, size = 40.dp)
                Spacer(Modifier.height(6.dp))
                Text(d.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** How to bring the records over from the old separate apps (each has another signing key, so Android needs a file). */
@Composable
fun OldAppsCard() {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Filled.MoveToInbox, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Text("Bring your old records here", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(10.dp))
        listOf(
            "1. In the old Loan Book app: Settings, Save a backup file. Here: Loan Book, Settings, Restore from a backup file.",
            "2. In the old Gold Update app: Settings, Save a backup file. Here: Gold, Settings, Restore from a backup file.",
            "3. In the old Bazar app: Settings, Share file, and save it in My Files or Drive. Here: Bazar, Settings, bring the file back.",
            "Check that everything is here before you remove an old app."
        ).forEach { SmallNote(it, Modifier.padding(bottom = 8.dp)) }
    }
}
