package bd.shad.madrasa

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ---------------- Money tab ----------------
@Composable
fun MoneyScreen() {
    var month by rememberSaveableString(Fmt.thisMonth())
    val rec = Logic.receiptsIn(month)
    val fees = Logic.feesIn(month).sumOf { it.num("amount") }
    val salaries = Logic.salariesFor(month).sumOf { Logic.net(it) }
    val meals = Logic.mealsIn(month).sumOf { it.num("cost") }
    val stock = Logic.stockCostIn(month).sumOf { it.num("cost") }
    val build = Logic.buildSpentIn(month).sumOf { it.num("amount") }
    val donations = rec.sumOf { it.num("amount") }
    val inn = donations + fees; val out = salaries + meals + stock + build
    Page("Money", "Donations, fees and spending", root = true) {
        item {
            MonthBar(month) { month = it }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("came in", Fmt.tk(inn), Modifier.weight(1f), Good)
                Stat("went out", Fmt.tk(out), Modifier.weight(1f), Bad)
            }
            GlassCard(Modifier.padding(bottom = 12.dp), strong = true) {
                Text("Balance this month", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Fmt.tk(inn - out), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (inn - out >= 0) Good else Bad)
            }
            SectionLabel("Donations by fund")
            val byFund = Lists.funds.map { f -> f to rec.filter { it["fund"] == f }.sumOf { it.num("amount") } }.filter { it.second > 0 }
            if (byFund.isEmpty()) EmptyCard("No donations written for ${Fmt.month(month)}.", Icons.Filled.Receipt)
            byFund.forEachIndexed { i, (f, v) ->
                GroupRow(i == 0, i == byFund.lastIndex, onClick = { Nav.go(Screen.List("receipts", mapOf("fund" to f))) }) {
                    Text(f, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(Fmt.tk(v), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            SectionLabel("Everything else")
            val rows = listOf(
                Triple("Student fees", fees, Screen.Fees as Screen), Triple("Salaries paid", -salaries, Screen.Salary),
                Triple("Boarding bazaar", -meals, Screen.List("meals")), Triple("Kitchen stock bought", -stock, Screen.List("stock")),
                Triple("Building work", -build, Screen.Building))
            rows.forEachIndexed { i, (label, v, s) ->
                GroupRow(i == 0, i == rows.lastIndex, onClick = { Nav.go(s) }) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text((if (v < 0) "− " else "") + Fmt.tk(kotlin.math.abs(v)), style = MaterialTheme.typography.labelLarge, color = if (v < 0) Bad else Good)
                }
            }
            Spacer(Modifier.height(14.dp))
            ActionGrid(listOf(
                ("New receipt" to Icons.Filled.Add) to { Nav.go(Screen.Form("receipts")) },
                ("Print month" to Icons.Filled.Print) to { Papers.moneyMonth(month) },
                ("Fees" to Icons.Filled.Payments) to { Nav.go(Screen.Fees) },
                ("Salary sheet" to Icons.Filled.AccountBalanceWallet) to { Nav.go(Screen.Salary) },
                ("Building fund" to Icons.Filled.Apartment) to { Nav.go(Screen.Building) },
                ("All receipts" to Icons.Filled.Receipt) to { Nav.go(Screen.List("receipts")) }
            ))
        }
    }
}

// ---------------- Fees ----------------
@Composable
fun FeesScreen() {
    var month by rememberSaveableString(Fmt.thisMonth())
    var cls by rememberSaveableString("")
    var show by rememberSaveableString("All")
    var pay by remember { mutableStateOf<Rec?>(null) }
    val all = Logic.studying(cls)
    val withFee = all.filter { it.num("fee") > 0 }
    val list = when (show) { "Due" -> withFee.filter { Logic.feeDue(it, month) > 0 }; "Paid" -> all.filter { Logic.feesPaid(it.id, month).isNotEmpty() }; else -> all }
    val expected = withFee.sumOf { it.num("fee") }
    val got = all.sumOf { s -> Logic.feesPaid(s.id, month).sumOf { it.num("amount") } }
    Page("Fees", "Tap a student to take a payment") {
        item {
            MonthBar(month) { month = it }
            ClassChips(cls, allowAll = true) { cls = it }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("collected", Fmt.tk(got), Modifier.weight(1f), Good)
                Stat("still due", Fmt.tk(withFee.sumOf { Logic.feeDue(it, month) }), Modifier.weight(1f), Bad)
            }
            if (expected > 0) { ProgressBar((withFee.sumOf { Logic.monthlyPaid(it.id, month) } / expected).toFloat().coerceIn(0f, 1f)); Spacer(Modifier.height(12.dp)) }
            ChoiceChips(listOf("All", "Due", "Paid"), show) { show = it }
            Spacer(Modifier.height(10.dp))
            if (all.isEmpty()) EmptyCard("Add students and their monthly fee first (0 for free students).", Icons.Filled.Payments)
        }
        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
            val due = Logic.feeDue(s, month)
            val paid = Logic.feesPaid(s.id, month).sumOf { it.num("amount") }
            RecordRow(s["name"], listOf(s["cls"], if (s.num("fee") > 0) "Fee " + Fmt.tk(s.num("fee")) else "No monthly fee").joinToString(" · "),
                when { s.num("fee") <= 0 && paid > 0 -> "Paid " + Fmt.tk(paid); s.num("fee") <= 0 -> ""; due > 0 -> "Due " + Fmt.tk(due); else -> "Paid" },
                i == 0, i == list.lastIndex, { PhotoAvatar(s["photo"], s["name"], 40.dp) },
                trailColor = if (due > 0) Bad else Good) {
                pay = Rec(0, mapOf("student" to s.id.toString(), "month" to month, "kind" to "Monthly fee",
                    "amount" to (if (due > 0) Fmt.num(due).replace(",", "") else ""), "date" to Fmt.today(), "method" to "Cash"))
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            ActionGrid(listOf(
                ("Print fee list" to Icons.Filled.Print) to { Papers.feesSheet(month, cls) },
                ("Message dues" to Icons.Filled.Sms) to {
                    val dueList = withFee.filter { Logic.feeDue(it, month) > 0 }
                    if (dueList.none { it["phone"].isNotBlank() }) Ui.toast("No guardian phones for students with dues")
                    else Ui.sms(dueList.map { it["phone"] }, "Assalamu alaikum. A gentle reminder: the madrasa fee for ${Fmt.month(month)} is still due. — ${Docs.name()}")
                }
            ))
        }
    }
    pay?.let { p -> FeePayDialog(p) { pay = null } }
}

@Composable
private fun FeePayDialog(start: Rec, close: () -> Unit) {
    var f by remember { mutableStateOf(start.f) }
    fun v(k: String) = f[k].orEmpty()
    fun set(k: String, x: String) { f = f + (k to x) }
    val s = Db.get("students", start.long("student"))
    val earlier = Logic.feesPaid(start.long("student"), v("month"))
    AlertDialog(onDismissRequest = close, title = { Text("Payment from ${s?.get("name") ?: ""}") },
        text = {
            Column(Modifier.verticalScrollable()) {
                ChoiceChips(Logic.feeKinds, v("kind")) { set("kind", it) }
                Spacer(Modifier.height(8.dp))
                MonthBar(v("month")) { set("month", it) }
                Input("Amount (Tk)", v("amount"), { set("amount", it) }, type = FType.MONEY)
                ChoiceChips(Lists.payMethods, v("method")) { set("method", it) }
                Spacer(Modifier.height(8.dp))
                PickerField("Paid on", Fmt.date(v("date")), Icons.Filled.Event) { pickDate(v("date")) { set("date", it) } }
                Input("Note", v("note"), { set("note", it) })
                if (earlier.isNotEmpty()) {
                    SectionLabel("Already paid for ${Fmt.month(v("month"))}")
                    earlier.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e["kind"] + " · " + Fmt.tk(e.num("amount")) + " · " + Fmt.date(e["date"]), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { Papers.feeReceipt(e) }) { Text("Print") }
                            TextButton(onClick = { Db.delete("fee_pay", e.id) }) { Text("Delete", color = Bad) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            if ((v("amount").replace(",", "").toDoubleOrNull() ?: 0.0) <= 0) { Ui.toast("Write the amount"); return@TextButton }
            val saved = Db.put("fee_pay", Rec(0, f + ("amount" to v("amount").replace(",", ""))))
            Ui.toast("Saved")
            close()
            if (Db.profile()["feeReceipt"] == "1") Papers.feeReceipt(saved)
        }) { Text("Save payment") } },
        dismissButton = { TextButton(onClick = close) { Text("Close") } })
}

// ---------------- Salary ----------------
@Composable
fun SalaryScreen() {
    var month by rememberSaveableString(Fmt.thisMonth())
    var edit by remember { mutableStateOf<Rec?>(null) }
    val staff = Logic.working()
    val paidList = staff.mapNotNull { Logic.salaryOf(it.id, month) }.filter { it.yes("paid") }
    val totalDue = staff.sumOf { s -> Logic.salaryOf(s.id, month)?.let { Logic.net(it) } ?: s.num("salary") }
    Page("Salary Sheet", "Tap a person to pay or change this month") {
        item {
            MonthBar(month) { month = it }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("this month", Fmt.tk(totalDue), Modifier.weight(1f))
                Stat("paid", "${paidList.size} of ${staff.size}", Modifier.weight(1f), Good)
            }
            if (staff.isEmpty()) {
                EmptyCard("Add teachers and staff with their monthly salary first.", Icons.Filled.People)
                GhostButton("Add staff", { Nav.go(Screen.Form("staff")) }, icon = Icons.Filled.Add)
            }
        }
        itemsIndexed(staff, key = { _, s -> s.id }) { i, s ->
            val p = Logic.salaryOf(s.id, month)
            val net = p?.let { Logic.net(it) } ?: s.num("salary")
            RecordRow(s["name"], s["role"] + " · " + Fmt.tk(net) + (if (p != null && (p.num("bonus") > 0 || p.num("deduction") > 0 || p.num("advance") > 0)) " (changed)" else ""),
                if (p?.yes("paid") == true) "Paid" else "Not paid", i == 0, i == staff.lastIndex,
                { PhotoAvatar(s["photo"], s["name"], 40.dp) }, trailColor = if (p?.yes("paid") == true) Good else Warn) {
                edit = p ?: Rec(0, mapOf("staff" to s.id.toString(), "month" to month, "basic" to Fmt.num(s.num("salary")).replace(",", ""),
                    "date" to Fmt.today(), "method" to "Cash"))
            }
        }
        if (staff.isNotEmpty()) item {
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Print salary sheet", { Papers.salarySheet(month) }, icon = Icons.Filled.Print)
        }
    }
    edit?.let { e -> SalaryDialog(e) { edit = null } }
}

