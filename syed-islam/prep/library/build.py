"""Builds the Islam library database (islam.db) from published, freely licensed sources.
Runs on GitHub Actions. Nothing here is written or translated by us: every text is copied
unchanged from its source, and the source is stored with it.
  Hadith books: fawazahmed0/hadith-api (Unlicense)
  Quran translations: fawazahmed0/quran-api (Unlicense)
  Tafsir: spa5k/tafsir_api (MIT), texts from quran.com / QUL
  Hadith encyclopedia: HadeethEnc.com (free for apps, credit required, text unchanged)
"""
import json, os, sys, sqlite3, gzip, hashlib, re, time, urllib.request, urllib.parse
from concurrent.futures import ThreadPoolExecutor

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
LOG = open(os.path.join(OUT, "library-log.txt"), "w")
def say(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); LOG.write(s + "\n"); LOG.flush()

def get(url, tries=4, ok404=False):
    last = None
    for t in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "islam-app-library-build", "Accept-Encoding": "gzip"})
            with urllib.request.urlopen(req, timeout=120) as r:
                b = r.read()
                if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
                return b
        except urllib.error.HTTPError as e:
            last = e
            if e.code == 404 and ok404: return None
            time.sleep(2 + t * 3)
        except Exception as e:
            last = e; time.sleep(2 + t * 3)
    say("FAILED", url, last)
    return None

def getj(url, **k):
    b = get(url, **k)
    if b is None: return None
    if b[:3] == b"\xef\xbb\xbf": b = b[3:]
    return json.loads(b)

db_path = os.path.join(OUT, "islam.db")
if os.path.exists(db_path): os.remove(db_path)
db = sqlite3.connect(db_path)
db.executescript("""
PRAGMA page_size=4096;
CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
CREATE TABLE books(id TEXT PRIMARY KEY, ord INT, name TEXT, count INT, has_bn INT, source TEXT);
CREATE TABLE chapters(book TEXT, n INT, en TEXT, first TEXT, last TEXT, count INT, PRIMARY KEY(book, n));
CREATE TABLE hadith(id INTEGER PRIMARY KEY, book TEXT, num TEXT, ord REAL, sec INT, grade TEXT, ar TEXT, bn TEXT, en TEXT);
CREATE INDEX hadith_book ON hadith(book, sec, ord);
CREATE INDEX hadith_num ON hadith(book, num);
CREATE TABLE qtr(ed TEXT, i INT, t TEXT, PRIMARY KEY(ed, i)) WITHOUT ROWID;
CREATE TABLE qtr_eds(ed TEXT PRIMARY KEY, lang TEXT, name TEXT, author TEXT, source TEXT);
CREATE TABLE tafsir(ed TEXT, s INT, a INT, t TEXT, PRIMARY KEY(ed, s, a)) WITHOUT ROWID;
CREATE TABLE tafsir_eds(ed TEXT PRIMARY KEY, lang TEXT, name TEXT, author TEXT, source TEXT);
CREATE TABLE enc(id INTEGER PRIMARY KEY, title TEXT, bn TEXT, ar TEXT, attribution TEXT, grade TEXT, expl TEXT, hints TEXT, words TEXT, cats TEXT, ref TEXT);
CREATE TABLE enc_cats(id INTEGER PRIMARY KEY, parent INT, title TEXT, count INT);
CREATE TABLE enc_in(cat INT, id INT, PRIMARY KEY(cat, id)) WITHOUT ROWID;
""")

# Quran verse index: (surah, ayah) -> 0..6235, from the counts in the app's own meta.json
meta = json.load(open(os.path.join(os.path.dirname(__file__), "../../app/src/main/assets/quran/meta.json"), encoding="utf-8"))
counts = [s["count"] for s in meta["surahs"]]
start = [0]
for c in counts: start.append(start[-1] + c)
assert start[-1] == 6236

# ---------------- Hadith books
H = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1"
HR = "https://raw.githubusercontent.com/fawazahmed0/hadith-api/1"
def hget(name):
    for base in (H, HR):
        j = getj(f"{base}/editions/{name}.min.json") or getj(f"{base}/editions/{name}.json")
        if j: return j
    return None

