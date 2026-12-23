#!/usr/bin/env python3
"""Icon files for SYED Store (see .github/workflows/store-icons.yml).

  plan   <work> <old>         pick the newest APK of each app, download the new ones, write facts
  finish <work> <old> <new>   put old and new icons, icons.json and facts.json together in <new>
"""
import glob, hashlib, json, os, re, shutil, subprocess, sys, time, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
CATALOG = os.path.join(HERE, "../app/src/main/assets/catalog.json")
INDEX = "https://raw.githubusercontent.com/SyedMDShad/2025/store-index/index.json"


def load(path, default):
    if not os.path.exists(path):
        return default
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def save(path, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=1, sort_keys=True)
        f.write("\n")


def get(url, path=None):
    for left in (3, 2, 1, 0):
        try:
            with urllib.request.urlopen(url, timeout=120) as r:
                if path is None:
                    return r.read()
                with open(path, "wb") as f:
                    shutil.copyfileobj(r, f)
                return None
        except OSError:
            if not left:
                raise
            time.sleep(5)


def catalog():
    cat = load(CATALOG, None)
    apps = [a for a in cat["apps"] if not a["pkg"].startswith("removed.")
            and re.fullmatch(r"[A-Za-z0-9_-]+", a["id"])]
    return apps, cat.get("ignore", [])


def newest(apps, ignore, releases):
    """Same rules as CatalogParser.group in Catalog.kt."""
    by_longest = sorted(apps, key=lambda a: -len(a["tag"]))
    best = {}
    for r in releases:
        tag = r.get("tag_name") or ""
        if r.get("draft") or r.get("prerelease") or any(tag.startswith(i) for i in ignore):
            continue
        for a in by_longest:
            if tag.startswith(a["tag"]) and re.fullmatch(r"[0-9]+", tag[len(a["tag"]):]):
                break
        else:
            continue
        build = int(tag[len(a["tag"]):])
        apks = [x for x in r.get("assets", []) if x["name"].lower().endswith(".apk")
                and x.get("state", "uploaded") == "uploaded"]
        if not apks:
            continue
        apk = next((x for x in apks if a["id"].lower() in x["name"].lower()), apks[0])
        if a["id"] not in best or build > best[a["id"]]["build"]:
            best[a["id"]] = {"build": build, "tag": tag, "url": apk["browser_download_url"]}
    return best


def build_tool(name):
    dirs = glob.glob(os.path.join(os.environ["ANDROID_HOME"], "build-tools", "*", name))
    return max(dirs, key=lambda p: [int(n) for n in re.findall(r"\d+", p.split(os.sep)[-2])])


def run(*cmd):
    return subprocess.run(cmd, capture_output=True, text=True, check=True).stdout


def facts(app, rel, apk):
    b = run(build_tool("aapt2"), "dump", "badging", apk)

    def find(rx):
        m = re.search(rx, b, re.M)
        return m.group(1) if m else ""

    certs = run(build_tool("apksigner"), "verify", "--print-certs", "--min-sdk-version", "24", apk)
    cert = re.search(r"certificate SHA-256 digest: ([0-9a-f]{64})", certs)
    return {
        "id": app["id"], "tag": rel["tag"], "build": rel["build"],
        "package": find(r"^package: name='([^']*)'"),
        "versionCode": int(find(r"^package: .*?versionCode='(\d+)'") or 0),
        "versionName": find(r"^package: .*?versionName='([^']*)'"),
        "minSdk": int(find(r"^(?:minSdkVersion|sdkVersion):'(\d+)'") or 0),
        "targetSdk": int(find(r"^targetSdkVersion:'(\d+)'") or 0),
        "cert": cert.group(1) if cert else "",
    }


def plan(work, old):
    os.makedirs(work + "/apks", exist_ok=True)
    os.makedirs(work + "/out", exist_ok=True)
    apps, ignore = catalog()
    best = newest(apps, ignore, json.loads(get(INDEX)))
    icons = load(old + "/icons.json", {"icons": {}})["icons"]
    known = load(old + "/facts.json", {})
    force = os.environ.get("FORCE") == "true"
    fresh, tags = {}, {}
    for a in apps:
        i, rel = a["id"], best.get(a["id"])
        if not rel:
            print("no release yet:", i)
            continue
        done = icons.get(i, {}).get("tag") == rel["tag"] and known.get(i, {}).get("tag") == rel["tag"]
        if done and not force:
            continue
        apk = f"{work}/apks/{i}.apk"
        try:
            get(rel["url"], apk)
        except OSError as e:
            print(f"::warning::{i}: download failed: {e}")
            if os.path.exists(apk):
                os.remove(apk)
            continue
        tags[i] = rel["tag"]
        try:
            f = fresh[i] = facts(a, rel, apk)
        except (subprocess.CalledProcessError, ValueError) as e:
            print(f"::warning::{i}: could not read APK facts: {e} {getattr(e, 'stderr', '')}")
            continue
        print(i, rel["tag"], f["versionName"])
        if f["versionCode"] != f["build"]:
            print(f"::warning::{i}: versionCode {f['versionCode']} but release {rel['tag']}")
        if f["package"] != a["pkg"]:
            print(f"::warning::{i}: package {f['package']} but catalog says {a['pkg']}")
    save(work + "/plan.json", {"tags": tags, "facts": fresh})
    print(len(tags), "apps to draw")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as o:
            o.write(f"todo={len(tags)}\n")


def finish(work, old, new):
    p = load(work + "/plan.json", None)
    ids = {a["id"] for a in catalog()[0]}
    icons = {i: v for i, v in load(old + "/icons.json", {"icons": {}})["icons"].items() if i in ids}
    known = {i: v for i, v in load(old + "/facts.json", {}).items() if i in ids}
    known.update(p["facts"])
    os.makedirs(new, exist_ok=True)
    for i in list(icons):
        if os.path.exists(f"{old}/{i}.webp"):
            shutil.copy(f"{old}/{i}.webp", new)
        else:
            del icons[i]
    for i, tag in p["tags"].items():
        src = f"{work}/out/{i}.webp"
        if not os.path.exists(src) or not os.path.getsize(src):
            print(f"::warning::{i}: icon not drawn, " + ("earlier one kept" if i in icons else "none yet"))
            continue
        with open(src, "rb") as f:
            h = hashlib.sha256(f.read()).hexdigest()[:10]
        shutil.copy(src, new)
        icons[i] = {"h": h, "tag": tag}
    if not icons:
        sys.exit("no icons at all, not publishing")
    save(new + "/icons.json", {"icons": icons})
    save(new + "/facts.json", known)
    print(len(icons), "icons; missing:", sorted(ids - set(icons)) or "none")


{"plan": plan, "finish": finish}[sys.argv[1]](*sys.argv[2:])
