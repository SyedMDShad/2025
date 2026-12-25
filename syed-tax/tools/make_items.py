"""Builds items.json (the app's item list) from data/items*.txt. Used by the app build and the price collector."""
import json, re, sys, glob, os

UNITS = {"kg", "L", "pc", "hali", "dozen", "pack", "bundle", "set"}

def slug(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")

def load(data_dir):
    cats, items, ids = [], [], set()
    cur = None
    for path in sorted(glob.glob(os.path.join(data_dir, "items*.txt"))):
        for n, line in enumerate(open(path, encoding="utf-8"), 1):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = [p.strip() for p in line.split("|")]
            if line.startswith("@"):
                cur = parts[0][1:].strip()
                if not any(c["id"] == cur for c in cats):  # a later file may add more items to an existing category
                    cats.append({"id": cur, "bn": parts[1], "en": parts[2]})
                continue
            if len(parts) != 4:
                sys.exit("%s:%d needs 4 parts: %s" % (path, n, line))
            bn, en, unit, kw = parts
            if unit not in UNITS:
                sys.exit("%s:%d bad unit %s" % (path, n, unit))
            i = slug(en)
            if i in ids:
                sys.exit("%s:%d duplicate id %s" % (path, n, i))
            ids.add(i)
            items.append({"id": i, "c": cur, "bn": bn, "en": en, "u": unit, "k": kw})
    return cats, items

if __name__ == "__main__":
    cats, items = load(sys.argv[1])
    for it in items:  # shop-search hints (q=, x=) are for the price collector only
        it["k"] = " ".join(w for w in it["k"].split() if "=" not in w)
    json.dump({"version": 1, "categories": cats, "items": items}, open(sys.argv[2], "w", encoding="utf-8"),
              ensure_ascii=False, separators=(",", ":"))
    print(len(cats), "categories,", len(items), "items")
