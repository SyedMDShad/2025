"""SYED Bazar price collector. Runs on GitHub Actions at 1 AM and 1 PM Bangladesh time.
Reads the item list, looks up public prices from shop websites and the Department of
Agricultural Marketing (DAM) daily market report, and writes prices.json.
No price is ever made up: a shop that can't be read keeps its last real prices, marked old."""
import json, re, sys, os, time, gzip, html, urllib.request, urllib.parse, http.cookiejar, datetime, statistics, traceback
sys.path.insert(0, os.path.dirname(__file__))
from make_items import load

UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
BD = datetime.timezone(datetime.timedelta(hours=6))
NOW = datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0)
STAMP = NOW.isoformat().replace("+00:00", "Z")
LOG = []
def log(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); LOG.append(s)

cj = http.cookiejar.CookieJar()
OP = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(url, form=None, headers=None, timeout=40):
    h = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"}; h.update(headers or {})
    data = urllib.parse.urlencode(form, doseq=True).encode() if form is not None else None
    for attempt in range(3):
        try:
            with OP.open(urllib.request.Request(url, data=data, headers=h), timeout=timeout) as r:
                b = r.read()
                if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
                return b.decode("utf-8", "ignore")
        except urllib.error.HTTPError as e:
            if e.code in (403, 404): raise
            if attempt == 2: raise
        except Exception:
            if attempt == 2: raise
        time.sleep(2 + attempt * 3)

# ---------- matching ----------
SYN = {"soyabean": "soybean", "chilli": "chili", "chillies": "chili", "eggs": "egg", "potatoes": "potato", "tomatoes": "tomato",
       "onions": "onion", "ltr": "l", "litre": "l", "liter": "l", "lentils": "lentil", "dal": "lentil", "daal": "lentil",
       "atta": "atta", "aata": "atta", "ata": "atta", "moyda": "maida", "biscuits": "biscuit", "noodle": "noodles", "buckets": "bucket",
       "chairs": "chair", "fans": "fan", "masala": "masala", "mosla": "masala", "toothpastes": "toothpaste", "shampoos": "shampoo",
       "grapes": "grape", "apples": "apple", "oranges": "orange", "dates": "date", "bananas": "banana", "mangoes": "mango",
       "nuts": "nut", "cashews": "cashew", "almonds": "almond", "peanuts": "peanut", "raisins": "raisin", "chickpeas": "chickpea"}
CONFLICT = set("""noodles sauce powder paste chips biscuit cookies cake soap shampoo toy toys oil cream lotion juice drink drinks
spray cleaner pickle achar jam jelly flavour flavor flavored candy chocolate seed seeds frozen nuggets sausage tray beater holder
box container machine cutter slicer peeler grinder maker stand bag bags cover powdered masala mix cereal ketchup spread butter
tablet tablets syrup capsule vinegar essence wash mask shampoo bottle jar case charger cable led light battery""".split())
STOP = set("the of and a an with for in fresh loose packet pack big small large".split())
SOFT = set("""bottle loose packet pack deshi local china indian imported long round big small white brown red green black coarse
medium fine farm litre l plastic wooden kath steel glass""".split())
CONFLICT |= set("tuna sardine chunk chunks fillet".split())

def norm(s):
    s = html.unescape(s).lower().replace("±", " ")
    s = re.sub(r"[^a-z0-9]+", " ", s)
    return " ".join(SYN.get(w, w) for w in s.split())

def overrides(item):
    q = x = None
    for tok in item["k"].split():
        if tok.startswith("q="): q = tok[2:].replace("+", " ")
        if tok.startswith("x="): x = tok[2:].replace("+", " ")
    return q, (norm(x).split() if x else [])

def base_terms(item):
    q, _ = overrides(item)
    if q: return norm(q).split()
    en = item["en"]
    main = re.sub(r"\(.*?\)", " ", en)
    paren = " ".join(re.findall(r"\((.*?)\)", en))
    terms = [w for w in norm(main).split() if w not in STOP and not w.isdigit()]
    terms += [w for w in norm(paren).split() if w not in STOP and w not in SOFT and not w.isdigit()]
    return terms or norm(main).split()

def item_words(item):
    return set(norm(item["en"] + " " + item["k"]).split())

def matches(item, pname):
    words = set(norm(pname).split())
    terms = base_terms(item)
    if not all(t in words or (t + "s") in words for t in terms):
        return False
    own = item_words(item)
    _, excl = overrides(item)
    if any(w in words for w in excl): return False
    return not any(w in CONFLICT and w not in own for w in words)

