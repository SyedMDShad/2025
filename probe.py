import os, subprocess, json, shutil
subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", "bazar-dev", "https://github.com/SyedMDShad/2025", "/tmp/app"], check=True)
os.makedirs("out", exist_ok=True)
subprocess.run("curl -sfL https://raw.githubusercontent.com/SyedMDShad/2025/bazar-data/prices.json -o /tmp/old.json || echo '{}' > /tmp/old.json", shell=True)
r = subprocess.run(["python3", "/tmp/app/syed-bazar/tools/collect.py", "/tmp/app/syed-bazar/data", "/tmp/old.json", "out/prices.json"], capture_output=True, text=True)
open("out/run.txt", "w").write(r.stdout[-20000:] + "\n---\n" + r.stderr[-8000:])
if os.path.exists("out/prices.json.log.txt"): shutil.move("out/prices.json.log.txt", "out/log.txt")