BOOKS = ["bukhari", "muslim", "abudawud", "tirmidhi", "nasai", "ibnmajah", "malik", "nawawi", "qudsi", "dehlawi"]
eds = getj(H + "/editions.min.json") or getj(HR + "/editions.json")
total = 0
for ordn, book in enumerate(BOOKS):
    names = [c["name"] for c in eds[book]["collection"]]
    have = lambda n: n in names
    ara = hget(f"ara-{book}") if have(f"ara-{book}") else None
    ara1 = hget(f"ara-{book}1") if have(f"ara-{book}1") else None
    ben = hget(f"ben-{book}") if have(f"ben-{book}") else None
    eng = hget(f"eng-{book}") if have(f"eng-{book}") else None
    base = eng or ara
    secs = base["metadata"]["sections"]
    det = base["metadata"].get("section_details", {})
    rows = {}
    def put(j, field):
        if not j: return
        for h in j["hadiths"]:
            k = str(h["hadithnumber"]).rstrip("0").rstrip(".") if "." in str(h["hadithnumber"]) else str(h["hadithnumber"])
            r = rows.setdefault(k, {"ord": float(h["hadithnumber"]), "sec": 0, "grade": "", "ar": "", "bn": "", "en": "", "arp": ""})
            r[field] = (h.get("text") or "").strip()
            ref = h.get("reference") or {}
            if ref.get("book") is not None and not r["sec"]: r["sec"] = int(ref["book"])
            g = h.get("grades") or []
            if g and not r["grade"]:
                r["grade"] = " | ".join(f'{x.get("grade","")} ({x.get("name","")})' for x in g)
    put(eng, "en"); put(ara, "ar"); put(ben, "bn"); put(ara1, "arp")
    # hadith-api puts sections by number range; fill sec from section_details when reference is missing
    if det:
        rng = []
        for sk, d in det.items():
            try: rng.append((float(d["hadithnumber_first"]), float(d["hadithnumber_last"]), int(sk)))
            except Exception: pass
        for r in rows.values():
            if not r["sec"]:
                for a, b, sk in rng:
                    if a <= r["ord"] <= b and a > 0: r["sec"] = sk; break
    nbn = sum(1 for r in rows.values() if r["bn"])
    for k, r in rows.items():
        if not (r["ar"] or r["bn"] or r["en"]): continue
        db.execute("INSERT INTO hadith(book,num,ord,sec,grade,ar,bn,en) VALUES(?,?,?,?,?,?,?,?)",
                   (book, k, r["ord"], r["sec"], r["grade"], r["ar"], r["bn"], r["en"]))
    for sk, nm in secs.items():
        d = det.get(sk, {})
        c = sum(1 for r in rows.values() if r["sec"] == int(sk))
        if c == 0 and not nm: continue
        db.execute("INSERT INTO chapters VALUES(?,?,?,?,?,?)", (book, int(sk), nm, str(d.get("hadithnumber_first", "")), str(d.get("hadithnumber_last", "")), c))
    db.execute("INSERT INTO books VALUES(?,?,?,?,?,?)", (book, ordn, eds[book]["name"], len(rows), 1 if nbn else 0, "fawazahmed0/hadith-api"))
    db.commit()
    total += len(rows)
    nosec = sum(1 for r in rows.values() if not r["sec"])
    say("hadith", book, len(rows), "rows; bangla", nbn, "; no-chapter", nosec, "; chapters", len(secs))
    say("  chapters", json.dumps(secs, ensure_ascii=False))
say("hadith total", total)

# ---------------- Quran translations
Q = "https://cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1"
QR = "https://raw.githubusercontent.com/fawazahmed0/quran-api/1"
qeds = getj(Q + "/editions.min.json") or getj(QR + "/editions.json")
for k, v in qeds.items():
    if v.get("language") in ("Bengali", "English") and not k.endswith(("_la", "_lad")):
        say("quran-ed", k, "|", v.get("author"), "|", v.get("source"), "|", v.get("comments", "")[:80])
