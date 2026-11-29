package com.saad.netpulse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogScreen() {
    val ctx = LocalContext.current
    var rows by remember { mutableStateOf(listOf<LogRow>()) }
    LaunchedEffect(Unit) {
        while (true) {
            rows = withContext(Dispatchers.IO) { Db.get(ctx).cells(400) }
            delay(10_000)
        }
    }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            NCard {
                Title(L.t("Signal log", "সিগন্যাল লগ"))
                Text(
                    L.t("A row is saved about every 15 minutes while NetPulse runs, so you can see where and when the signal was weak.",
                        "NetPulse চললে প্রায় প্রতি ১৫ মিনিটে একটি এন্ট্রি সেভ হয়, তাই কখন সিগন্যাল দুর্বল ছিল দেখা যায়।"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (rows.isEmpty()) {
            item { NCard { Text(L.t("No entries yet.", "এখনো কোনো এন্ট্রি নেই।")) } }
        }
        items(rows) { r ->
            NCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${fmt.format(Date(r.ts))}  ${r.net} ${r.band.ifEmpty { r.tech }}", fontSize = 13.sp)
                    Text("${r.rsrp} dBm", fontSize = 13.sp, color = rsrpColor(r.rsrp))
                }
                Text("RSRQ ${r.rsrq}  SNR ${r.snr}  PCI ${r.pci}  CI ${r.cid}  TAC ${r.tac}", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
