package com.saad.netpulse

import android.Manifest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun NCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = isDarkNow()
    val style = UiState.style
    val shape = when (style) {
        "glass" -> RoundedCornerShape(24.dp)
        "flat" -> RoundedCornerShape(6.dp)
        else -> RoundedCornerShape(12.dp)
    }
    val container = when (style) {
        "glass" -> if (dark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.62f)
        "flat" -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = MaterialTheme.colorScheme.onSurface),
        border = if (style == "glass") BorderStroke(1.dp, Color.White.copy(alpha = if (dark) 0.18f else 0.9f))
        else if (style == "flat") BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (style == "classic") 1.dp else 0.dp)
    ) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
fun DevFooter() {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        Text("Developed by Syed MD Shad", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c)
        Text("Shad.Linux@Gmail.Com", fontSize = 12.sp, color = c, modifier = Modifier.clickable {
            try { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:Shad.Linux@Gmail.Com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (t: Throwable) { }
        })
        Text("+8801756684429", fontSize = 12.sp, color = c, modifier = Modifier.clickable {
            try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+8801756684429")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (t: Throwable) { }
        })
    }
}

@Composable
fun Title(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
fun SelChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val pad = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    if (selected) {
        Button(onClick = onClick, contentPadding = pad) { Text(text, fontSize = 13.sp, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, contentPadding = pad) { Text(text, fontSize = 13.sp, maxLines = 1) }
    }
}

@Composable
fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(options.size) { i ->
            val (key, label) = options[i]
            SelChip(label, key == selected) { onSelect(key) }
        }
    }
}

@Composable
fun KvRow(k: String, v: String, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = color, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun PermissionCard() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    val usage = remember(tick) { Collector.hasAccess(ctx) }
    val loc = remember(tick) { NetInfo.hasLocation(ctx) }
    val phone = remember(tick) { NetInfo.hasPhone(ctx) }
    val notif = remember(tick) { Build.VERSION.SDK_INT < 33 || NetInfo.has(ctx, Manifest.permission.POST_NOTIFICATIONS) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    if (!(usage && loc && phone && notif)) {
        NCard {
            Title(L.t("Permissions", "Permission"))
            if (!usage) {
                Text(L.t("Optional: Usage access adds history from before install and per-app usage. Counting works without it. If Android blocks it: Settings > Apps > NetPulse > ⋮ > Allow restricted settings.",
                    "ঐচ্ছিক: Usage access দিলে install-এর আগের হিসাব ও অ্যাপ-ভিত্তিক ব্যবহার পাওয়া যায়। না দিলেও গণনা চলে। Android ব্লক করলে: Settings > Apps > NetPulse > ⋮ > Allow restricted settings।"), fontSize = 13.sp)
                Button(onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (t: Throwable) {
                        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, modifier = Modifier.padding(top = 6.dp)) { Text(L.t("Grant usage access", "Usage access দিন")) }
            }
            if (!(loc && phone && notif)) {
                Text(L.t("Location + Phone + Notification permissions are needed for cell/Wi-Fi info and the speed notification.", "সেল/ওয়াইফাই তথ্য ও স্পিড নোটিফিকেশনের জন্য Location, Phone, Notification permission দরকার।"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Button(onClick = {
                    val l = ArrayList<String>()
                    l.add(Manifest.permission.ACCESS_FINE_LOCATION)
                    l.add(Manifest.permission.ACCESS_COARSE_LOCATION)
                    l.add(Manifest.permission.READ_PHONE_STATE)
                    if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
                    launcher.launch(l.toTypedArray())
                }, modifier = Modifier.padding(top = 6.dp)) { Text(L.t("Grant permissions", "Permission দিন")) }
            }
        }
    }
}
