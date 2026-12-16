package bd.shad.madrasa

/** Printed papers: letterhead, receipts, notices, lists, marksheets and more. */
object Docs {
    val bn: Boolean get() = Db.profile()["printLang"] != "en"
    fun t(en: String, bnText: String) = if (bn) bnText else en
    fun d(date: String) = if (bn) Fmt.dateBn(date) else Fmt.date(date)
    fun n(s: String) = if (bn) Fmt.bnDigits(s) else s
    fun money(v: Double) = if (bn) Fmt.tkBn(v) else Fmt.tk(v)
    fun cls(c: String) = if (bn) Lists.classesBn[c] ?: c else c
    fun fund(f: String) = if (bn) Lists.fundsBn[f] ?: f else f
    fun method(m: String) = if (bn) Lists.payMethodsBn[m] ?: m else m

    private const val CSS = """
        @page { size: A4; margin: 12mm; }
        * { box-sizing: border-box; }
        body { font-family: 'Noto Sans Bengali', 'Noto Sans', sans-serif; color: #1d1d1f; font-size: 13px; margin: 0; }
        .head { text-align: center; border-bottom: 2px solid #8E1238; padding-bottom: 6px; margin-bottom: 12px; }
        .head .bism { font-size: 15px; margin-bottom: 2px; }
        .head h1 { font-size: 22px; margin: 2px 0; color: #8E1238; }
        .head .sub { font-size: 12px; color: #444; }
        h2 { text-align: center; font-size: 17px; margin: 8px 0 10px; }
        h2 span { border: 1.5px solid #8E1238; border-radius: 20px; padding: 3px 16px; }
        table { width: 100%; border-collapse: collapse; margin-top: 6px; }
        th, td { border: 1px solid #999; padding: 5px 6px; text-align: left; vertical-align: top; }
        th { background: #f6e6ea; }
        td.r, th.r { text-align: right; }
        td.c, th.c { text-align: center; }
        .muted { color: #666; font-size: 11px; }
        .row { display: flex; justify-content: space-between; margin: 4px 0; }
        .sign { margin-top: 40px; display: flex; justify-content: space-between; }
        .sign div { border-top: 1px solid #333; padding-top: 3px; min-width: 150px; text-align: center; font-size: 12px; }
        .box { border: 1px solid #999; border-radius: 8px; padding: 10px; }
        .pb { page-break-after: always; }
        .nobreak { page-break-inside: avoid; }
        .foot { margin-top: 14px; text-align: center; font-size: 10px; color: #888; }
    """

    fun page(title: String, body: String, extraCss: String = ""): String =
        "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>${esc(title)}</title>" +
            "<style>$CSS$extraCss</style></head><body>$body</body></html>"

    fun name(): String {
        val p = Db.profile()
        return if (bn && p["nameBn"].isNotBlank()) p["nameBn"] else p["nameEn"].ifBlank { p["nameBn"] }
    }