# Bangla: every full translation there. English: Mufti Taqi Usmani (Hanafi), Pickthall and Yusuf Ali.
want = [k for k, v in qeds.items() if v.get("language") == "Bengali" and not k.endswith(("_la", "_lad")) and "muhiuddin" not in k]
want += [k for k in ("eng_muftitaqiusmani", "eng_mohammedmarmadu", "eng_abdullahyusufal") if k in qeds]
say("quran want", want)
for k in want:
    u = k.replace("_", "-")
    j = getj(f"{Q}/editions/{u}.min.json") or getj(f"{QR}/editions/{u}.json")
    if not j: continue
    vs = j["quran"]
    n = 0
    for v in vs:
        s, a = int(v["chapter"]), int(v["verse"])
        if 1 <= s <= 114 and 1 <= a <= counts[s - 1]:
            db.execute("INSERT OR REPLACE INTO qtr VALUES(?,?,?)", (k, start[s - 1] + a - 1, v["text"].strip())); n += 1
    lang = "bn" if qeds[k]["language"] == "Bengali" else "en"
    db.execute("INSERT OR REPLACE INTO qtr_eds VALUES(?,?,?,?,?)", (k, lang, qeds[k].get("name", k), qeds[k].get("author", ""), qeds[k].get("source", "") or "fawazahmed0/quran-api"))
    db.commit()
    say("quran", k, n, "verses")

# ---------------- Tafsir
T = "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir"
TR = "https://raw.githubusercontent.com/spa5k/tafsir_api/main/tafsir"
teds = getj(T + "/editions.json") or getj(TR + "/editions.json") or []
for e in teds:
    if e.get("language_name", "").lower() in ("bengali", "english"):
        say("tafsir-ed", e.get("slug"), "|", e.get("name"), "|", e.get("author_name"), "|", e.get("language_name"))
pick = []
for e in teds:
    sl = e.get("slug", ""); ln = e.get("language_name", "").lower()
    if ln == "bengali" and sl in ("bn-tafseer-ibn-e-kaseer", "bn-tafsir-abu-bakr-zakaria", "bengali-mokhtasar", "bn-tafsir-ahsanul-bayaan"):
        pick.append(e)
    if ln == "english" and sl in ("en-tafisr-ibn-kathir", "en-tafsir-maarif-ul-quran", "en-al-jalalayn"):
        pick.append(e)
def tsurah(args):
    sl, s = args
    return s, (getj(f"{T}/{sl}/{s}.json") or getj(f"{TR}/{sl}/{s}.json"))
for e in pick:
    sl = e["slug"]; n = 0
    with ThreadPoolExecutor(6) as ex:
        res = list(ex.map(tsurah, [(sl, s) for s in range(1, 115)]))
    for s, j in res:
        if not j: say("  tafsir missing", sl, s); continue
        arr = j.get("ayahs") if isinstance(j, dict) else j
        prev = None
        # A tafsir that explains several ayahs together repeats the same text on each; keep it once, on the first.
        for x in sorted(arr or [], key=lambda x: int(x.get("ayah") or x.get("verse") or 0)):
            t = (x.get("text") or "").strip()
            a = int(x.get("ayah") or x.get("verse") or 0)
            if t and a and t != prev:
                db.execute("INSERT OR REPLACE INTO tafsir VALUES(?,?,?,?)", (sl, s, a, t)); n += 1
            if t: prev = t
    db.execute("INSERT OR REPLACE INTO tafsir_eds VALUES(?,?,?,?,?)",
               (sl, "bn" if e["language_name"].lower() == "bengali" else "en", e.get("name", sl), e.get("author_name", ""), "spa5k/tafsir_api (quran.com / QUL)"))
    db.commit()
    say("tafsir", sl, n, "ayah texts")
    if n:
        sample = db.execute("SELECT s,a,substr(t,1,200) FROM tafsir WHERE ed=? LIMIT 1", (sl,)).fetchone()
        say("  sample", sample)

# ---------------- HadeethEnc.com, Bangla
E = "https://hadeethenc.com/api/v1"
cats = getj(f"{E}/categories/list/?language=bn") or []
say("enc categories", len(cats))
ids = {}
for c in cats:
    cid = int(c["id"])
    db.execute("INSERT OR REPLACE INTO enc_cats VALUES(?,?,?,?)", (cid, int(c.get("parent_id") or 0), c.get("title", ""), int(c.get("hadeeths_count") or 0)))
    page = 1
    while True:
        j = getj(f"{E}/hadeeths/list/?language=bn&category_id={cid}&page={page}&per_page=100")
        if not j or not j.get("data"): break
        for h in j["data"]:
            hid = int(h["id"]); ids[hid] = h.get("title", "")
            db.execute("INSERT OR IGNORE INTO enc_in VALUES(?,?)", (cid, hid))
        m = j.get("meta", {})
        if int(m.get("current_page", page)) >= int(m.get("last_page", page)): break
        page += 1
