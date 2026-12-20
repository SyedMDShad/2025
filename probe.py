import sys, os, json, re, subprocess, urllib.parse
subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", "bazar", "https://github.com/SyedMDShad/2025", "/tmp/app"], check=True)
sys.path.insert(0, "/tmp/app/syed-bazar/tools")
import collect as c
from make_items import load
_, items = load("/tmp/app/syed-bazar/data"); d = {i["id"]: i for i in items}
os.makedirs("out", exist_ok=True); rep = open("out/report.txt", "w")
for q in ["egg", "dim"]:
    t = c.get("https://www.shwapno.com/search?q=" + q)
    raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
    for m in re.finditer(r'\{"product":\{"name":"((?:[^"\\]|\\.)*)","sku":"(\d+)"', raw):
        seg = raw[m.end():m.end() + 4000].split('{"product":')[0]
        un = re.search(r'"unit":"([^"]*)"', seg); pv = re.search(r'"priceValue":([\d.]+)', seg)
        if "egg" in m.group(1).lower(): rep.write("%s | %s | %s\n" % (m.group(1), un.group(1) if un else None, pv.group(1) if pv else None))
ids = ["chicken-egg-farm-brown", "chicken-egg-farm-white", "chicken-egg-deshi", "tomato", "brinjal-long", "pointed-gourd", "tilapia-fish", "milk-powder-full-cream", "coriander-leaves", "malta"]
rep.write(json.dumps(c.shwapno([d[i] for i in ids]), ensure_ascii=False, indent=0)[:6000])
rep.close()
