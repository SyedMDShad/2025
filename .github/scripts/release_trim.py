"""Keeps the APK releases of SyedMDShad/2025 tidy.

For every app (releases grouped by tag without its build number, e.g. "seba-build-"):
  - keeps only the newest KEEP builds and deletes the older ones (release and its tag),
  - names the kept ones "<App> <version> · <date>", e.g. "SyedPlus 10.2 · 19 Dec 2026".
Never touches drafts (signing keys and secrets live there), pre-releases (map data),
or any release without an .apk file. Tags are never renamed: SYED Store and the apps find builds by tag.
Set DRY=1 to only print what would happen.
"""
import base64, datetime, json, os, re, subprocess, sys

REPO = os.environ.get("REPO", "SyedMDShad/2025")
KEEP = int(os.environ.get("KEEP", "2"))
DRY = os.environ.get("DRY") == "1"
BD = datetime.timezone(datetime.timedelta(hours=6))  # Bangladesh time, for the date in the title

# Apps taken off completely: every APK release of these goes (their key drafts stay).
REMOVED = {"applock-build-"}
# Names for apps that are not in the store catalog.
NAMES = {
    "nesco-build-": "NESCO Balance", "v1.0.": "NetPulse", "apps-v1.0.": "Shad Apps",
    "tools-v1.0.": "System Tools", "crypto-v1.0.": "My Crypto",
    "hotspot-relay-build-": "SYED Hotspot", "photosearch-v1.0.": "SYED Gallery",
}
# These apps call build N version "1.N"; the rest use "1.0.N".
SHORT_VERSION = {"nesco-build-", "hotspot-relay-build-"}
SECRET_FILES = re.compile(r"\.(jks|keystore|p12|pem|key)$|pass\.txt$|secret", re.I)


def gh(*args, data=None):
    cmd = ["gh", "api"] + list(args)
    out = subprocess.run(cmd, input=data, capture_output=True, text=True)
    if out.returncode != 0:
        raise RuntimeError("gh api %s: %s" % (" ".join(args), out.stderr.strip()))
    return out.stdout


def all_releases():
    rels = []
    for page in range(1, 30):
        batch = json.loads(gh("repos/%s/releases?per_page=100&page=%d" % (REPO, page)))
        rels += batch
        if len(batch) < 100:
            return rels
    return rels


def catalog_names():
    try:
        raw = json.loads(gh("repos/%s/contents/syed-store/app/src/main/assets/catalog.json?ref=store" % REPO))
        cat = json.loads(base64.b64decode(raw["content"]))
        return {a["tag"]: a["name"] for a in cat.get("apps", []) if a.get("name") and a.get("name") != "Removed"}
    except Exception as e:  # names then come from NAMES or the old title
        print("catalog not read:", e, file=sys.stderr)
        return {}


def is_apk_release(r):
    if r.get("draft") or r.get("prerelease"):
        return False
    files = [a["name"] for a in r.get("assets", [])]
    if any(SECRET_FILES.search(f) for f in files) or "key" in (r.get("name") or "").lower().split("-"):
        return False
    return any(f.lower().endswith(".apk") for f in files)


def version(key, n, old_title):
    # a short name given by the app itself (Gallery 1.1, then 1.2 ... 1.9, 2.0) stays; the tag still counts the builds
    m = re.search(r"(?<![\d.])(\d+\.\d+)(?![\d.])", old_title or "")
    if m:
        return m.group(1)
    if re.search(r"v\d+(\.\d+)*\.$", key):          # tags like photosearch-v1.0.8
        return re.search(r"(\d+(?:\.\d+)*\.)$", key).group(1) + str(n)
    m = re.search(r"\b(\d+\.\d+(?:\.\d+)*)\b", old_title or "")
    if m:                                            # title already holds the version (SyedPlus 10.2)
        return m.group(1)
    return ("1.%d" if key in SHORT_VERSION else "1.0.%d") % n


def app_name(key, old_title, cat):
    if key in cat:
        return cat[key]
    if key in NAMES:
        return NAMES[key]
    t = re.sub(r"\s*(APK)?\s*[\d.]+(\s*·.*)?$", "", old_title or "").strip()
    return t or key.rstrip("-")


def main():
    rels = all_releases()
    cat = catalog_names()
    groups = {}
    for r in rels:
        if not is_apk_release(r):
            continue
        m = re.match(r"^(.*?)(\d+)$", r["tag_name"])
        if m:
            groups.setdefault(m.group(1), []).append((int(m.group(2)), r))
    deleted, renamed = 0, 0
    for key, items in sorted(groups.items()):
        items.sort(key=lambda x: x[0], reverse=True)
        keep = 0 if key in REMOVED else KEEP
        for n, r in items[keep:]:
            print("delete", r["tag_name"], "|", r["name"])
            deleted += 1
            if not DRY:
                gh("-X", "DELETE", "repos/%s/releases/%d" % (REPO, r["id"]))
                try:
                    gh("-X", "DELETE", "repos/%s/git/refs/tags/%s" % (REPO, r["tag_name"]))
                except RuntimeError as e:
                    print("  tag kept:", e, file=sys.stderr)
        for n, r in items[:keep]:
            when = datetime.datetime.fromisoformat((r.get("published_at") or r["created_at"]).replace("Z", "+00:00"))
            d = when.astimezone(BD)
            title = "%s %s · %d %s" % (app_name(key, r["name"], cat), version(key, n, r["name"]), d.day, d.strftime("%b %Y"))
            if title != r["name"]:
                print("rename", r["tag_name"], "|", r["name"], "->", title)
                renamed += 1
                if not DRY:
                    gh("-X", "PATCH", "repos/%s/releases/%d" % (REPO, r["id"]), "-f", "name=" + title)
    print("releases: %d before, %d deleted, %d renamed" % (len(rels), deleted, renamed))
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            f.write("deleted=%d\n" % deleted)


if __name__ == "__main__":
    main()