    fun letterhead(small: Boolean = false): String {
        val p = Db.profile()
        val lines = listOfNotNull(
            p["address"].takeIf { it.isNotBlank() },
            listOf(p["phone"].takeIf { it.isNotBlank() }?.let { t("Phone: ", "মোবাইল: ") + n(it) },
                p["email"].takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · ").takeIf { it.isNotBlank() },
            p["est"].takeIf { it.isNotBlank() }?.let { t("Established ", "স্থাপিত: ") + n(it) }
        )
        val bism = if (p["bismillah"] != "0") "<div class='bism'>بسم الله الرحمن الرحيم</div>" else ""
        return "<div class='head'>$bism<h1 style='${if (small) "font-size:17px" else ""}'>${esc(name())}</h1>" +
            lines.joinToString("") { "<div class='sub'>${esc(it)}</div>" } + "</div>"
    }

    private fun foot() = "<div class='foot'>${t("Printed", "মুদ্রণ")}: ${d(Fmt.today())}</div>"

    // ---------- any list ----------
    fun printList(m: ModuleDef, recs: List<Rec>, note: String = "") {
        val head = m.table.joinToString("") { "<th>${esc(it.first)}</th>" }
        val rows = recs.mapIndexed { i, r ->
            "<tr><td class='c'>${i + 1}</td>" + m.table.joinToString("") { (h, f) ->
                val v = f(r); "<td${if (h == "Amount" || h == "Cost" || h == "Salary") " class='r'" else ""}>${esc(v)}</td>" } + "</tr>"
        }.joinToString("")
        val moneyCol = m.table.firstOrNull { it.first == "Amount" }
        val total = if (moneyCol != null) {
            val sum = recs.sumOf { it.num(if (m.col == "receipts" || m.col == "bf_exp") "amount" else "cost") }
            "<tr><th colspan='${m.table.size}' class='r'>Total</th><th class='r'>${Fmt.num(sum)}</th></tr>"
        } else ""
        val body = letterhead(true) + "<h2><span>${esc(m.title)}</span></h2>" +
            (if (note.isNotBlank()) "<div class='c muted' style='text-align:center'>${esc(note)}</div>" else "") +
            "<table><tr><th class='c'>#</th>$head</tr>$rows$total</table>" + foot()
        Printer.print(m.title, page(m.title, body), landscape = m.table.size > 6)
    }

    // ---------- donation receipt (donor copy + office copy) ----------
    fun receipt(r: Rec) {
        fun copy(label: String): String {
            val funds = Lists.funds.joinToString(" &nbsp; ") { f -> (if (r["fund"] == f) "☑ " else "☐ ") + esc(fund(f)) }
            val event = if (r["event"].isNotBlank()) "<div class='row'><span>${t("For event", "অনুষ্ঠান")}: ${esc(refName("events", r["event"]))}</span></div>" else ""
            return "<div class='box nobreak' style='margin-bottom:10px'>" + letterhead(true) +
                "<h2><span>${t("Donation Receipt", "দান রশিদ")}</span></h2>" +
                "<div class='row'><b>${t("No.", "নং")}: ${n(r["no"])}</b><span class='muted'>${esc(label)}</span><b>${t("Date", "তারিখ")}: ${d(r["date"])}</b></div>" +
                "<div class='row'><span>${t("Received with thanks from", "সাদরে গ্রহণ করা হলো")}: <b>${esc(r["donor"])}</b></span></div>" +
                (if (r["address"].isNotBlank()) "<div class='row'><span>${t("Address", "ঠিকানা")}: ${esc(r["address"])}</span></div>" else "") +
                (if (r["phone"].isNotBlank()) "<div class='row'><span>${t("Phone", "মোবাইল")}: ${n(esc(r["phone"]))}</span></div>" else "") +
                "<div style='margin:8px 0;line-height:1.9'>${t("Fund", "খাত")}: $funds</div>" +
                "<div class='row' style='font-size:16px'><b>${t("Amount", "টাকার পরিমাণ")}: ${money(r.num("amount"))}</b>" +
                "<span>${t("Paid by", "মাধ্যম")}: ${esc(method(r["method"]))}${if (r["txn"].isNotBlank()) " (" + esc(r["txn"]) + ")" else ""}</span></div>" +
                "<div class='row'><span>${t("In words", "কথায়")}: <b>${esc(if (bn) Fmt.wordsBn(r.num("amount")) else Fmt.wordsEn(r.num("amount")))}</b></span></div>" +
                event +
                (if (r["notes"].isNotBlank()) "<div class='row'><span>${esc(r["notes"])}</span></div>" else "") +
                "<div class='sign'><div>${t("Donor", "দাতার স্বাক্ষর")}</div><div>${t("Received by", "গ্রহণকারী")}${if (r["by"].isNotBlank()) ": " + esc(r["by"]) else ""}</div></div>" +
                "<div class='muted' style='text-align:center;margin-top:6px'>${t("May Allah accept your donation.", "আল্লাহ তাআলা আপনার দান কবুল করুন।")}</div></div>"
        }
        val body = copy(t("Donor copy", "দাতার কপি")) + "<div style='border-top:1px dashed #999;margin:6px 0 12px;text-align:center' class='muted'>✂</div>" +
            copy(t("Office copy", "অফিস কপি"))
        Printer.print("Receipt ${r["no"]}", page("Receipt", body))
    }

    fun receiptText(r: Rec): String =
        "${name()}\nDonation receipt No. ${r["no"]}, ${Fmt.date(r["date"])}\nFrom: ${r["donor"]}\nFund: ${r["fund"]}\nAmount: ${Fmt.tk(r.num("amount"))} (${r["method"]})\nJazakAllahu khairan."

    // ---------- notice ----------
    fun notice(r: Rec) {
        val body = letterhead() +
            "<div class='row'><span>${t("Notice no.", "স্মারক নং")}: ${n(r["no"])}</span><span>${t("Date", "তারিখ")}: ${d(r["date"])}</span></div>" +
            "<h2><span>${t("Notice", "নোটিশ")}</span></h2>" +
            "<p><b>${t("Subject", "বিষয়")}: ${esc(r["title"])}</b></p>" +
            "<p style='font-size:15px;line-height:1.8;text-align:justify'>${esc(r["body"])}</p>" +
            "<div class='sign' style='justify-content:flex-end'><div>${esc(r["signer"].ifBlank { t("Principal", "মুহতামিম") })}<br>${esc(name())}</div></div>"
        Printer.print("Notice ${r["no"]}", page("Notice", body))
    }

    fun noticeText(r: Rec) = "${name()}\n${r["title"]} (${Fmt.date(r["date"])})\n\n${r["body"]}" + if (r["signer"].isNotBlank()) "\n\n— ${r["signer"]}" else ""

    // ---------- event program ----------
    fun eventProgram(e: Rec) {
        val id = e.id.toString()
        val prog = Db.where("event_program", "event", id).sortedBy { it["time"].ifBlank { "99" } }
        val sp = Modules.speakers.sort(Db.where("speakers", "event", id).filter { it["status"] != "Declined" })
        val title = if (bn && e["titleBn"].isNotBlank()) e["titleBn"] else e["title"]
        val whenText = d(e["date"]) + (if (e["endDate"].isNotBlank()) " – " + d(e["endDate"]) else "") +
            (if (e["start"].isNotBlank()) ", " + (if (bn) Fmt.timeBn(e["start"]) else Fmt.time(e["start"])) else "")
        var body = letterhead() + "<h2><span>${esc(title)}</span></h2>" +
            "<table><tr><th style='width:30%'>${t("Date & time", "তারিখ ও সময়")}</th><td>${esc(whenText)}</td></tr>" +
            (if (e["venue"].isNotBlank()) "<tr><th>${t("Place", "স্থান")}</th><td>${esc(e["venue"])}</td></tr>" else "") +
            (if (e["president"].isNotBlank()) "<tr><th>${t("Presided by", "সভাপতি")}</th><td>${esc(e["president"])}</td></tr>" else "") +
            (if (e["chief"].isNotBlank()) "<tr><th>${t("Chief guest", "প্রধান অতিথি")}</th><td>${esc(e["chief"])}</td></tr>" else "") +
            (if (e["organizer"].isNotBlank()) "<tr><th>${t("Organised by", "আয়োজনে")}</th><td>${esc(e["organizer"])}</td></tr>" else "") +
            (if (e["contact"].isNotBlank()) "<tr><th>${t("Contact", "যোগাযোগ")}</th><td>${n(esc(e["contact"]))}</td></tr>" else "") + "</table>"
        if (prog.isNotEmpty()) body += "<h2 style='margin-top:16px'>${t("Program", "অনুষ্ঠানসূচি")}</h2><table><tr><th class='c' style='width:18%'>${t("Time", "সময়")}</th><th>${t("Item", "বিষয়")}</th><th>${t("By", "পরিবেশনায়")}</th></tr>" +
            prog.joinToString("") { "<tr><td class='c'>${esc(if (bn) Fmt.timeBn(it["time"]) else Fmt.time(it["time"]))}</td><td>${esc(it["item"])}</td><td>${esc(it["by"])}</td></tr>" } + "</table>"
        if (sp.isNotEmpty()) body += "<h2 style='margin-top:16px'>${t("Speakers", "আলোচকবৃন্দ")}</h2><table><tr><th class='c'>#</th><th>${t("Name", "নাম")}</th><th>${t("From", "পরিচিতি")}</th><th>${t("Role", "ভূমিকা")}</th><th class='c'>${t("Time", "সময়")}</th></tr>" +
            sp.mapIndexed { i, s -> "<tr><td class='c'>${n((i + 1).toString())}</td><td>${esc(listOf(s["honor"], if (bn && s["nameBn"].isNotBlank()) s["nameBn"] else s["name"]).filter { it.isNotBlank() }.joinToString(" "))}</td><td>${esc(s["from"])}</td><td>${esc(s["role"])}</td><td class='c'>${esc(if (s["slot"].isBlank()) "" else if (bn) Fmt.timeBn(s["slot"]) else Fmt.time(s["slot"]))}</td></tr>" }.joinToString("") + "</table>"
        if (e["about"].isNotBlank()) body += "<p>${esc(e["about"])}</p>"
        Printer.print(e["title"], page(e["title"], body + foot()))
    }

    fun eventMoney(e: Rec) {
        val id = e.id.toString()
        val costs = Db.where("event_cost", "event", id)
        val rec = Db.where("receipts", "event", id)
        val inc = costs.filter { it["kind"] == "Income" }; val exp = costs.filter { it["kind"] != "Income" }
        val incTotal = inc.sumOf { it.num("amount") } + rec.sumOf { it.num("amount") }
        val expTotal = exp.sumOf { it.num("amount") }
        fun rows(l: List<Rec>, label: (Rec) -> String) = l.joinToString("") { "<tr><td>${esc(label(it))}</td><td class='r'>${Fmt.num(it.num("amount"))}</td></tr>" }
        val body = letterhead(true) + "<h2><span>${esc(e["title"])} — ${t("Accounts", "হিসাব")}</span></h2>" +
            "<table><tr><th>${t("Income", "আয়")}</th><th class='r'>${t("Tk", "টাকা")}</th></tr>" + rows(inc) { it["item"] } +
            rows(rec) { t("Receipt ", "রশিদ ") + it["no"] + " · " + it["donor"] } +
            "<tr><th>${t("Total income", "মোট আয়")}</th><th class='r'>${Fmt.num(incTotal)}</th></tr></table>" +
            "<table style='margin-top:12px'><tr><th>${t("Expense", "ব্যয়")}</th><th class='r'>${t("Tk", "টাকা")}</th></tr>" + rows(exp) { it["item"] } +
            "<tr><th>${t("Total expense", "মোট ব্যয়")}</th><th class='r'>${Fmt.num(expTotal)}</th></tr></table>" +
            "<h2 style='margin-top:14px'>${t("Balance", "উদ্বৃত্ত")}: ${money(incTotal - expTotal)}</h2>" + foot()
        Printer.print(e["title"] + " accounts", page("Accounts", body))
    }

    // ---------- question paper ----------
    fun qpaper(qp: Rec) {
        val items = Db.where("qp_item", "paper", qp.id.toString()).sortedBy { it.id }
        var lastSection = ""
        var qn = 0
        val qs = StringBuilder()
        for (it in items) {
            if (it["section"].isNotBlank() && it["section"] != lastSection) {
                lastSection = it["section"]
                qs.append("<h3 style='text-align:center;margin:14px 0 6px'>${esc(lastSection)}</h3>")
            }
            qn++
            qs.append("<div class='row nobreak' style='margin:8px 0'><span style='flex:1'><b>${n(qn.toString())}.</b> ${esc(it["q"])}</span>" +
                (if (it["marks"].isNotBlank()) "<b style='margin-left:12px;white-space:nowrap'>${n(it["marks"])}</b>" else "") + "</div>")
        }
        val body = letterhead(true) +
            "<h2>${esc(qp["exam"])}</h2>" +
            "<div class='row'><b>${t("Class", "শ্রেণি")}: ${esc(cls(qp["cls"]))}</b><b>${t("Subject", "বিষয়")}: ${esc(qp["subject"])}</b></div>" +
            "<div class='row' style='border-bottom:1px solid #999;padding-bottom:6px'><b>${t("Time", "সময়")}: ${n(esc(qp["time"]))}</b><b>${t("Full marks", "পূর্ণমান")}: ${n(qp["full"])}</b></div>" +
            (if (qp["note"].isNotBlank()) "<p class='muted' style='text-align:center'>[${esc(qp["note"])}]</p>" else "") +
            qs.toString()
        Printer.print(qp["subject"], page(qp["subject"], body, ".row span{font-size:14px;line-height:1.7}"))
    }
}
