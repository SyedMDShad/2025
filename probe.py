import sys, os, json, re, subprocess, urllib.parse
subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", "bazar", "https://github.com/SyedMDShad/2025", "/tmp/app"], check=True)
sys.path.insert(0, "/tmp/app/syed-bazar/tools")
import collect as c
os.makedirs("out", exist_ok=True); rep = open("out/report.txt", "w")
for q in ["tomato", "kola", "egg loose", "rui"]:
    t = c.get("https://www.shwapno.com/search?q=" + urllib.parse.quote(q))
    raw = "".join(json.loads('"' + m + '"') for m in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)', t))
    for key in ["Tomato Red (Local)", "Meher Shagor Kola", "Egg Loose", "Rui Fresh Local Cultured (1-1.499"]:
        i = raw.find('"name":"' + key)
        if i >= 0:
            rep.write("=== %s / %s\n%s\n\n" % (q, key, raw[max(0, i-300):i+2500]))
            break
rep.close()
