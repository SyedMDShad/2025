package bd.shad.madrasa

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Buttons shown on a record's page. */
object Actions {
    private fun call(r: Rec) { if (r["phone"].isBlank()) Ui.toast("No phone number saved") else Ui.call(r["phone"]) }
    private fun sms(r: Rec) { if (r["phone"].isBlank()) Ui.toast("No phone number saved") else Ui.sms(listOf(r["phone"]), "") }

    val student: List<RecAction> get() = listOf(
        RecAction("Call guardian", Icons.Filled.Call) { call(it) },
        RecAction("Message", Icons.Filled.Sms) { sms(it) },
        RecAction("Fees", Icons.Filled.Payments) { Nav.go(Screen.Fees) },
        RecAction("Hifz progress", Icons.Filled.AutoStories) { Nav.go(Screen.HifzStudent(it.id)) },
        RecAction("Certificate", Icons.Filled.WorkspacePremium) { Nav.go(Screen.Form("certificates", 0L, mapOf("student" to it.id.toString()))) },
        RecAction("ID card", Icons.Filled.Badge) { Papers.idCards(listOf(it), false, Db.profile()["idValid"]) },
        RecAction("Print details", Icons.Filled.Print) { Papers.student(it) }
    )

    val staff: List<RecAction> get() = listOf(
        RecAction("Call", Icons.Filled.Call) { call(it) },
        RecAction("Message", Icons.Filled.Sms) { sms(it) },
        RecAction("Salary", Icons.Filled.AccountBalanceWallet) { Nav.go(Screen.Salary) },
        RecAction("ID card", Icons.Filled.Badge) { Papers.idCards(listOf(it), true, Db.profile()["idValid"]) }
    )

    val person: List<RecAction> get() = listOf(
        RecAction("Call", Icons.Filled.Call) { call(it) },
        RecAction("Message", Icons.Filled.Sms) { sms(it) }
    )

    val event: List<RecAction> get() = listOf(
        RecAction("Speakers", Icons.Filled.RecordVoiceOver) { Nav.go(Screen.List("speakers", mapOf("event" to it.id.toString()))) },
        RecAction("Volunteers", Icons.Filled.Groups) { Nav.go(Screen.List("volunteers", mapOf("event" to it.id.toString()))) },
        RecAction("Make poster", Icons.Filled.Palette) { e ->
            val p = Posters.fromEvent(e, Rec(0, mapOf("theme" to "Ruby", "size" to "A4")))
            val saved = Db.put("posters", p)
            Nav.go(Screen.PosterEdit(saved.id))
        },
        RecAction("Donations", Icons.Filled.Receipt) { Nav.go(Screen.List("receipts", mapOf("event" to it.id.toString()))) },
        RecAction("Print program", Icons.Filled.Print) { Docs.eventProgram(it) },
        RecAction("Print accounts", Icons.Filled.RequestQuote) { Docs.eventMoney(it) },
        RecAction("Message volunteers", Icons.Filled.Sms) { e ->
            val phones = Db.where("volunteers", "event", e.id.toString()).map { it["phone"] }.filter { it.isNotBlank() }
            if (phones.isEmpty()) Ui.toast("No volunteer phone numbers yet")
            else Ui.sms(phones, "Assalamu alaikum. ${e["title"]} on ${Fmt.date(e["date"])}" + (if (e["venue"].isNotBlank()) " at ${e["venue"]}" else "") + ".")
        }
    )

    val receipt: List<RecAction> get() = listOf(
        RecAction("Print receipt", Icons.Filled.Print) { Docs.receipt(it) },
        RecAction("Send to donor", Icons.Filled.Sms) { r ->
            if (r["phone"].isBlank()) Ui.shareText(Docs.receiptText(r)) else Ui.sms(listOf(r["phone"]), Docs.receiptText(r))
        },
        RecAction("Share", Icons.Filled.Share) { Ui.shareText(Docs.receiptText(it)) }
    )

    val notice: List<RecAction> get() = listOf(
        RecAction("Print notice", Icons.Filled.Print) { Docs.notice(it) },
        RecAction("Share", Icons.Filled.Share) { Ui.shareText(Docs.noticeText(it)) },
        RecAction("Send to guardians", Icons.Filled.Sms) { n ->
            val phones = Logic.studying().map { it["phone"] }.filter { it.isNotBlank() }.distinct()
            if (phones.isEmpty()) Ui.toast("No guardian phone numbers yet") else Ui.sms(phones, Docs.noticeText(n))
        }
    )

