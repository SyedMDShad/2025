"""Downloads the public Islamic datasets SYED Islam uses and turns them into small offline files.
Runs on GitHub Actions (the build machine can reach these sites). Output goes to out/."""
import json, os, sys, urllib.request, gzip, hashlib

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
log = open(os.path.join(OUT, "prep-log.txt"), "w")

def say(*a):
    s = " ".join(str(x) for x in a); print(s); log.write(s + "\n"); log.flush()

def get(url, tries=3):
    for t in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "syed-islam-build"})
            with urllib.request.urlopen(req, timeout=120) as r:
                b = r.read()
                if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
                return b
        except Exception as e:
            say("retry", url, e)
    raise SystemExit("failed: " + url)

def try_get(url):
    try: return get(url, 2)
    except SystemExit: return None

# ---------- Quran (Tanzil text and translations, served by api.alquran.cloud)
eds = {"ar": "quran-uthmani", "en": "en.sahih", "bn": "bn.bengali"}
meta = None
for lang, ed in eds.items():
    d = json.loads(get(f"https://api.alquran.cloud/v1/quran/{ed}"))["data"]
    say("quran", ed, d["edition"]["name"], d["edition"].get("englishName"))
    lines = []
    for s in d["surahs"]:
        for a in s["ayahs"]:
            t = a["text"].replace("\n", " ").replace("|", "/").strip()
            lines.append(f'{s["number"]}|{a["numberInSurah"]}|{t}')
    assert len(lines) == 6236, (ed, len(lines))
    open(os.path.join(OUT, f"quran_{lang}.txt"), "w", encoding="utf-8").write("\n".join(lines) + "\n")
    if lang == "ar":
        meta = []
        for s in d["surahs"]:
            meta.append({"n": s["number"], "ar": s["name"], "en": s["englishName"], "tr": s["englishNameTranslation"],
                         "type": s["revelationType"], "count": len(s["ayahs"]),
                         "juz": [a["juz"] for a in s["ayahs"]], "sajda": [a["numberInSurah"] for a in s["ayahs"] if a.get("sajda")]})
        assert len(meta) == 114
        json.dump(meta, open(os.path.join(OUT, "surahs_raw.json"), "w", encoding="utf-8"), ensure_ascii=False)
say("bismillah line of 2:1 ar:", open(os.path.join(OUT, "quran_ar.txt"), encoding="utf-8").read().split("\n")[7][:80])

# ---------- Hadith (fawazahmed0/hadith-api, Unlicense)
H = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1"
ed = json.loads(get(H + "/editions.min.json"))
json.dump(ed, open(os.path.join(OUT, "hadith_editions.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
for book, v in ed.items():
    names = [c["name"] for c in v["collection"]]
    say("hadith", book, v["name"], names)
sizes = {}
for book, v in ed.items():
    for c in v["collection"]:
        if c["language"] in ("Arabic", "English", "Bengali"):
            b = try_get(f'{H}/editions/{c["name"]}.min.json')
            if b is None: say("missing", c["name"]); continue
            sizes[c["name"]] = len(b)
            j = json.loads(b)
            hs = j.get("hadiths", [])
            say("  ", c["name"], len(b), "bytes", len(hs), "hadiths", "sections", len(j.get("metadata", {}).get("sections", {})))
            if c["name"] in ("ben-bukhari", "eng-bukhari", "ara-bukhari", "ben-nawawi", "eng-nawawi", "ara-nawawi"):
                open(os.path.join(OUT, f'sample_{c["name"]}.json'), "w", encoding="utf-8").write(
                    json.dumps({"metadata": j.get("metadata"), "hadiths": hs[:5]}, ensure_ascii=False, indent=1))
            if c["name"].endswith("nawawi") or c["name"].endswith("qudsi"):
                open(os.path.join(OUT, f'{c["name"]}.json'), "wb").write(b)
json.dump(sizes, open(os.path.join(OUT, "hadith_sizes.json"), "w"), indent=1)

# ---------- Hisnul Muslim duas (hisnmuslim.com)
for name in ["husn.json", "husn_ar.json", "husn_en.json", "husn_bn.json", "ar/husn_ar.json", "en/husn_en.json", "bn/husn_bn.json"]:
    b = try_get("https://www.hisnmuslim.com/api/" + name)
    say("hisn", name, None if b is None else len(b))
    if b is not None:
        open(os.path.join(OUT, "hisn_" + name.replace("/", "_")), "wb").write(b)

# ---------- Fonts (SIL Open Font License, from the Google Fonts repository)
for path in ["ofl/amiriquran/AmiriQuran-Regular.ttf", "ofl/amiriquran/OFL.txt", "ofl/amiri/Amiri-Regular.ttf"]:
    b = try_get("https://raw.githubusercontent.com/google/fonts/main/" + path)
    say("font", path, None if b is None else len(b))
    if b is not None: open(os.path.join(OUT, os.path.basename(path)), "wb").write(b)

# ---------- Prayer time reference to test the app's own calculation (Karachi method, Hanafi Asr)
places = {"dhaka": (23.8525, 90.4176), "domar": (26.1006, 88.8364), "gournadi": (22.9712, 90.2283)}
ref = {}
for p, (la, lo) in places.items():
    for date in ["16-12-2026", "21-06-2027", "10-02-2027", "20-03-2027"]:
        b = try_get(f"https://api.aladhan.com/v1/timings/{date}?latitude={la}&longitude={lo}&method=1&school=1&timezonestring=Asia/Dhaka")
        if b:
            d = json.loads(b)["data"]
            ref[f"{p} {date}"] = {k: d["timings"][k] for k in ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"]}
            ref[f"{p} {date}"]["hijri"] = d["date"]["hijri"]["date"]
json.dump(ref, open(os.path.join(OUT, "prayer_ref.json"), "w"), indent=1)
say("prayer ref", len(ref))
b = try_get("https://api.aladhan.com/v1/hijriCalendarByCity/1448/9?city=Dhaka&country=Bangladesh&method=1&school=1")
if b: open(os.path.join(OUT, "ramadan1448_aladhan.json"), "wb").write(b)
say("done")