@Composable
private fun SalaryDialog(start: Rec, close: () -> Unit) {
    var f by remember { mutableStateOf(start.f) }
    fun v(k: String) = f[k].orEmpty()
    fun set(k: String, x: String) { f = f + (k to x) }
    val s = Db.get("staff", start.long("staff"))
    val net = Logic.net(Rec(0, f))
    AlertDialog(onDismissRequest = close, title = { Text((s?.get("name") ?: "Salary") + " · " + Fmt.month(v("month"))) },
        text = {
            Column(Modifier.verticalScrollable()) {
                Input("Salary (Tk)", v("basic"), { set("basic", it) }, type = FType.MONEY)
                Input("Bonus (Tk)", v("bonus"), { set("bonus", it) }, type = FType.MONEY)
                Input("Cut (Tk)", v("deduction"), { set("deduction", it) }, type = FType.MONEY, hint = "e.g. days absent")
                Input("Advance taken (Tk)", v("advance"), { set("advance", it) }, type = FType.MONEY)
                Text("To pay: " + Fmt.tk(net), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("Paid", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    AccentSwitch(v("paid") == "1", { set("paid", if (it) "1" else "") }, "Paid")
                }
                if (v("paid") == "1") {
                    ChoiceChips(Lists.payMethods, v("method")) { set("method", it) }
                    Spacer(Modifier.height(8.dp))
                    PickerField("Paid on", Fmt.date(v("date")), Icons.Filled.Event) { pickDate(v("date")) { set("date", it) } }
                }
                Input("Note", v("note"), { set("note", it) })
            }
        },
        confirmButton = { TextButton(onClick = { Db.put("salary_pay", Rec(start.id, f)); close() }) { Text("Save") } },
        dismissButton = {
            Row {
                if (start.id != 0L) TextButton(onClick = { Db.delete("salary_pay", start.id); close() }) { Text("Reset", color = Bad) }
                TextButton(onClick = close) { Text("Cancel") }
            }
        })
}

// ---------------- Building fund ----------------
@Composable
fun BuildingScreen() {
    val p = Db.profile()
    var editTarget by remember { mutableStateOf(false) }
    val got = Logic.buildCollected(); val spent = Logic.buildSpent(); val target = p.num("bfTarget")
    val donors = Db.all("receipts").filter { it["fund"] == "Building fund" }
    Page("Building Fund", p["bfName"].ifBlank { "Collections and spending for building work" }) {
        item {
            GlassCard(Modifier.padding(bottom = 12.dp), strong = true) {
                Text("Collected", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Fmt.tk(got), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold))
                if (target > 0) {
                    Spacer(Modifier.height(10.dp)); ProgressBar((got / target).toFloat())
                    SmallNote("${(got * 100 / target).toInt()}% of ${Fmt.tk(target)} · ${Fmt.tk((target - got).coerceAtLeast(0.0))} still needed", Modifier.padding(top = 6.dp))
                } else SmallNote("Set a target to see how far along it is.", Modifier.padding(top = 6.dp))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("spent", Fmt.tk(spent), Modifier.weight(1f), Bad)
                Stat("in hand", Fmt.tk(got - spent), Modifier.weight(1f), if (got - spent >= 0) Good else Bad)
                Stat("donors", donors.map { it["donor"].trim().lowercase() }.toSet().size.toString(), Modifier.weight(1f))
            }
            ActionGrid(listOf(
                ("Add donation" to Icons.Filled.Add) to { Nav.go(Screen.Form("receipts", 0L, mapOf("fund" to "Building fund"))) },
                ("Add spending" to Icons.Filled.RemoveCircleOutline) to { Nav.go(Screen.Form("bf_exp")) },
                ("Donations" to Icons.Filled.Receipt) to { Nav.go(Screen.List("receipts", mapOf("fund" to "Building fund"))) },
                ("Spending" to Icons.Filled.Construction) to { Nav.go(Screen.List("bf_exp")) },
                ("Set target" to Icons.Filled.Flag) to { editTarget = true },
                ("Print statement" to Icons.Filled.Print) to { Papers.buildingStatement() }
            ))
        }
    }
    if (editTarget) {
        var name by remember { mutableStateOf(p["bfName"]) }
        var t by remember { mutableStateOf(p["bfTarget"]) }
        AlertDialog(onDismissRequest = { editTarget = false }, title = { Text("Building fund") },
            text = { Column {
                Input("Name of the work", name, { name = it }, hint = "e.g. New mosque floor")
                Input("Target (Tk)", t, { t = it }, type = FType.MONEY)
            } },
            confirmButton = { TextButton(onClick = { Db.saveProfile(Db.profile().with("bfName" to name, "bfTarget" to t.replace(",", ""))); editTarget = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editTarget = false }) { Text("Cancel") } })
    }
}
