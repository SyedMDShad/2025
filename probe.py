import re, urllib.request, urllib.parse, os, gzip, http.cookiejar, time, html
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); rep.write(s + "\n"); rep.flush()
cj = http.cookiejar.CookieJar(); op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(url, form=None, timeout=150):
    h = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"}
    data = urllib.parse.urlencode(form, doseq=True).encode() if form is not None else None
    t0 = time.time()
    with op.open(urllib.request.Request(url, data=data, headers=h), timeout=timeout) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        log("  GET", url[:90], r.status, len(b), "%.1fs" % (time.time() - t0))
        return b.decode("utf-8", "ignore")
def strip(t): return re.sub(r"\s+", " ", html.unescape(re.sub(r"<script.*?</script>|<[^>]+>", " ", t, flags=re.S)))
base = "https://market.dam.gov.bd/"
page = get(base + "larger_district_retail_price_report")
tok = re.search(r'name="csrf_webspice_tkn" value="([^"]+)"', page).group(1)
i = page.find('name="Commodity_id[]"'); seg = page[i:i+60000]
coms = re.findall(r'<option value="([^"]+)"', seg[:seg.find("</select>")])
log("commodities", len(coms), coms[:8])
for dv, ds in [("8|Rangpur", "37|Nilphamari"), ("4|Barisal", "45|Barisal"), ("1|Dhaka", None)]:
    if ds is None:
        dl = get(base + "get_district_list_eng", {"data_id[]": [dv], "csrf_webspice_tkn": tok})
        ds = next((v for v, t in re.findall(r'value="([^"]+)"[^>]*>([^<]+)', dl) if t.strip() == "Dhaka"), None)
    for d in ["2026-12-18", "2026-12-17", "2026-12-14"]:
        form = {"csrf_webspice_tkn": tok, "Division_id[]": [dv], "District_id[]": [ds], "Commodity_id[]": coms, "date": d, "filter": "Generate Report"}
        try:
            r = get(base + "larger_district_retail_price_report", form)
            k = r.find('id="printArea"'); txt = strip(r[k:k+40000]) if k >= 0 else strip(r)[-3000:]
            log("LARGER", ds, d, txt[:1500])
            open("out/larger_%s_%s.html" % (ds.split("|")[1], d), "w").write(r)
            if len(re.findall(r"\d+\.\d\d", txt)) > 5: break
        except Exception as e: log("ERR", ds, d, repr(e))
# subdistrict report Nilphamari Sadar
page2 = get(base + "subdistrict_retail_price_report"); tok2 = re.search(r'name="csrf_webspice_tkn" value="([^"]+)"', page2).group(1)
for d in ["2026-12-18", "2026-12-15"]:
    try:
        r = get(base + "subdistrict_retail_price_report", {"csrf_webspice_tkn": tok2, "Division_id[]": ["8|Rangpur"], "District_id[]": ["37|Nilphamari"],
                "Subdistrict_id[]": ["272|Nilpamari Sadar"], "PriceType_id": "4", "date": d, "filter": "Generate Report"})
        k = r.find('id="printArea"'); log("SUBDIST", d, strip(r[k:k+20000])[:1200] if k >= 0 else strip(r)[-1500:])
    except Exception as e: log("ERR sub", repr(e))
