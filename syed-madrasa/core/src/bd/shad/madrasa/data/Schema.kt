package bd.shad.madrasa.data

/**
 * The database, step by step. A step that has been released is NEVER edited: a change is a new step at the end.
 * Each phone runs only the steps it has not had yet, inside one transaction, after a safety copy was made.
 * Written for the SQLite of Android 10 (3.22): no "ON CONFLICT DO UPDATE", no window functions, no RENAME COLUMN.
 */
object Schema {
    const val ID = "id INTEGER PRIMARY KEY AUTOINCREMENT"

    private val v1 = """
CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT NOT NULL DEFAULT '') WITHOUT ROWID;
CREATE TABLE year($ID, name TEXT NOT NULL, start TEXT NOT NULL, finish TEXT NOT NULL);
CREATE TABLE class($ID, name TEXT NOT NULL, name_bn TEXT NOT NULL DEFAULT '', kind TEXT NOT NULL DEFAULT 'class', sort INTEGER NOT NULL DEFAULT 0,
  next_id INTEGER REFERENCES class(id) ON DELETE SET NULL, fee INTEGER, active INTEGER NOT NULL DEFAULT 1);
CREATE TABLE fund($ID, name TEXT NOT NULL, name_bn TEXT NOT NULL DEFAULT '', sort INTEGER NOT NULL DEFAULT 0, opening INTEGER NOT NULL DEFAULT 0,
  target INTEGER, purpose TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1);
CREATE TABLE grade($ID, letter TEXT NOT NULL, min_pct REAL NOT NULL, point REAL NOT NULL);

CREATE TABLE student($ID, name TEXT NOT NULL, name_bn TEXT NOT NULL DEFAULT '', father TEXT NOT NULL DEFAULT '', mother TEXT NOT NULL DEFAULT '',
  guardian TEXT NOT NULL DEFAULT '', relation TEXT NOT NULL DEFAULT '', phone TEXT NOT NULL DEFAULT '', phone2 TEXT NOT NULL DEFAULT '',
  address TEXT NOT NULL DEFAULT '', dob TEXT NOT NULL DEFAULT '', blood TEXT NOT NULL DEFAULT '', admitted TEXT NOT NULL DEFAULT '',
  stay TEXT NOT NULL DEFAULT 'Day student', photo TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'Studying', left_on TEXT NOT NULL DEFAULT '',
  notes TEXT NOT NULL DEFAULT '', hifz_count INTEGER NOT NULL DEFAULT 0, hifz_para TEXT NOT NULL DEFAULT '', hifz_page TEXT NOT NULL DEFAULT '',
  hifz_teacher TEXT NOT NULL DEFAULT '', hifz_start TEXT NOT NULL DEFAULT '', hifz_note TEXT NOT NULL DEFAULT '');
CREATE INDEX student_status ON student(status);
CREATE TABLE enrol($ID, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE, year_id INTEGER NOT NULL REFERENCES year(id),
  class_id INTEGER NOT NULL REFERENCES class(id), roll INTEGER, fee INTEGER, outcome TEXT NOT NULL DEFAULT '', UNIQUE(student_id, year_id));
CREATE INDEX enrol_class ON enrol(year_id, class_id);

CREATE TABLE att_day($ID, date TEXT NOT NULL, class_id INTEGER NOT NULL REFERENCES class(id), UNIQUE(date, class_id));
CREATE TABLE att_mark(day_id INTEGER NOT NULL REFERENCES att_day(id) ON DELETE CASCADE, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE,
  state TEXT NOT NULL, PRIMARY KEY(day_id, student_id)) WITHOUT ROWID;
CREATE INDEX att_student ON att_mark(student_id);

CREATE TABLE charge($ID, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE, month TEXT NOT NULL, kind TEXT NOT NULL,
  amount INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '', made_by INTEGER);
CREATE UNIQUE INDEX charge_month ON charge(student_id, month) WHERE kind='Monthly fee';
CREATE INDEX charge_student ON charge(student_id, month);
CREATE TABLE pay($ID, no INTEGER NOT NULL, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE, date TEXT NOT NULL,
  method TEXT NOT NULL DEFAULT 'Cash', txn TEXT NOT NULL DEFAULT '', by_name TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '',
  cancelled INTEGER NOT NULL DEFAULT 0, cancel_note TEXT NOT NULL DEFAULT '');
CREATE INDEX pay_student ON pay(student_id);
CREATE INDEX pay_date ON pay(date);
CREATE TABLE pay_line($ID, pay_id INTEGER NOT NULL REFERENCES pay(id) ON DELETE CASCADE, charge_id INTEGER NOT NULL REFERENCES charge(id) ON DELETE CASCADE,
  amount INTEGER NOT NULL);
CREATE INDEX pay_line_pay ON pay_line(pay_id);
CREATE INDEX pay_line_charge ON pay_line(charge_id);

CREATE TABLE staff($ID, name TEXT NOT NULL, name_bn TEXT NOT NULL DEFAULT '', role TEXT NOT NULL DEFAULT '', section TEXT NOT NULL DEFAULT '',
  phone TEXT NOT NULL DEFAULT '', salary INTEGER NOT NULL DEFAULT 0, fund_id INTEGER REFERENCES fund(id) ON DELETE SET NULL,
  fund2_id INTEGER REFERENCES fund(id) ON DELETE SET NULL, fund2_amount INTEGER NOT NULL DEFAULT 0, joined TEXT NOT NULL DEFAULT '',
  qualification TEXT NOT NULL DEFAULT '', blood TEXT NOT NULL DEFAULT '', address TEXT NOT NULL DEFAULT '', photo TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'Working', left_on TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE salary($ID, staff_id INTEGER NOT NULL REFERENCES staff(id) ON DELETE CASCADE, month TEXT NOT NULL, basic INTEGER NOT NULL DEFAULT 0,
  bonus INTEGER NOT NULL DEFAULT 0, cut INTEGER NOT NULL DEFAULT 0, advance_cut INTEGER NOT NULL DEFAULT 0, paid INTEGER NOT NULL DEFAULT 0,
  paid_on TEXT NOT NULL DEFAULT '', method TEXT NOT NULL DEFAULT 'Cash', note TEXT NOT NULL DEFAULT '', UNIQUE(staff_id, month));
CREATE TABLE advance($ID, staff_id INTEGER NOT NULL REFERENCES staff(id) ON DELETE CASCADE, date TEXT NOT NULL, amount INTEGER NOT NULL, note TEXT NOT NULL DEFAULT '');

CREATE TABLE event($ID, title TEXT NOT NULL, title_bn TEXT NOT NULL DEFAULT '', kind TEXT NOT NULL DEFAULT '', date TEXT NOT NULL DEFAULT '',
  end_date TEXT NOT NULL DEFAULT '', start TEXT NOT NULL DEFAULT '', finish TEXT NOT NULL DEFAULT '', venue TEXT NOT NULL DEFAULT '',
  president TEXT NOT NULL DEFAULT '', chief TEXT NOT NULL DEFAULT '', organizer TEXT NOT NULL DEFAULT '', contact TEXT NOT NULL DEFAULT '',
  budget INTEGER NOT NULL DEFAULT 0, notes TEXT NOT NULL DEFAULT '');
CREATE TABLE event_program($ID, event_id INTEGER NOT NULL REFERENCES event(id) ON DELETE CASCADE, time TEXT NOT NULL DEFAULT '', item TEXT NOT NULL, by_name TEXT NOT NULL DEFAULT '');
CREATE TABLE event_task($ID, event_id INTEGER NOT NULL REFERENCES event(id) ON DELETE CASCADE, task TEXT NOT NULL, who TEXT NOT NULL DEFAULT '', due TEXT NOT NULL DEFAULT '', done INTEGER NOT NULL DEFAULT 0);
CREATE TABLE speaker($ID, event_id INTEGER REFERENCES event(id) ON DELETE SET NULL, honor TEXT NOT NULL DEFAULT '', name TEXT NOT NULL, name_bn TEXT NOT NULL DEFAULT '',
  origin TEXT NOT NULL DEFAULT '', phone TEXT NOT NULL DEFAULT '', role TEXT NOT NULL DEFAULT 'Speaker', topic TEXT NOT NULL DEFAULT '', day TEXT NOT NULL DEFAULT '',
  slot TEXT NOT NULL DEFAULT '', hadiya INTEGER NOT NULL DEFAULT 0, travel TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'Planned', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE volunteer($ID, event_id INTEGER REFERENCES event(id) ON DELETE SET NULL, name TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '', team TEXT NOT NULL DEFAULT '',
  leader INTEGER NOT NULL DEFAULT 0, shift TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE poster($ID, event_id INTEGER REFERENCES event(id) ON DELETE SET NULL, title TEXT NOT NULL DEFAULT '', data TEXT NOT NULL DEFAULT '{}');

CREATE TABLE receipt($ID, no INTEGER NOT NULL, date TEXT NOT NULL, donor TEXT NOT NULL, phone TEXT NOT NULL DEFAULT '', address TEXT NOT NULL DEFAULT '',
  fund_id INTEGER REFERENCES fund(id) ON DELETE SET NULL, amount INTEGER NOT NULL, method TEXT NOT NULL DEFAULT 'Cash', txn TEXT NOT NULL DEFAULT '',
  event_id INTEGER REFERENCES event(id) ON DELETE SET NULL, by_name TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '',
  cancelled INTEGER NOT NULL DEFAULT 0, cancel_note TEXT NOT NULL DEFAULT '');
CREATE INDEX receipt_date ON receipt(date);
CREATE INDEX receipt_no ON receipt(no);
CREATE TABLE money($ID, dir TEXT NOT NULL DEFAULT 'out', date TEXT NOT NULL, item TEXT NOT NULL, category TEXT NOT NULL DEFAULT '',
  fund_id INTEGER REFERENCES fund(id) ON DELETE SET NULL, amount INTEGER NOT NULL, person TEXT NOT NULL DEFAULT '', method TEXT NOT NULL DEFAULT 'Cash',
  event_id INTEGER REFERENCES event(id) ON DELETE SET NULL, notes TEXT NOT NULL DEFAULT '');
CREATE INDEX money_date ON money(date);

CREATE TABLE exam($ID, name TEXT NOT NULL, year_id INTEGER NOT NULL REFERENCES year(id), date TEXT NOT NULL DEFAULT '');
CREATE TABLE exam_class(exam_id INTEGER NOT NULL REFERENCES exam(id) ON DELETE CASCADE, class_id INTEGER NOT NULL REFERENCES class(id), PRIMARY KEY(exam_id, class_id)) WITHOUT ROWID;
CREATE TABLE exam_subject($ID, exam_id INTEGER NOT NULL REFERENCES exam(id) ON DELETE CASCADE, class_id INTEGER NOT NULL REFERENCES class(id), name TEXT NOT NULL,
  full_marks REAL NOT NULL DEFAULT 100, pass_marks REAL NOT NULL DEFAULT 33, sort INTEGER NOT NULL DEFAULT 0);
CREATE INDEX exam_subject_exam ON exam_subject(exam_id, class_id);
CREATE TABLE mark(subject_id INTEGER NOT NULL REFERENCES exam_subject(id) ON DELETE CASCADE, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE,
  value REAL, absent INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(subject_id, student_id)) WITHOUT ROWID;
CREATE INDEX mark_student ON mark(student_id);
CREATE TABLE qpaper($ID, exam TEXT NOT NULL, class_id INTEGER REFERENCES class(id), subject TEXT NOT NULL, full_marks TEXT NOT NULL DEFAULT '100', time TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '');
CREATE TABLE qp_item($ID, paper_id INTEGER NOT NULL REFERENCES qpaper(id) ON DELETE CASCADE, section TEXT NOT NULL DEFAULT '', q TEXT NOT NULL, marks TEXT NOT NULL DEFAULT '', sort INTEGER NOT NULL DEFAULT 0);

CREATE TABLE hifz_para(student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE, para INTEGER NOT NULL, state INTEGER NOT NULL, date TEXT NOT NULL DEFAULT '', PRIMARY KEY(student_id, para)) WITHOUT ROWID;
CREATE TABLE hifz_log($ID, student_id INTEGER NOT NULL REFERENCES student(id) ON DELETE CASCADE, date TEXT NOT NULL, sabaq TEXT NOT NULL DEFAULT '', sabqi TEXT NOT NULL DEFAULT '',
  manzil TEXT NOT NULL DEFAULT '', mistakes INTEGER, grade TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '');
CREATE INDEX hifz_log_student ON hifz_log(student_id, date);

CREATE TABLE notice($ID, no TEXT NOT NULL DEFAULT '', date TEXT NOT NULL DEFAULT '', audience TEXT NOT NULL DEFAULT 'All', title TEXT NOT NULL, body TEXT NOT NULL DEFAULT '', signer TEXT NOT NULL DEFAULT '');
CREATE TABLE certificate($ID, no INTEGER, kind TEXT NOT NULL, student_id INTEGER REFERENCES student(id) ON DELETE SET NULL, person TEXT NOT NULL DEFAULT '', class_name TEXT NOT NULL DEFAULT '',
  extra TEXT NOT NULL DEFAULT '', date TEXT NOT NULL DEFAULT '');
CREATE TABLE book($ID, title TEXT NOT NULL, author TEXT NOT NULL DEFAULT '', category TEXT NOT NULL DEFAULT '', copies INTEGER NOT NULL DEFAULT 1, shelf TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE loan($ID, book_id INTEGER NOT NULL REFERENCES book(id) ON DELETE CASCADE, student_id INTEGER REFERENCES student(id) ON DELETE SET NULL, person TEXT NOT NULL DEFAULT '',
  issued TEXT NOT NULL DEFAULT '', due TEXT NOT NULL DEFAULT '', returned TEXT NOT NULL DEFAULT '');
CREATE INDEX loan_book ON loan(book_id);
CREATE TABLE meal($ID, date TEXT NOT NULL, b INTEGER, l INTEGER, d INTEGER, items TEXT NOT NULL DEFAULT '', cost INTEGER NOT NULL DEFAULT 0, notes TEXT NOT NULL DEFAULT '');
CREATE INDEX meal_date ON meal(date);
CREATE TABLE menu(day INTEGER PRIMARY KEY, b TEXT NOT NULL DEFAULT '', l TEXT NOT NULL DEFAULT '', d TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE stock($ID, name TEXT NOT NULL, unit TEXT NOT NULL DEFAULT 'kg', low REAL, notes TEXT NOT NULL DEFAULT '');
CREATE TABLE stock_move($ID, stock_id INTEGER NOT NULL REFERENCES stock(id) ON DELETE CASCADE, dir TEXT NOT NULL DEFAULT 'In', qty REAL NOT NULL, date TEXT NOT NULL DEFAULT '', cost INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '');
CREATE INDEX stock_move_item ON stock_move(stock_id);
CREATE TABLE alumni($ID, name TEXT NOT NULL, student_id INTEGER REFERENCES student(id) ON DELETE SET NULL, batch TEXT NOT NULL DEFAULT '', finished TEXT NOT NULL DEFAULT '', now_doing TEXT NOT NULL DEFAULT '',
  phone TEXT NOT NULL DEFAULT '', address TEXT NOT NULL DEFAULT '', notes TEXT NOT NULL DEFAULT '');
CREATE TABLE trash($ID, at TEXT NOT NULL, what TEXT NOT NULL, title TEXT NOT NULL, data TEXT NOT NULL);

CREATE VIEW ledger AS
  SELECT 'receipt' AS src, id AS ref, date, amount AS amount, fund_id, donor AS title, event_id FROM receipt WHERE cancelled=0
  UNION ALL SELECT 'fee', p.id, p.date, (SELECT COALESCE(SUM(amount),0) FROM pay_line WHERE pay_id=p.id), (SELECT CAST(v AS INTEGER) FROM meta WHERE k='fee_fund' AND v<>''), s.name, NULL
    FROM pay p JOIN student s ON s.id=p.student_id WHERE p.cancelled=0
  UNION ALL SELECT 'money', id, date, CASE dir WHEN 'in' THEN amount ELSE -amount END, fund_id, item, event_id FROM money
  UNION ALL SELECT 'salary', x.id, x.paid_on, -(x.basic+x.bonus-x.cut-x.advance_cut - CASE WHEN t.fund2_id IS NULL THEN 0 ELSE MIN(t.fund2_amount, x.basic+x.bonus-x.cut-x.advance_cut) END), t.fund_id, t.name, NULL
    FROM salary x JOIN staff t ON t.id=x.staff_id WHERE x.paid=1
  UNION ALL SELECT 'salary', x.id, x.paid_on, -MIN(t.fund2_amount, x.basic+x.bonus-x.cut-x.advance_cut), t.fund2_id, t.name, NULL
    FROM salary x JOIN staff t ON t.id=x.staff_id WHERE x.paid=1 AND t.fund2_id IS NOT NULL
  UNION ALL SELECT 'advance', a.id, a.date, -a.amount, t.fund_id, t.name, NULL FROM advance a JOIN staff t ON t.id=a.staff_id
  UNION ALL SELECT 'meal', id, date, -cost, (SELECT CAST(v AS INTEGER) FROM meta WHERE k='kitchen_fund' AND v<>''), 'Boarding bazaar', NULL FROM meal WHERE cost<>0
  UNION ALL SELECT 'stock', m.id, m.date, -m.cost, (SELECT CAST(v AS INTEGER) FROM meta WHERE k='kitchen_fund' AND v<>''), k.name, NULL FROM stock_move m JOIN stock k ON k.id=m.stock_id WHERE m.dir='In' AND m.cost<>0
"""

