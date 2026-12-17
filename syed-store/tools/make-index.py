"""Writes index.json: every published release of the repo in the same shape the GitHub API gives,
trimmed, plus the build's commit message as whats_new. SYED Store reads it from raw.githubusercontent.com
when the GitHub API refuses the phone's network (60 checks an hour per network without a sign-in)."""
import json, os, re, sys, urllib.request

REPO = os.environ.get("REPO", "SyedMDShad/2025")
TOKEN = os.environ["GH_TOKEN"]

def get(path):
    req = urllib.request.Request("https://api.github.com/repos/%s/%s" % (REPO, path),
                                 headers={"Authorization": "Bearer " + TOKEN, "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)

rels = []
for page in range(1, 20):
    batch = get("releases?per_page=100&page=%d" % page)
    rels += batch
    if len(batch) < 100:
        break

out = []
for r in rels:
    if r.get("draft") or r.get("prerelease"):
        continue  # never list drafts: the signing keys live there
    assets = [{"name": a["name"], "size": a["size"], "state": a.get("state", "uploaded"),
               "browser_download_url": a["browser_download_url"]}
              for a in r.get("assets", []) if a["name"].lower().endswith(".apk")]
    if not assets:
        continue
    out.append({"tag_name": r["tag_name"], "draft": False, "prerelease": False,
                "published_at": r.get("published_at"), "body": (r.get("body") or "").strip(),
                "target_commitish": r.get("target_commitish", ""), "assets": assets})

# Commit text as "what's new" for the newest build of each app, when the release itself has no notes.
newest = {}
for r in out:
    m = re.match(r"^(.*?)(\d+)$", r["tag_name"])
    if not m:
        continue
    k, n = m.group(1), int(m.group(2))
    if k not in newest or n > newest[k][0]:
        newest[k] = (n, r)
for _, r in newest.values():
    if r["body"] or not r["target_commitish"]:
        continue
    try:
        msg = get("commits/" + r["target_commitish"])["commit"]["message"]
        lines = [l for l in msg.splitlines() if not l.lower().startswith(("co-authored-by", "signed-off-by"))]
        r["whats_new"] = "\n".join(lines).strip()
    except Exception as e:
        print("no commit text for", r["tag_name"], e, file=sys.stderr)

json.dump(out, open(sys.argv[1], "w"), separators=(",", ":"))
print("index:", len(out), "releases,", len(newest), "apps")
