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

/** Opens the page that brings the old apps' data over and then removes them (movein/MoveIn.kt). */
@Composable
fun OldAppsCard() {
    val ctx = LocalContext.current
    GlassCard {
        SmallNote("Loan Book, Gold Update and Bazar are in this app now. If an old one is still on this phone, open this page: what you saved there comes over first, then the old app can go.")
        Spacer(Modifier.height(12.dp))
        GhostButton("Old apps", { bd.shad.movein.MoveIn.open(ctx) }, icon = Icons.Filled.MoveToInbox)
    }
}