    private val steps: List<(Sql) -> Unit> = listOf(
        { db -> script(db, v1); Seed.first(db) },
    )
    val latest: Int get() = steps.size

    fun version(db: Sql): Int = db.long("PRAGMA user_version").toInt()

    /** Brings the database up to date. Refuses one made by a newer app, so it can never be damaged by an older one. */
    fun migrate(db: Sql, upTo: Int = latest) {
        val now = version(db)
        if (now > latest) throw NewerData()
        if (now >= upTo) return
        db.tx {
            for (v in now until upTo) steps[v](db)
            db.exec("PRAGMA user_version=$upTo")
        }
        forgetColumns()
    }
    class NewerData : Exception("These records were saved by a newer version of Madrasa. Update the app first.")

    private fun script(db: Sql, s: String) = s.split(";\n").map { it.trim() }.filter { it.isNotEmpty() }.forEach { db.exec(it) }
}

/** What a new madrasa starts with. Everything here can be changed or switched off inside the app. */
object Seed {
    val classes = listOf(
        Triple("Hifz", "হিফজ বিভাগ", "hifz"),
        Triple("Nurani 1", "নূরানী ১ম", "class"), Triple("Nurani 2", "নূরানী ২য়", "class"), Triple("Nurani 3", "নূরানী ৩য়", "class"),
        Triple("Nurani 4", "নূরানী ৪র্থ", "class"), Triple("Nurani 5", "নূরানী ৫ম", "class"),
        Triple("Class 6", "৬ষ্ঠ শ্রেণি", "class"), Triple("Class 7", "৭ম শ্রেণি", "class"), Triple("Class 8", "৮ম শ্রেণি", "class"),
        Triple("Class 9", "৯ম শ্রেণি", "class"), Triple("Class 10", "১০ম শ্রেণি", "class"), Triple("Other", "অন্যান্য", "class"))
    val funds = listOf("Mosque" to "মসজিদ", "Madrasa" to "মাদ্রাসা", "Hifz khana" to "হিফজখানা", "Lillah boarding (orphanage)" to "লিল্লাহ বোর্ডিং (এতিমখানা)",
        "Building fund" to "নির্মাণ ফান্ড", "Waz mahfil" to "ওয়াজ মাহফিল", "Zakat" to "যাকাত", "Sadaqah" to "সদকা", "Qurbani" to "কুরবানি", "General" to "সাধারণ")
    val grades = listOf(Triple("A+", 80.0, 5.0), Triple("A", 70.0, 4.0), Triple("A-", 60.0, 3.5), Triple("B", 50.0, 3.0), Triple("C", 40.0, 2.0), Triple("D", 33.0, 1.0))

    fun first(db: Sql) {
        val ids = classes.mapIndexed { i, (n, bn, k) -> db.insert("INSERT INTO class(name,name_bn,kind,sort) VALUES(?,?,?,?)", n, bn, k, i * 10) }
        for (i in 1..9) db.exec("UPDATE class SET next_id=? WHERE id=?", ids[i + 1], ids[i])
        funds.forEachIndexed { i, (n, bn) -> db.insert("INSERT INTO fund(name,name_bn,sort) VALUES(?,?,?)", n, bn, i * 10) }
        grades.forEach { (l, m, p) -> db.insert("INSERT INTO grade(letter,min_pct,point) VALUES(?,?,?)", l, m, p) }
        val y = Fmt.year()
        val yid = db.insert("INSERT INTO year(name,start,finish) VALUES(?,?,?)", "$y", "$y-01-01", "$y-12-31")
        db.exec("INSERT INTO meta(k,v) VALUES('year',?)", yid.toString())
        db.exec("INSERT INTO meta(k,v) VALUES('p_nameEn','')")
        db.exec("INSERT INTO meta(k,v) VALUES('p_printLang','bn')")
        db.exec("INSERT INTO meta(k,v) VALUES('off_day','Friday')")
    }
}
