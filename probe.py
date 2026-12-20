import sys, os, json, re, subprocess
subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", "bazar", "https://github.com/SyedMDShad/2025", "/tmp/app"], check=True)
sys.path.insert(0, "/tmp/app/syed-bazar/tools")
import collect as c
from make_items import load
os.makedirs("out", exist_ok=True); rep = open("out/report.txt", "w")
cats, items = load("/tmp/app/syed-bazar/data"); d = {i["id"]: i for i in items}
import urllib.parse
for iid in ["potato-deshi", "tomato", "rui-fish", "banana-sagor", "red-lentil-coarse", "cauliflower", "duck-egg"]:
    it = d[iid]
    for q in [" ".join(c.base_terms(it)), next(w for w in it["k"].split() if "=" not in w)]:
        t = c.get("https://www.shwapno.com/search?q=" + urllib.parse.quote(q))
        raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
        names = re.findall(r'\{"product":\{"name":"((?:[^"\\]|\\.)*)","sku"', raw)
        rep.write("%s q=%r n=%d\n" % (iid, q, len(names)))
        for n in names[:25]:
            rep.write("   %s | match=%s up=%s\n" % (n, c.matches(it, n), c.unit_price(it, n, 100.0)))
    rep.write("RESULT %s %s\n" % (iid, json.dumps(c.shwapno([it]), ensure_ascii=False)[:600]))
rep.close()
print(open("out/report.txt").read())