# ---------- pack size -> unit price ----------
def parse_size(name):
    n = html.unescape(name).lower().replace("±", "")
    n = re.sub(r"\(\s*\)", " ", n)
    m = re.search(r"(\d+(?:\.\d+)?)\s*(?:x\s*(\d+(?:\.\d+)?)\s*)?(kg|kgs|gm|gms|g|gram|grams|ltr|ltrs|litre|liter|l|ml|pcs|pc|pieces|piece|psc|dozen)\b", n)
    if not m: return None
    v = float(m.group(1)); u = m.group(3)
    if m.group(2): v = v * float(m.group(2))
    if u in ("kg", "kgs"): return ("kg", v)
    if u in ("gm", "gms", "g", "gram", "grams"): return ("kg", v / 1000)
    if u in ("ltr", "ltrs", "litre", "liter", "l"): return ("L", v)
    if u == "ml": return ("L", v / 1000)
    if u == "dozen": return ("pc", v * 12)
    return ("pc", v)

def unit_price(item, name, price, loose_unit=None):
    u = item["u"]; size = parse_size(name)
    if size is None and loose_unit: size = loose_unit
    if u in ("kg", "L"):
        if size and size[0] == u and size[1] > 0: return round(price / size[1], 2)
        return None
    if u in ("hali", "dozen"):
        k = 4 if u == "hali" else 12
        if size and size[0] == "pc" and size[1] > 0: return round(price / size[1] * k, 2)
        return None
    return round(price, 2)

def keep_reasonable(rows):
    vals = [r["up"] for r in rows if r.get("up")]
    if len(vals) >= 3:
        med = statistics.median(vals)
        rows = [r for r in rows if not r.get("up") or 0.35 * med <= r["up"] <= 2.8 * med]
    rows.sort(key=lambda r: (r.get("up") is None, r.get("up") or r["p"]))
    return rows[:5]

# ---------- sources ----------
def shwapno(items):
    out = {}
    def search(q):
        t = get("https://www.shwapno.com/search?q=" + urllib.parse.quote(q))
        raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
        res = []
        for m in re.finditer(r'\{"product":\{"name":"((?:[^"\\]|\\.)*)","sku":"(\d+)"', raw):
            seg = raw[m.end():m.end() + 1500]
            pv = re.search(r'"priceValue":([\d.]+)', seg)
            if pv: res.append((json.loads('"' + m.group(1) + '"'), float(pv.group(1))))
        return res
    for it in items:
        if it["c"] in ("electric", "stationery", "health"): continue
        q = " ".join(base_terms(it))
        try: res = search(q)
        except Exception as e:
            log("shwapno", q, "ERR", repr(e)[:120]); continue
        rows = []
        for name, price in res:
            if price <= 0 or not matches(it, name): continue
            loose = ("pc", 1) if " loose" in name.lower() and it["u"] in ("hali", "dozen") else None
            loose = loose or (("kg", 1) if it["u"] == "kg" and "loose" in name.lower() else None)
            rows.append({"n": name, "p": price, "up": unit_price(it, name, price, loose)})
        rows = keep_reasonable(rows)
        if rows: out[it["id"]] = rows
        time.sleep(0.6)
    return out

AGORA_CATS = ["baby-care", "baking-needs", "beauty-hygiene", "condiments", "dairy", "fish-meat", "grocery-essentials", "house-cleaning",
              "living", "pharmacy", "poultry", "snacks", "stationary", "veg-fruits", "milk_bread", "essential-itms", "all_products"]
def agora(items):
    prods = {}
    for c in AGORA_CATS:
        url = "https://agorasuperstores.com/" + (c if c in ("milk_bread", "essential-itms", "all_products") else "category/" + c)
        for page in range(1, 30):
            try: t = get(url + ("?page=%d" % page if page > 1 else ""), timeout=90)
            except Exception as e:
                log("agora", c, page, "ERR", repr(e)[:100]); break
            found = 0
            for m in re.finditer(r'prod_id=(\d+)".*?<h5 class="veg-title">(.*?)</h5>\s*(?:<p class="veg-subtext">(.*?)</p>)?.*?data-price="([\d.]+)"', t, re.S):
                pid, brand, sub, price = m.group(1), m.group(2).strip(), (m.group(3) or "").strip(), float(m.group(4))
                if pid not in prods: found += 1
                prods[pid] = (html.unescape(sub or brand), price)
            if found == 0: break
            time.sleep(0.5)
    log("agora products", len(prods))
    out = {}
    for it in items:
        rows = []
        for name, price in prods.values():
            if price <= 0 or not matches(it, name): continue
            loose = ("kg", 1) if it["u"] == "kg" and "loose" in name.lower() else None
            rows.append({"n": name, "p": price, "up": unit_price(it, name, price, loose)})
        rows = keep_reasonable(rows)
        if rows: out[it["id"]] = rows
    return out

