#!/usr/bin/env python3
"""Makes assets/learn/lessons.json from the old app "Namaz shikkha o imamoti" (57, branch apps, apps/namaz/data).

Only what holds up against a source comes over:
  - a dua, dhikr or hadith whose Arabic stands word for word in one of the hadith books or HadeethEnc of the Islam library
    (vowel signs are ignored); the book and number shown are the ones it was found at. Weak ones are left out.
  - ayahs, only as references: the app shows them from its own Quran text and published translation.
Everything else of the old app was written without a source at hand and stays out.

Usage: lessons_check.py namaz.json islam.db   (namaz.json = the data files of apps/namaz dumped as one JSON object)
"""
import bisect, json, os, re, sqlite3, sys
from collections import Counter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app/src/main/assets")
BOOK = {"bukhari": "Sahih al-Bukhari", "muslim": "Sahih Muslim", "abudawud": "Sunan Abu Dawud", "tirmidhi": "Jami at-Tirmidhi",
        "nasai": "Sunan an-Nasai", "ibnmajah": "Sunan Ibn Majah", "malik": "Muwatta Malik", "nawawi": "Forty Hadith of an-Nawawi"}
BN = {"বুখারী": "bukhari", "মুসলিম": "muslim", "আবু দাউদ": "abudawud", "তিরমিযী": "tirmidhi", "নাসাঈ": "nasai", "ইবনে মাজাহ": "ibnmajah", "মালেক": "malik"}
DIG = str.maketrans("০১২৩৪৫৬৭৮৯", "0123456789")


def norm(s):
    s = re.sub('[\u064b-\u065f\u0670\u0610-\u061a\u06d6-\u06ed\u0640\u200c-\u200f\u08d3-\u08ff]', '', s)
    s = re.sub('[أإآٱا]', 'ا', s).replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي').replace('ء', '')
    return re.sub('[^\u0621-\u064a]+', '', s)


