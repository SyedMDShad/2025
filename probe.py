import re, urllib.request, urllib.parse, os, gzip, http.cookiejar, time, html
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); rep.write(s + "\n"); rep.flush()
cj = http.cookiejar.CookieJar(); op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(url, form=None, timeout=120):
    h = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"}
    data = urllib.parse.urlencode(form, doseq=True).encode() if form is not None else None
    t0 = time.time()
    with op.open(urllib.request.Request(url, data=data, headers=h), timeout=timeout) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        log("  GET", url[:110], r.status, len(b), "%.1fs" % (time.time() - t0))
        return b.decode("utf-8", "ignore")
def text(t): return re.sub(r"\s+", " ", html.unescape(re.sub(r"<script.*?</script>|<style.*?</style>", " ", t, flags=re.S)))
def strip(t): return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", t)))
base = "https://market.dam.gov.bd"
for i, path in enumerate(["/larger_district_retail_price_report", "/subdistrict_retail_price_report", "/damweb/PublicPortal/MarketDisplayFullScreen.php",
                          "/retail_price_commodity_report", "/damweb/PublicPortal/ViewReport.php?reportname=DailyPricePubDistrictBy.rptdesign"]):
    try:
        t = get(base + path); open("out/p%d.html" % i, "w").write(t)
        f = t.find("<form")
        log("FORM", path, strip(t[f:f+3000])[:800] if f >= 0 else "none")
        log("FIELDS", re.findall(r'<(?:select|input)[^>]*name="([^"]+)"', t)[:30])
        tb = t.find("<table")
        log("TABLE", strip(t[tb:tb+6000])[:2000] if tb >= 0 else "none")
        log("AJAX", sorted(set(re.findall(r'url\s*:\s*["\']([^"\']+)', t)))[:20], sorted(set(re.findall(r'\.(?:php|rptdesign)[^"\'\s]*', t)))[:20])
    except Exception as e: log("ERR", path, repr(e))