db.commit()
say("enc hadeeths listed", len(ids))
def one(hid):
    return hid, getj(f"{E}/hadeeths/one/?id={hid}&language=bn")
first = True
done = 0
with ThreadPoolExecutor(6) as ex:
    for hid, j in ex.map(one, sorted(ids)):
        if not j: continue
        if first: say("enc keys", list(j.keys())); say("enc sample", json.dumps(j, ensure_ascii=False)[:1500]); first = False
        def lst(x):
            if isinstance(x, list): return json.dumps(x, ensure_ascii=False)
            return x or ""
        db.execute("INSERT OR REPLACE INTO enc VALUES(?,?,?,?,?,?,?,?,?,?,?)", (
            hid, j.get("title", ""), j.get("hadeeth", ""), j.get("hadeeth_ar", ""), j.get("attribution", ""), j.get("grade", ""),
            ((j.get("hadeeth_intro") or "").strip() + "\n\n" if j.get("hadeeth_intro") else "") + (j.get("explanation") or ""),
            lst(j.get("hints")), lst(j.get("words_meanings")), lst(j.get("categories")), j.get("reference", "") or ""))
        done += 1
        if done % 500 == 0: db.commit(); say("  enc", done)
db.commit()
say("enc saved", done)

# ---------------- Search index (contentless FTS4, simple tokenizer; punctuation turned to spaces)
db.executescript("""
CREATE VIRTUAL TABLE hadith_fts USING fts4(content="", t);
CREATE VIRTUAL TABLE enc_fts USING fts4(content="", t);
""")
AR_MARKS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
PUNCT = re.compile(r"[\s\.,;:!\?\"'\(\)\[\]\{\}\-–—“”‘’।॥،؛؟«»ﷺ*/\\|]+")
def norm(s):
    s = AR_MARKS.sub("", s or "")
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا").replace("ى", "ي").replace("ة", "ه")
    return PUNCT.sub(" ", s.lower()).strip()
cur = db.execute("SELECT id, ar, bn, en FROM hadith")
db.executemany("INSERT INTO hadith_fts(docid, t) VALUES(?,?)", ((i, norm(" ".join((ar, bn, en)))) for i, ar, bn, en in cur.fetchall()))
cur = db.execute("SELECT id, title, bn, ar, expl FROM enc")
db.executemany("INSERT INTO enc_fts(docid, t) VALUES(?,?)", ((i, norm(" ".join(x or "" for x in r))) for i, *r in cur.fetchall()))
db.execute("INSERT INTO hadith_fts(hadith_fts) VALUES('optimize')")
db.execute("INSERT INTO enc_fts(enc_fts) VALUES('optimize')")

VERSION = os.environ.get("LIB_VERSION", "1")
db.execute("INSERT OR REPLACE INTO meta VALUES('version', ?)", (VERSION,))
db.execute("INSERT OR REPLACE INTO meta VALUES('built', ?)", (time.strftime("%Y-%m-%d"),))
db.commit()
for t in ["books", "chapters", "hadith", "qtr", "qtr_eds", "tafsir", "tafsir_eds", "enc", "enc_cats", "enc_in"]:
    say("count", t, db.execute(f"SELECT count(*) FROM {t}").fetchone()[0])
db.execute("VACUUM")
try:
    for name, sz in db.execute("SELECT name, SUM(pgsize) FROM dbstat GROUP BY name ORDER BY 2 DESC LIMIT 25"):
        say("size", name, round(sz / 1048576, 1), "MB")
except Exception as e:
    say("no dbstat", e)
db.close()
size = os.path.getsize(db_path)
gz = os.path.join(OUT, "islam-library.db.gz")
with open(db_path, "rb") as f, gzip.open(gz, "wb", 6) as g:
    while True:
        b = f.read(1 << 20)
        if not b: break
        g.write(b)
h = hashlib.sha256(open(gz, "rb").read()).hexdigest()
json.dump({"version": int(VERSION), "size": size, "gz": os.path.getsize(gz), "sha256": h}, open(os.path.join(OUT, "library.json"), "w"))
say("db bytes", size, "gz bytes", os.path.getsize(gz), "sha256", h)