def main():
    old = json.load(open(sys.argv[1], encoding="utf-8"))
    db = sqlite3.connect(sys.argv[2])
    H = [(b, str(n), g or "", norm(a)) for b, n, g, a in db.execute("select book,num,grade,ar from hadith where ar<>''") if b in BOOK]
    big = "|".join(h[3] for h in H)
    pos, p = [], 0
    for h in H:
        pos.append(p); p += len(h[3]) + 1
    enc = [(att or "", g or "", norm(a)) for att, g, a in db.execute("select attribution,grade,ar from enc")]
    have = {norm(d.get("ar", "")) for c in json.load(open(ROOT + "/learn/duas.json", encoding="utf-8"))["cats"] for d in c["items"]}

    def weak(b, g):
        return b not in ("bukhari", "muslim", "nawawi") and (not re.search("sahih|hasan", g, re.I) or bool(re.search("da.?if|mawdu|munkar|weak", g, re.I)))

    def source(o):
        """The book and number this Arabic text is found at, or None."""
        n = norm(o["ar"])
        if len(n) < 14:
            return None
        hits, i = [], big.find(n)
        while i >= 0 and len(hits) < 80:
            hits.append(H[bisect.bisect_right(pos, i) - 1][:3]); i = big.find(n, i + 1)
        hits = [h for h in hits if not weak(h[0], h[2])]
        said = [(BN[k], num.translate(DIG)) for k, num in re.findall("(" + "|".join(BN) + r")\s*([০-৯]+)", o.get("ref", ""))]
        for h in hits:
            if (h[0], h[1]) in said:
                return "%s %s" % (BOOK[h[0]], h[1])
        if hits:
            h = sorted(hits, key=lambda h: list(BOOK).index(h[0]))[0]
            return "%s %s" % (BOOK[h[0]], h[1])
        return None

    EN = {"taqwa": "Taqwa", "salat": "Salah", "walidain": "Parents", "tawba": "Repentance", "sidq": "Honesty and halal income", "maut": "Death and the hereafter",
          "ramadan": "Ramadan", "prothibeshi": "Neighbours and people", "qurbani": "Qurbani", "ilm": "Knowledge", "jumma": "Friday", "parda": "Family and modesty",
          "zakat": "Zakat and charity"}
    seen, out, dropped = set(have), [], []

    def take(o, title, tbn):
        n = norm(o["ar"])
        if n in seen:
            return None
        s = source(o)
        if not s:
            dropped.append((title or tbn, o["ar"][:60])); return None
        seen.add(n)
        for k, new in RENAME.items():
            if s.endswith(k):
                if new is None: return None
                tbn = new
        return {"title": title or tbn, "tbn": tbn, "ar": o["ar"].replace("\u0670ه", "\u0670ه"), "bn": o.get("m", ""), "en": "", "ref": s, "bnp": o.get("u", "")}

    def ayahs(ref):
        s, a = ref.split(":"); lo, _, hi = a.partition("-")
        return ["%s:%d" % (s, i) for i in range(int(lo), int(hi or lo) + 1)]

    def verse(ref, tbn):
        q = ayahs(ref)
        return {"title": tbn, "tbn": tbn, "q": q, "ar": "", "bn": "", "en": "", "ref": "Quran " + ref, "bnp": ""}

    def section(name, bn, icon, items):
        items = [x for x in items if x]
        # the list needs a different title for every card
        count = Counter()
        for x in items:
            count[x["title"]] += 1
            if count[x["title"]] > 1:
                k = str(count[x["title"]]); x["title"] += " " + k; x["tbn"] += " " + k.translate(str.maketrans("0123456789", "০১২৩৪৫৬৭৮৯"))
        if items:
            out.append({"name": name, "bn": bn, "icon": icon, "items": items})

    def walk(chapters):
        for c in chapters:
            h = c["t"]
            for b in c["b"]:
                if isinstance(b, dict):
                    if isinstance(b.get("h"), str):
                        h = re.sub(r"^[০-৯]+[.।]\s*", "", b["h"])
                    if isinstance(b.get("ar"), str):
                        yield take(b, "", h)

    # clear names for the pieces whose old heading did not fit them; None = not worth a card of its own
    DT = {"sana": "সানা", "tasmiya": "বিসমিল্লাহ", "ruku": "রুকুর তাসবীহ", "tasmi": "রুকু থেকে ওঠার সময়", "sijda": "সিজদার তাসবীহ",
          "jalsa": "ক্ষমা, হেদায়াত ও রিযিকের দোয়া", "tashahhud": "তাশাহহুদ (আত্তাহিয়্যাতু)", "durud": "দরূদে ইবরাহীম", "masura": "দোয়া মাসূরা",
          "salam": "সালাম", "azanDua": "আযানের পরের দোয়া", "janazaAdult": "জানাযার দোয়া"}
    RENAME = {"Abu Dawud 499": "আযান: শুরুর তাকবীর", "Bukhari 462": "আযান: প্রথম শাহাদাত", "Bukhari 612": "আযান: দ্বিতীয় শাহাদাত", "Abu Dawud 501": "ফজরের আযানে",
              "Bukhari 610": None, "Abu Dawud 1512": "ফরজ নামাজের সালামের পর", "Bukhari 844": "ফরজ নামাজের পরের যিকির", "Abu Dawud 1522": "নামাজের পর সাহায্য চাওয়া",
              "Tirmidhi 3103": None, "Bukhari 6403": "তাওহীদের যিকির", "Muslim 6904": "হেদায়াত ও তাকওয়ার দোয়া", "Muslim 6903": "দ্বীন ও দুনিয়া ঠিক হওয়ার দোয়া",
              "Bukhari 1396": None, "Tirmidhi 3433": "মজলিস শেষের দোয়া"}

    section("In and after salah", "নামাজের ভেতরে ও পরে", "mosque", [take(v, "", DT.get(k, k)) for k, v in old["D"].items()] + list(walk(old["NAMAZ"])))
    section("More duas and dhikr", "আরও দোয়া ও যিকির", "heart", list(walk(old["DUA"] + old["BAYAN"] + old["ISLAM"])))
    for t in old["TOPICS"]:
        section(EN[t["id"]], "বিষয়: " + t["t"], "book", [verse(v, "কুরআন " + v.translate(str.maketrans("0123456789", "০১২৩৪৫৬৭৮৯"))) for v in t["v"]] + [take(h, "", "হাদীস") for h in t["h"]])
    prophets = []
    for n in old["NABI"]:
        name = re.sub(r"^[০-৯]+\.\s*", "", n["t"]).split(" — ")[0]
        prophets += [verse(b["q"], name) for b in n["b"] if isinstance(b, dict) and "q" in b]
    section("The prophets in the Quran", "কুরআনে নবীগণ", "book", prophets)
    json.dump({"cats": out}, open(ROOT + "/learn/lessons.json", "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    for c in out:
        print(len(c["items"]), c["bn"])
        for x in c["items"]:
            if x["ar"]:
                print("   ", x["tbn"], "|", x["ref"], "|", x["ar"][:70], "|", x["bn"][:60])
    print("left out, no word for word source:", len(dropped))
    for d in dropped: print("   -", d)


if __name__ == "__main__":
    main()