DARAZ_CATS = {"kitchen", "home", "electric", "stationery", "personal", "clean", "baby"}
def daraz(items):
    out = {}
    for it in items:
        if it["c"] not in DARAZ_CATS: continue
        q = " ".join(base_terms(it))
        try: j = json.loads(get("https://www.daraz.com.bd/catalog/?ajax=true&q=" + urllib.parse.quote(q) + "&page=1"))
        except Exception as e:
            log("daraz", q, "ERR", repr(e)[:120]); time.sleep(3); continue
        rows = []
        for p in (j.get("mods", {}).get("listItems") or [])[:40]:
            try: price = float(p.get("price") or 0)
            except ValueError: continue
            name = p.get("name", "")
            if price <= 0 or not matches(it, name): continue
            rows.append({"n": name[:90], "p": price, "up": unit_price(it, name, price)})
        rows = keep_reasonable(rows)
        if rows: out[it["id"]] = rows
        time.sleep(1.2)
    return out

# DAM (Department of Agricultural Marketing) daily retail market report, by district.
DAM_AREAS = {"chilahati": ("Rangpur", ["Nilphamari"]), "barishal": ("Barisal", ["Barisal", "Barishal"]), "dhaka": ("Dhaka", ["Dhaka"])}
def opts(htmltext):
    return [(v, html.unescape(t).strip()) for v, t in re.findall(r'<option[^>]*value="([^"]*)"[^>]*>([^<]*)<', htmltext)]
def dam_rows(table_html):
    rows = []
    for tr in re.findall(r"<tr[^>]*>(.*?)</tr>", table_html, re.S):
        cells = [re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", c))).strip() for c in re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", tr, re.S)]
        if cells: rows.append(cells)
    return rows
def dam():
    base = "https://market.dam.gov.bd/"
    page = get(base + "market_daily_price_report?L=E")
    tok = re.search(r'name="csrf_webspice_tkn" value="([^"]+)"', page).group(1)
    divs = opts(get(base + "get_division_list_eng", {"csrf_webspice_tkn": tok}))
    result, debug = {}, {}
    for area, (dname, dists) in DAM_AREAS.items():
        dv = [v for v, t in divs if t.lower() == dname.lower()]
        if not dv: log("dam no division", dname); continue
        dl = opts(get(base + "get_district_list_eng", {"data_id[]": dv, "csrf_webspice_tkn": tok}))
        dd = [v for v, t in dl if t.lower() in [x.lower() for x in dists]]
        log("dam", area, "districts", dl[:20], "->", dd)
        if not dd: continue
        sl = opts(get(base + "get_subdistrict_list_eng", {"data_id[]": dd, "csrf_webspice_tkn": tok}))
        sv = [v for v, t in sl]
        ml = opts(get(base + "get_market_list_eng", {"data_id[]": sv, "csrf_webspice_tkn": tok}))
        log("dam", area, "upazilas", [t for v, t in sl], "markets", [t for v, t in ml][:30])
        mv = [v for v, t in ml]
        if not mv: continue
        got = None
        for days_back in range(0, 6):
            d = (NOW.astimezone(BD) - datetime.timedelta(days=days_back)).date()
            for fmt in ("%Y-%m-%d", "%d-%m-%Y", "%d/%m/%Y"):
                form = {"csrf_webspice_tkn": tok, "Division_id[]": dv, "district_id[]": dd, "sub_district_id[]": sv,
                        "market_id[]": mv, "PriceType_id[]": ["4"], "date": d.strftime(fmt), "filter": "Generate Report"}
                t = get(base + "market_daily_price_report?L=E", form, timeout=90)
                i = t.find('id="printArea"'); area_html = t[i:i + 400000] if i >= 0 else ""
                rows = [r for r in dam_rows(area_html) if len(r) >= 3]
                if len(rows) > 3:
                    got = (d.isoformat(), rows); break
            if got: break
        if not got:
            log("dam", area, "no report rows"); continue
        debug[area] = got[1][:60]
        log("dam", area, "date", got[0], "rows", len(got[1]), got[1][:8])
        result[area] = {"date": got[0], "rows": got[1]}
    return result, debug