    val exam: List<RecAction> get() = listOf(
        RecAction("Enter marks", Icons.Filled.EditNote) { Nav.go(Screen.Marks(it.id)) },
        RecAction("Results", Icons.Filled.Leaderboard) { Nav.go(Screen.Results(it.id)) },
        RecAction("Print marksheets", Icons.Filled.Print) { Papers.marksheets(it) },
        RecAction("Print result sheet", Icons.Filled.TableChart) { Papers.tabulation(it) }
    )

    val qpaper: List<RecAction> get() = listOf(RecAction("Print paper", Icons.Filled.Print) { Docs.qpaper(it) })

    val certificate: List<RecAction> get() = listOf(RecAction("Print certificate", Icons.Filled.Print) { Papers.certificate(it) })

    val mealsMonth: List<RecAction> get() = listOf(
        RecAction("Print this month", Icons.Filled.Print) { Papers.mealsMonth(Fmt.thisMonth()) }
    )
}

/** Certificate kinds and their wording. */
object Certs {
    val kinds = listOf("Testimonial", "Character certificate", "Studying certificate", "Hifz completion (Sanad)", "Appreciation", "Participation")
    fun titleBn(k: String) = when (k) {
        "Testimonial" -> "প্রশংসাপত্র"; "Character certificate" -> "চারিত্রিক সনদপত্র"; "Studying certificate" -> "অধ্যয়ন সনদপত্র"
        "Hifz completion (Sanad)" -> "হিফজুল কুরআন সনদ"; "Appreciation" -> "সম্মাননা সনদ"; "Participation" -> "অংশগ্রহণ সনদ"; else -> k
    }

    fun body(kind: String, who: String, father: String, cls: String, extra: String, place: String): String {
        val w = "<b>${esc(who)}</b>"
        val f = if (father.isNotBlank()) (if (Docs.bn) ", পিতা <b>${esc(father)}</b>" else ", son/daughter of <b>${esc(father)}</b>") else ""
        val c = if (cls.isNotBlank()) (if (Docs.bn) " <b>${esc(cls)}</b>-এর" else " of <b>${esc(cls)}</b>") else ""
        val x = esc(extra)
        val p = "<b>${esc(place)}</b>"
        return if (Docs.bn) when (kind) {
            "Testimonial" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $w$f, অত্র $p$c একজন নিয়মিত ছাত্র ছিল। ${if (x.isNotBlank()) "সে $x। " else ""}আমার জানামতে সে রাষ্ট্র বা সমাজবিরোধী কোনো কাজে জড়িত ছিল না। তার চরিত্র ও আচরণ সন্তোষজনক। আমি তার উজ্জ্বল ভবিষ্যৎ কামনা করি।"
            "Character certificate" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $w$f, আমার পরিচিত। ${if (x.isNotBlank()) "$x। " else ""}আমার জানামতে তার চরিত্র ভালো এবং সে কোনো অসামাজিক কাজে জড়িত নয়। আমি তার সার্বিক মঙ্গল কামনা করি।"
            "Studying certificate" -> "এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $w$f, বর্তমানে অত্র $p$c নিয়মিত ছাত্র হিসেবে অধ্যয়নরত আছে। ${if (x.isNotBlank()) "$x। " else ""}"
            "Hifz completion (Sanad)" -> "আলহামদুলিল্লাহ! এই মর্মে প্রত্যয়ন করা যাচ্ছে যে, $w$f, অত্র ${p}র হিফজ বিভাগ থেকে পবিত্র কুরআনুল কারীমের সম্পূর্ণ ত্রিশ পারা সফলভাবে হিফজ সম্পন্ন করেছে। ${if (x.isNotBlank()) "$x। " else ""}আল্লাহ তাআলা তাকে কুরআনের খাদেম হিসেবে কবুল করুন।"
            "Appreciation" -> "$w$f-কে ${if (x.isNotBlank()) "$x-এর জন্য " else ""}এই সম্মাননা সনদ প্রদান করা হলো। আমরা তার উত্তরোত্তর সাফল্য কামনা করি।"
            else -> "$w$f ${if (x.isNotBlank()) "$x-এ " else ""}অংশগ্রহণ করেছে। তার অংশগ্রহণের স্বীকৃতিস্বরূপ এই সনদ প্রদান করা হলো।"
        } else when (kind) {
            "Testimonial" -> "This is to certify that $w$f, was a regular student$c at $p. ${if (x.isNotBlank()) "$x. " else ""}To the best of my knowledge, the student took no part in any activity against the state or society, and showed good character and conduct. I wish the student every success."
            "Character certificate" -> "This is to certify that $w$f, is known to me. ${if (x.isNotBlank()) "$x. " else ""}To the best of my knowledge, this person bears a good moral character and is not involved in any anti-social activity. I wish this person all the best."
            "Studying certificate" -> "This is to certify that $w$f, is now studying$c at $p as a regular student. ${if (x.isNotBlank()) "$x." else ""}"
            "Hifz completion (Sanad)" -> "Alhamdulillah! This is to certify that $w$f, has completed the memorisation of the whole Holy Quran (all thirty paras) at the Hifz section of $p. ${if (x.isNotBlank()) "$x. " else ""}May Allah accept this hafez as a servant of the Quran."
            "Appreciation" -> "This certificate is given to $w$f, ${if (x.isNotBlank()) "for $x, " else ""}in appreciation. We wish continued success."
            else -> "This is to certify that $w$f, took part in ${if (x.isNotBlank()) x else "the programme"}."
        }
    }
}

