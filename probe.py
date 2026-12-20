import json, re, urllib.request, urllib.parse, os, gzip, http.cookiejar, datetime
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s); rep.write(s + "\n"); rep.flush()
cj = http.cookiejar.CookieJar()
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def get(url, form=None, headers=None):
    h = {"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"}; h.update(headers or {})
    data = urllib.parse.urlencode(form, doseq=True).encode() if form is not None else None
    with op.open(urllib.request.Request(url, data=data, headers=h), timeout=40) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        return r.status, b.decode("utf-8", "ignore")
def save(name, t): open("out/" + name, "w").write(t[:3000000])
def ctx(t, pat, n=4, before=400, after=100):
    for m in list(re.finditer(pat, t))[:n]: log(" ctx", repr(t[max(0, m.start()-before):m.start()+after]))
def tryit(name, fn):
    log("=====", name)
    try: fn()
    except Exception as e: log("ERROR", repr(e)[:300])
def agora():
    s, t = get("https://agorasuperstores.com/home"); log(len(t))
    ctx(t, r'data-price="[1-9]', 3, 900, 200)
    ctx(t, r'৳\s*[1-9]', 3, 900, 100)
    log("links", sorted(set(re.findall(r'href="(https://agorasuperstores\.com/[a-z0-9/_-]+)"', t)))[:60])
def shwapno():
    s, t = get("https://www.shwapno.com/search?q=soybean%20oil")
    raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
    i = raw.find('"initialData"'); log("initialData at", i)
    names = re.findall(r'"name":"([^"]+)","sku"', raw); prices = re.findall(r'"priceValue":([\d.]+)', raw)
    log(len(names), list(zip(names, prices))[:12])
    log(sorted(set(re.findall(r'href="(/[a-z0-9-]+)"', t)))[:80])
def meena():
    s, t = get("https://meenabazaronline.com/")
    for js in re.findall(r'src="(main[^"]+\.js)"', t):
        s2, j = get("https://meenabazaronline.com/" + js)
        ctx(j, r'mbonlineapi', 6, 200, 300)
        log(sorted(set(re.findall(r'["\'`](/?api/[A-Za-z0-9/_-]+)', j)))[:80])
def arogga():
    s, j = get("https://www.arogga.com/_next/static/chunks/389lox2dolblm.js")
    ctx(j, r'api\.arogga\.com', 4, 200, 300)
    log(sorted(set(re.findall(r'["\'`](/[a-z]+/v\d/[A-Za-z0-9/_-]+)', j)))[:80])
def dam():
    s, t = get("https://market.dam.gov.bd/market_daily_price_report?L=E")
    tok = re.search(r'name="csrf_webspice_tkn" value="([^"]+)"', t).group(1)
    s, f = get("https://market.dam.gov.bd/global/js/functions.js?v=2.1")
    m = re.search(r'url_prefix\s*=\s*([^;]+);', f); log("url_prefix", m.group(1) if m else None)
    log("endpoints", sorted(set(re.findall(r'url_prefix \+ "([a-z_]+)"', f))))
    base = "https://market.dam.gov.bd/"
    s, d = get(base + "get_division_list_eng", {"csrf_webspice_tkn": tok}); log("div", d[:800])
    divs = dict((v.strip(), k) for k, v in re.findall(r'value="(\d+)"[^>]*>([^<]+)<', d))
    for dv in ["Rangpur", "Barisal", "Barishal", "Dhaka"]:
        if dv not in divs: continue
        s, dd = get(base + "get_district_list_eng", {"data_id[]": divs[dv], "csrf_webspice_tkn": tok}); log(dv, "districts", re.sub(r'\s+', ' ', dd)[:900])
    save("dam_functions.js", f)
def daraz():
    s, t = get("https://www.daraz.com.bd/catalog/?ajax=true&q=bucket&page=1")
    its = json.loads(t)["mods"]["listItems"]; log("daraz", len(its), [(i["name"], i["price"]) for i in its[:5]])
for n, f in [("agora", agora), ("shwapno", shwapno), ("meena", meena), ("arogga", arogga), ("dam", dam), ("daraz", daraz)]:
    tryit(n, f)