# Turn DAM table rows into {item_id: {lo, hi, unit, date}} using an explicit name map.
DAM_MAP = json.load(open(os.path.join(os.path.dirname(__file__), "dam_map.json"), encoding="utf-8")) if os.path.exists(os.path.join(os.path.dirname(__file__), "dam_map.json")) else {}
def dam_prices(rep):
    out = {}
    for area, r in rep.items():
        vals = {}
        for cells in r["rows"]:
            name = cells[0] if not cells[0].isdigit() else (cells[1] if len(cells) > 1 else "")
            nums = [float(x.replace(",", "")) for x in cells if re.fullmatch(r"[\d,]+(?:\.\d+)?", x.replace(",", "")) and x not in (name,)]
            key = DAM_MAP.get(name.strip())
            if not key or len(nums) < 2: continue
            iid, factor = key if isinstance(key, list) else (key, 1)
            lo, hi = nums[-2] * factor, nums[-1] * factor
            if lo <= 0 or hi <= 0: continue
            if iid in vals: lo, hi = min(lo, vals[iid]["lo"]), max(hi, vals[iid]["hi"])
            vals[iid] = {"lo": round(lo, 1), "hi": round(hi, 1), "d": r["date"]}
        out[area] = vals
    return out

def main():
    data_dir, old_path, out_path = sys.argv[1], sys.argv[2], sys.argv[3]
    only = sys.argv[4].split(",") if len(sys.argv) > 4 else None
    cats, items = load(data_dir)
    old = {}
    if os.path.exists(old_path):
        try: old = json.load(open(old_path, encoding="utf-8"))
        except Exception: old = {}
    shops = {"shwapno": ("Shwapno", shwapno), "agora": ("Agora", agora), "daraz": ("Daraz", daraz)}
    feed = {"version": 1, "updated": STAMP, "sources": {}, "items": {}, "areas": {}}
    per_source = {}
    for key, (label, fn) in shops.items():
        if only and key not in only: continue
        t0 = time.time()
        try:
            res = fn(items); ok = len(res) > 0
        except Exception as e:
            log(key, "FAILED", repr(e)[:200]); traceback.print_exc(); res, ok = {}, False
        per_source[key] = res
        feed["sources"][key] = {"name": label, "ok": ok, "count": len(res), "t": STAMP if ok else (old.get("sources", {}).get(key, {}).get("t"))}
        log(key, "items", len(res), "secs", int(time.time() - t0))
    # carry forward a failed source's last real prices, marked old
    for key in shops:
        if only and key not in only: continue
        if not feed["sources"][key]["ok"]:
            for iid, rows in old.get("items", {}).items():
                for r in rows:
                    if r.get("s") == key:
                        per_source.setdefault(key, {}).setdefault(iid, []).append({k: v for k, v in r.items() if k != "s"} | {"old": True})
    for key, res in per_source.items():
        t = feed["sources"][key]["t"] if feed["sources"][key]["ok"] else None
        for iid, rows in res.items():
            for r in rows:
                rr = {"s": key, **r}
                if t and not r.get("old"): rr["t"] = t
                feed["items"].setdefault(iid, []).append(rr)
    # a run limited to some sources keeps the other sources' last results as they were
    if only:
        for key, meta in old.get("sources", {}).items():
            if key not in only: feed["sources"][key] = meta
        for iid, rows in old.get("items", {}).items():
            for r in rows:
                if r.get("s") not in only: feed["items"].setdefault(iid, []).append(r)
    # official area prices
    if not only or "dam" in only:
        try:
            rep, debug = dam()
            json.dump(debug, open(out_path + ".dam-debug.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
            feed["areas"] = dam_prices(rep)
            feed["sources"]["dam"] = {"name": "DAM", "ok": bool(rep), "count": sum(len(v) for v in feed["areas"].values()), "t": STAMP}
        except Exception as e:
            log("dam FAILED", repr(e)[:200]); traceback.print_exc()
            feed["areas"] = old.get("areas", {})
            feed["sources"]["dam"] = {"name": "DAM", "ok": False, "count": 0, "t": old.get("sources", {}).get("dam", {}).get("t")}
    if only and "dam" not in only:
        feed["areas"] = old.get("areas", {})
    json.dump(feed, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    open(out_path + ".log.txt", "w").write("\n".join(LOG))
    log("done:", len(feed["items"]), "items with shop prices")

if __name__ == "__main__":
    main()
