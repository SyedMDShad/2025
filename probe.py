import json, re, urllib.request, os, gzip
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s); rep.write(s + "\n"); rep.flush()
def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"})
    with urllib.request.urlopen(req, timeout=40) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        return r.status, b.decode("utf-8", "ignore")
def save(name, t): open("out/" + name, "w").write(t[:3000000])
def hosts(t): return sorted(set(re.findall(r'https?://[a-zA-Z0-9.-]+(?:/[a-zA-Z0-9_./-]*)?', t)))
def ctx(t, pat, n=4, before=400, after=100):
    for m in list(re.finditer(pat, t))[:n]: log(" ctx", repr(t[max(0, m.start()-before):m.start()+after]))
def tryit(name, fn):
    log("=====", name)
    try: fn()
    except Exception as e: log("ERROR", repr(e)[:300])
def chaldal():
    s, t = get("https://chaldal.com/eggs"); save("chaldal_eggs.html", t); log("eggs", s, len(t))
    ctx(t, r"৳", 4, 600, 100); ctx(t, r"Farm Fresh", 2)
def shwapno():
    s, t = get("https://www.shwapno.com/search?q=egg"); save("shwapno.html", t); log(s, len(t))
    ctx(t, "৳", 6, 600, 100); log("next_f", t.find("self.__next_f"))
def meena():
    s, t = get("https://meenabazaronline.com/")
    for js in re.findall(r'src="(main[^"]+\.js)"', t):
        s2, j = get("https://meenabazaronline.com/" + js); log(js, len(j))
        log([h for h in hosts(j) if "google" not in h][:40])
def arogga():
    s, t = get("https://www.arogga.com/"); log(s, len(t))
    for js in re.findall(r'src="(/_next/static/chunks/[^"]+\.js)"', t)[:30]:
        try:
            s2, j = get("https://www.arogga.com" + js)
            hs = [h for h in hosts(j) if "api" in h]
            if hs: log(js, hs[:20])
        except Exception: pass
    s, t = get("https://www.arogga.com/search?_search=egg"); save("arogga_search.html", t); log("search", s, len(t)); ctx(t, "৳", 3, 500, 80)
def agora():
    s, t = get("https://agorasuperstores.com/search?q=egg"); save("agora_search.html", t); log(s, len(t))
    ctx(t, r'(৳|Tk\.?|BDT)\s*\d', 5, 500, 80)
def aarong():
    s, t = get("https://www.aarong.com/bgd/search?q=bowl"); save("aarong.html", t); log(s, len(t)); ctx(t, r'(৳|BDT|Tk)\s*[\d,]+', 4)
def othoba():
    s, t = get("https://othoba.com/search?q=egg"); save("othoba.html", t); log(s, len(t)); ctx(t, r'(৳|Tk)\s*[\d,]+', 4)
def dam():
    s, f = get("https://market.dam.gov.bd/global/js/functions.js?v=2.1")
    ctx(f, r'(ajax|url\s*:|\.post\(|child)', 15, 100, 250)
    s, t = get("https://market.dam.gov.bd/market_daily_price_report?L=E")
    for m in re.finditer(r'<script', t):
        seg = t[m.start():m.start()+1500]
        if "drp_" in seg or "ajax" in seg: log(" script", repr(seg))
def daraz():
    s, t = get("https://www.daraz.com.bd/catalog/?ajax=true&q=plastic+chair&page=1")
    its = json.loads(t)["mods"]["listItems"]; log("daraz", len(its), [(i["name"], i["price"]) for i in its[:5]])
for n, f in [("chaldal", chaldal), ("shwapno", shwapno), ("meena", meena), ("arogga", arogga), ("agora", agora), ("aarong", aarong), ("othoba", othoba), ("dam", dam), ("daraz", daraz)]:
    tryit(n, f)
