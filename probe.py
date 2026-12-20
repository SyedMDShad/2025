import re, json, urllib.request, urllib.parse, os, gzip, time, html
UA = "Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
os.makedirs("out", exist_ok=True)
rep = open("out/report.txt", "w")
def log(*a):
    s = " ".join(str(x) for x in a); print(s, flush=True); rep.write(s + "\n"); rep.flush()
def get(url, timeout=60):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        b = r.read()
        if r.headers.get("Content-Encoding") == "gzip": b = gzip.decompress(b)
        return r.status, b.decode("utf-8", "ignore")
WANT = {"potato": r"potato|alu\b", "onion": r"onion|piyaj|peyaj", "egg": r"\begg", "miniket": r"miniket", "soybean": r"soya?bean oil"}
def show(site, prods):
    for k, pat in WANT.items():
        hits = [(n, p) for n, p in prods if re.search(pat, n, re.I)]
        log(site, k, len(hits), hits[:12])
# Shwapno: category pages and search
def shw(url):
    s, t = get(url)
    raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
    out = []
    for m in re.finditer(r'\{"product":\{"name":"((?:[^"\\]|\\.)*)","sku":"(\d+)"', raw):
        pv = re.search(r'"priceValue":([\d.]+)', raw[m.end():m.end()+1500])
        if pv: out.append((json.loads('"' + m.group(1) + '"'), float(pv.group(1))))
    log("shwapno", url, s, len(out)); return out
sp = []
for u in ["https://www.shwapno.com/fresh-vegetables", "https://www.shwapno.com/eggs", "https://www.shwapno.com/rice", "https://www.shwapno.com/edible-oil",
          "https://www.shwapno.com/search?q=alu", "https://www.shwapno.com/search?q=potato%20loose", "https://www.shwapno.com/search?q=miniket", "https://www.shwapno.com/search?q=soyabean%20oil%201ltr"]:
    try: sp += shw(u)
    except Exception as e: log("shwapno ERR", u, repr(e)[:100])
show("SHWAPNO", sp)
# Agora
ap = []
for c in ["veg-fruits", "grocery-essentials", "poultry"]:
    try:
        s, t = get("https://agorasuperstores.com/category/" + c, 120)
        for m in re.finditer(r'product-details/[^"]*\?prod_id=(\d+)"', t):
            seg = t[m.end():m.end()+1500]
            ti = re.search(r'<h5 class="[a-z-]*title">(.*?)</h5>', seg, re.S); sb = re.search(r'<p class="[a-z-]*subtext">(.*?)</p>', seg, re.S); pr = re.search(r'data-price="([\d.]+)"', seg)
            if pr: ap.append((html.unescape(((sb.group(1) if sb else "") or (ti.group(1) if ti else "")).strip()), float(pr.group(1))))
    except Exception as e: log("agora ERR", c, repr(e)[:100])
show("AGORA", ap)
# Chaldal public pages: look for product data in the page itself
for u in ["https://chaldal.com/fresh-vegetable", "https://chaldal.com/eggs", "https://chaldal.com/rice"]:
    try:
        s, t = get(u)
        i = t.find("__reactAsyncStatePacket"); pk = t[i:i+3000000] if i >= 0 else ""
        names = re.findall(r'"(?:Name|NameWithoutSubText)"\s*:\s*"([^"]{3,80})"', pk)
        prices = re.findall(r'"(?:Price|MRP|Mrp|DiscountedPrice)"\s*:\s*([\d.]+)', pk)
        log("CHALDAL", u, s, len(t), "names", len(names), names[:15], "prices", prices[:10])
        for k in ["Potato", "Onion", "Egg", "Miniket"]:
            j = t.find(k)
            if j >= 0: log("  ctx", k, repr(t[max(0, j-200):j+200]))
    except Exception as e: log("chaldal ERR", u, repr(e)[:150])
for site, u in [("MEENA", "https://meenabazaronline.com/category/vegetables"), ("FOODPANDA", "https://www.foodpanda.com.bd/darkstore/w2lx/pandamart-gulshan-w2lx")]:
    try:
        s, t = get(u); log(site, u, s, len(t), "has price text:", bool(re.search(r"৳\s*\d|Tk\s*\d", t)))
    except Exception as e: log(site, u, "ERR", repr(e)[:150])