/** Extra information on top of some record pages. */
@Composable
fun DetailExtras(m: ModuleDef, r: Rec) {
    when (m.key) {
        "events" -> {
            val id = r.id.toString()
            val costs = Db.where("event_cost", "event", id)
            val donations = Db.where("receipts", "event", id).sumOf { it.num("amount") }
            val inc = costs.filter { it["kind"] == "Income" }.sumOf { it.num("amount") } + donations
            val exp = costs.filter { it["kind"] != "Income" }.sumOf { it.num("amount") }
            val tasks = Db.where("event_task", "event", id)
            val sp = Db.where("speakers", "event", id)
            val vol = Db.where("volunteers", "event", id)
            val d = Fmt.daysUntil(r["date"])
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(if (d >= 0 && d != Long.MIN_VALUE) "days to go" else "status", if (d == Long.MIN_VALUE) "—" else if (d > 0) d.toString() else if (d == 0L) "Today" else "Done", Modifier.weight(1f))
                Stat("speakers", sp.count { it["status"] != "Declined" }.toString(), Modifier.weight(1f))
                Stat("volunteers", vol.size.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("money in", Fmt.tk(inc), Modifier.weight(1f), Good)
                Stat("spent", Fmt.tk(exp), Modifier.weight(1f), Bad)
            }
            if (r.num("budget") > 0) {
                GlassCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
                    Text("Budget used: ${Fmt.tk(exp)} of ${Fmt.tk(r.num("budget"))}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    ProgressBar((exp / r.num("budget")).toFloat())
                }
            }
            if (tasks.isNotEmpty()) SmallNote("${tasks.count { it.yes("done") }} of ${tasks.size} to-dos done", Modifier.padding(bottom = 8.dp))
        }
        "students" -> {
            val month = Fmt.thisMonth()
            val due = Logic.feeDue(r, month)
            if (r.num("fee") > 0) SmallNote(if (due > 0) "Fee for ${Fmt.month(month)}: ${Fmt.tk(due)} due" else "Fee for ${Fmt.month(month)} is paid", Modifier.padding(bottom = 8.dp),
                color = if (due > 0) Bad else Good)
            if (r["cls"] == "Hifz") SmallNote("Hifz: ${Logic.hifzDone(r)} of 30 paras done" + if (r["hifzPara"].isNotBlank()) ", now on para ${r["hifzPara"]}" else "", Modifier.padding(bottom = 8.dp))
        }
        "staff" -> {
            val p = Logic.salaryOf(r.id, Fmt.thisMonth())
            if (r.num("salary") > 0) SmallNote(if (p?.yes("paid") == true) "Salary for ${Fmt.month(Fmt.thisMonth())} is paid" else "Salary for ${Fmt.month(Fmt.thisMonth())} not paid yet",
                Modifier.padding(bottom = 8.dp), color = if (p?.yes("paid") == true) Good else Warn)
        }
        "exams" -> {
            val subs = Logic.subjects(r.id)
            val res = if (subs.isEmpty()) emptyList() else Logic.results(r)
            SmallNote(if (subs.isEmpty()) "Add the subjects first, then enter marks." else
                "${res.size} students · ${res.count { it.complete }} with all marks · ${res.count { !it.fail }} passed", Modifier.padding(bottom = 8.dp))
        }
        "receipts" -> SmallNote(Fmt.wordsEn(r.num("amount")), Modifier.padding(bottom = 8.dp))
        else -> {}
    }
}
