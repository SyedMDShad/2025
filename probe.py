import json, re, urllib.request, urllib.parse, os, gzip, http.cookiejar, time, html
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); rep.write(s + "\n"); rep.flush()
cj = http.cookiejar.CookieJar(); op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(url, form=None, timeout=60):
    h = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"}
    data = urllib.parse.urlencode(form, doseq=True).encode() if form is not None else None
    t0 = time.time()
    with op.open(urllib.request.Request(url, data=data, headers=h), timeout=timeout) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        log("  GET", url[:90], r.status, len(b), "%.1fs" % (time.time() - t0))
        return b.decode("utf-8", "ignore")
def save(n, t): open("out/" + n, "w").write(t[:2500000])
try:
    t = get("https://agorasuperstores.com/category/grocery-essentials"); save("agora_cat.html", t)
    i = t.find("data-price"); log("agora cat first data-price at", i); log(repr(t[max(0,i-2500):i+300]))
    log("pages", sorted(set(re.findall(r'[?&]page=(\d+)', t)))[:20])
except Exception as e: log("agora ERR", repr(e))
try:
    base = "https://market.dam.gov.bd/"
    page = get(base + "market_daily_price_report?L=E"); save("dam_page.html", page)
    for m in re.finditer(r"date_picker|datepicker\(|format", page): log(" dp", repr(page[max(0,m.start()-200):m.start()+300])); 
    tok = re.search(r'name="csrf_webspice_tkn" value="([^"]+)"', page).group(1)
    form = {"csrf_webspice_tkn": tok, "Division_id[]": ["8|Rangpur"], "district_id[]": ["37|Nilphamari"], "sub_district_id[]": [], "market_id[]": [], "PriceType_id[]": ["4"]}
    sl = get(base + "get_subdistrict_list_eng", {"data_id[]": ["37|Nilphamari"], "csrf_webspice_tkn": tok}); log(sl[:500])
    sv = re.findall(r'value="([^"]+)"', sl)
    ml = get(base + "get_market_list_eng", {"data_id[]": sv, "csrf_webspice_tkn": tok}); log(ml[:500])
    mv = re.findall(r'value="([^"]+)"', ml)
    for d in ["2026-12-19", "19-12-2026", "19/12/2026", "12/19/2026"]:
        f = dict(form); f["sub_district_id[]"] = sv; f["market_id[]"] = mv; f["date"] = d; f["filter"] = "Generate Report"
        try:
            r = get(base + "market_daily_price_report?L=E", f, timeout=120)
            i = r.find('id="printArea"'); seg = r[i:i+20000]
            txt = re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", seg)))
            log("date", d, "printArea", i, "text:", txt[:1500])
            save("dam_report_%s.html" % d.replace("/", "-"), r)
            if len(txt) > 300: break
        except Exception as e: log("report ERR", d, repr(e))
except Exception as e: log("dam ERR", repr(e))
