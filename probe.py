import sys, os, json, re, subprocess, urllib.parse, time
subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", "bazar-dev", "https://github.com/SyedMDShad/2025", "/tmp/app"], check=True)
sys.path.insert(0, "/tmp/app/syed-bazar/tools")
import collect as c
from make_items import load
_, items = load("/tmp/app/syed-bazar/data"); d = {i["id"]: i for i in items}
os.makedirs("out", exist_ok=True); rep = open("out/report.txt", "w")
Q = {
 "masur": ["masur dal", "lentil", "musur"], "chana": ["chola dal", "chana dal", "boot dal"], "soy": ["soybean oil 5", "soyabean oil 2"], "palm": ["palm oil"],
 "sonali": ["sonali", "deshi chicken", "layer chicken", "duck meat", "goat", "khashi", "beef boneless", "mutton"],
 "egg": ["egg white", "deshi egg", "duck egg", "hasher dim"],
 "fish": ["rui", "katla", "tilapia", "pangas", "hilsa", "ilish", "golda", "bagda", "koi", "shing", "pabda", "telapia", "prawn", "shrimp"],
 "veg": ["begun", "brinjal", "potol", "korola", "dherosh", "shim", "borboti", "kacha kola", "pepe", "mishti alu", "capsicum", "motorshuti", "beet", "lebu", "dhonia pata", "pudina", "lau shak", "pui shak", "data shak", "kolmi"],
 "fruit": ["malta", "papaya", "nashpati", "mango", "khejur", "dates", "kul", "dragon", "anar"],
}
for grp, qs in Q.items():
    for q in qs:
        try:
            t = c.get("https://www.shwapno.com/search?q=" + urllib.parse.quote(q))
        except Exception as e:
            rep.write("ERR %s %r\n" % (q, e)); continue
        raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
        out = []
        for m in re.finditer(r'\{"product":\{"name":"((?:[^"\\]|\\.)*)","sku":"(\d+)"', raw):
            seg = raw[m.end():m.end() + 4000].split('{"product":')[0]
            un = re.search(r'"unit":"([^"]*)"', seg); pv = re.search(r'"priceValue":([\d.]+)', seg)
            out.append("%s|%s|%s" % (json.loads('"' + m.group(1) + '"'), un.group(1) if un else "", pv.group(1) if pv else ""))
        q0 = q.split()[0].lower()
        keep = [o for o in out if q0[:4] in o.lower()][:8]
        rep.write("## %s (%d): %s\n" % (q, len(out), " ;; ".join(keep)))
        time.sleep(0.6)
rep.close()
