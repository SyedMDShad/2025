"""Collects every place of Bangladesh and makes the inputs of the map file.

prepare.py <osm.pbf> <work dir> [overture.parquet] [geonames BD.txt] [unions.geojson]
Writes into the work dir:
  rows.tsv    one place per line, for build_places.py
  areas.json  districts, upazilas and unions with their outlines
"""
import json
import math
import os
import re
import subprocess
import sys
import unicodedata

import osmium

from kinds import NUM, OVERTURE, PLACE, osm_kind, weight
from textkey import key, norm

BANGLA = re.compile("[\u0980-\u09ff]")
LATIN = re.compile("[A-Za-z]")
FIELDS = ("name", "en", "kind", "lat", "lon", "weight", "phone", "web", "hours", "address", "source")
HW_SKIP = ("street_lamp", "crossing", "traffic_signals", "turning_circle", "give_way", "stop", "traffic_mirror",
           "milestone", "speed_camera", "passing_place", "construction", "proposed", "platform", "corridor", "elevator")


def clean(s):
    s = unicodedata.normalize("NFKC", s or "")
    s = "".join(c for c in s if unicodedata.category(c)[0] in "LMNP" or c in " +&\u200c\u200d")
    return re.sub(r"\s+", " ", s).strip(" -–|,./\\_*~")


def two_names(g):
    """(Bangla or local name, English name or '')"""
    name, en, bn = clean(g("name")), clean(g("name:en")), clean(g("name:bn"))
    if not en and name and LATIN.search(name) and not BANGLA.search(name):
        en = name
    if not bn and name and BANGLA.search(name):
        bn = name
    # "ঢাকা Dhaka" or "Dhaka (ঢাকা)" in one field
    if name and BANGLA.search(name) and LATIN.search(name) and not (g("name:en") and g("name:bn")):
        b = clean(" ".join(w for w in re.split(r"[\s()/|]+", name) if BANGLA.search(w)))
        e = clean(" ".join(w for w in re.split(r"[\s()/|]+", name) if LATIN.search(w)))
        if len(b) > 2 and len(e) > 2:
            bn, en = clean(g("name:bn")) or b, clean(g("name:en")) or e
    local = bn or name or en
    return local, "" if en == local else en


def metres(a, b, c, d):
    x = math.radians(d - b) * math.cos(math.radians((a + c) / 2))
    return 6371000 * math.hypot(x, math.radians(c - a))


class Collect(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.rows = []
        self.mid = {}
        self.roads = {}

    def put(self, tags, lat, lon, node):
        g = tags.get
        local, en = two_names(g)
        pl = PLACE.get(g("place") or "")
        kind = pl if pl and local else osm_kind(g, node)
        if kind is None and local:
            if g("waterway") in ("river", "canal"):
                kind = "river"
            elif g("natural") == "water":
                kind = "river" if g("water") == "river" else "lake"
            elif g("bridge") or g("man_made") == "bridge":
                kind = "bridge"
            elif g("building"):
                kind = "building"
            elif g("landuse") in ("residential", "commercial", "retail"):
                kind = "area"
            elif g("place"):
                kind = "locality"
            elif g("boundary") or g("highway") or g("route") or g("type") == "route" or g("railway") or g("power") or g("barrier"):
                return
            else:
                kind = "place"
        house = clean(g("addr:housenumber"))
        street = clean(g("addr:street"))
        address = ", ".join(x for x in (
            ("House " + house) if house else "", street, clean(g("addr:block")) and "Block " + clean(g("addr:block")),
            clean(g("addr:suburb") or g("addr:neighbourhood") or g("addr:place")), clean(g("addr:city"))) if x)
        if kind is None and house and street:
            kind, local = "address", address
        if kind is None:
            return
        if not local and weight(kind) < 14 and kind != "toilet":
            return
        w = weight(kind)
        if g("wikidata") or g("wikipedia"):
            w += 10
        if kind == "city" and (g("capital") or g("name:en") == "Dhaka"):
            w += 12
        self.rows.append((local, en, kind, lat, lon, min(w, 120), clean(g("phone") or g("contact:phone")),
                          (g("website") or g("contact:website") or "").strip(), clean(g("opening_hours")), address, "osm"))

    def node(self, n):
        if n.tags and n.location.valid():
            if n.tags.get("highway") in HW_SKIP and "name" not in n.tags:
                return
            self.put(n.tags, n.location.lat, n.location.lon, True)

    def way(self, w):
        la = [(x.location.lat, x.location.lon) for x in w.nodes if x.location.valid()]
        if not la:
            return
        t = w.tags
        closed = len(la) > 3 and la[0] == la[-1]
        if closed:
            lat = (min(p[0] for p in la) + max(p[0] for p in la)) / 2
            lon = (min(p[1] for p in la) + max(p[1] for p in la)) / 2
        else:
            lat, lon = la[len(la) // 2]
        self.mid[w.id] = (lat, lon, len(la))
        if not t:
            return
        if "highway" in t:
            if t.get("highway") in HW_SKIP:
                return
            local, en = two_names(t.get)
            ref = clean(t.get("ref"))
            if not local and ref:
                local = ref
            if local:
                near = self.roads.setdefault(norm(local), [])
                if all(metres(lat, lon, a, b) > 700 for a, b in near):
                    near.append((lat, lon))
                    wt = {"trunk": 48, "primary": 46, "motorway": 50, "secondary": 44}.get(t.get("highway"), 38)
                    self.rows.append((local, en, "road", lat, lon, wt, "", "", "", ref, "osm"))
            return
        self.put(t, lat, lon, False)

    def relation(self, r):
        if not r.tags or r.tags.get("type") not in ("multipolygon", "site", "waterway"):
            return
        ms = [self.mid[m.ref] for m in r.members if m.type == "w" and m.ref in self.mid and m.role != "inner"]
        if ms:
            lat, lon, _ = max(ms, key=lambda m: m[2])
            self.put(r.tags, lat, lon, False)


class Near:
    """Finds a place of the same name close by, to leave out what is there already."""

    def __init__(self):
        self.g = {}

    @staticmethod
    def words(r):
        w = set()
        for s in (r[0], r[1]):
            w.update(key(x) for x in norm(s).split())
        return w - {"", "a", "ltd", "lmtd", "dk", "bnglds"}

    def cell(self, lat, lon):
        return int(lat / 0.003), int(lon / 0.003)

    def add(self, r):
        self.g.setdefault(self.cell(r[3], r[4]), []).append((r, self.words(r)))

    def has(self, r, far=250):
        w = self.words(r)
        y, x = self.cell(r[3], r[4])
        for i in (y - 1, y, y + 1):
            for j in (x - 1, x, x + 1):
                for o, ow in self.g.get((i, j), ()):
                    d = metres(r[3], r[4], o[3], o[4])
                    if d > far:
                        continue
                    both = len(w & ow)
                    if both and both >= 0.6 * min(len(w), len(ow)) and (o[2] == r[2] or both >= 2 or d < 60):
                        return True
        return False


def overture(path, inside, near):
    import pyarrow.parquet as pq
    from collections import Counter
    t = pq.read_table(path, columns=["names", "confidence", "addresses", "bbox", "basic_category", "phones", "websites", "operating_status"]).to_pylist()
    at = Counter((round(r["bbox"]["xmin"], 5), round(r["bbox"]["ymin"], 5)) for r in t)
    out, why = [], Counter()
    t.sort(key=lambda r: -(r["confidence"] or 0))
    for r in t:
        lon, lat = r["bbox"]["xmin"], r["bbox"]["ymin"]
        a = (r["addresses"] or [{}])[0] or {}
        if a.get("country") not in ("BD", None) or not inside(lat, lon):
            why["outside"] += 1
            continue
        # Many listings put on one exact spot are guesses at a town's middle, not real positions.
        if at[(round(lon, 5), round(lat, 5))] >= 3:
            why["position not real"] += 1
            continue
        kind = OVERTURE.get(r["basic_category"] or "")
        if kind is None or (r["confidence"] or 0) < 0.4 or "closed" in (r["operating_status"] or ""):
            why["kind or trust"] += 1
            continue
        raw = r["names"]["primary"]
        local, en = two_names(lambda k: raw if k == "name" else None)
        low = (local + " " + en).lower()
        if len(local) < 3 or len(local) > 70 or re.search(r"\b(online|fan club|fans|page|official page|group|\.com|vlog|gaming|matrimon)", low):
            why["name"] += 1
            continue
        if re.search("madras|madrash|মাদ্রাসা|মাদরাসা", low):
            kind = "madrasa"
        elif re.search("masjid|mosjid|mosque|মসজিদ", low):
            kind = "mosque"
        elif kind == "place" or kind in ("river", "lake", "bridge", "train", "airport", "bus_stop", "building"):
            why["kind or trust"] += 1
            continue
        row = (local, en, kind, lat, lon, max(weight(kind) - 10, 8), ((r["phones"] or [""])[0] or ""),
               ((r["websites"] or [""])[0] or ""), "", clean(a.get("freeform"))[:90], "overture")
        if near.has(row):
            why["known already"] += 1
            continue
        near.add(row)
        out.append(row)
    print("overture", len(out), dict(why), flush=True)
    return out


def geonames(path, inside, near):
    """Village names that OpenStreetMap lacks. GeoNames (CC BY 4.0)."""
    out = []
    kinds = {"PPL": "village", "PPLX": "area", "PPLL": "village", "PPLF": "village", "PPLA": "town", "PPLA2": "town",
             "PPLA3": "town", "PPLA4": "town"}
    for line in open(path, encoding="utf-8"):
        f = line.rstrip("\n").split("\t")
        if f[7] not in kinds:
            continue
        lat, lon = float(f[4]), float(f[5])
        if not inside(lat, lon):
            continue
        en = clean(f[2] or f[1])
        bn = next((clean(a) for a in f[3].split(",") if BANGLA.search(a)), "")
        k = kinds[f[7]]
        row = (bn or en, en if bn else "", k, lat, lon, weight(k) - 8, "", "", "", "", "geonames")
        if near.has(row, 1500 if k != "area" else 600):
            continue
        near.add(row)
        out.append(row)
    print("geonames", len(out), flush=True)
    return out


# The airports that passenger planes fly to. All others are old or military airfields.
FLIGHTS = {"DAC": (23.8433, 90.3978), "CGP": (22.2496, 91.8133), "ZYL": (24.9632, 91.8668), "CXB": (21.4522, 91.9639),
           "JSR": (23.1838, 89.1608), "RJH": (24.4372, 88.6165), "SPD": (25.7592, 88.9089), "BZL": (22.8010, 90.3012)}


def airports(rows):
    """One entry for each airport with flights. The rest become airfields, and terminals plain buildings."""
    out, best = [], {}
    for r in rows:
        if r[2] != "airport":
            out.append(r)
            continue
        code = next((c for c, (a, b) in FLIGHTS.items() if metres(r[3], r[4], a, b) < 4500), None)
        text = (r[0] + " " + r[1]).lower()
        name = re.search("airport|বিমানবন্দর", text)
        if code and name and not re.search("cargo|terminal|academy|টার্মিনাল", text):
            old = best.get(code)
            # The entry with both names, and the longest one, is the airport itself
            if old is None or (bool(r[1]), len(r[0])) > (bool(old[1]), len(old[0])):
                best[code] = r
        elif re.search("airport|বিমানবন্দর|air ?field|air ?strip|stol", text):
            out.append(r[:2] + ("airfield", r[3], r[4], 30) + r[6:])
        elif r[0]:
            out.append(r[:2] + ("building", r[3], r[4], 24) + r[6:])
    print("airports", {c: b[1] or b[0] for c, b in best.items()}, flush=True)
    return out + list(best.values())


def main():
    pbf, work = sys.argv[1], sys.argv[2]
    ov, gn, un = (sys.argv[3:] + ["", "", ""])[:3]
    os.makedirs(work, exist_ok=True)
    from shapely.geometry import Point, shape
    from shapely.prepared import prep
    from shapely.strtree import STRtree

    # ---- borders
    adm = f"{work}/adm.osm.pbf"
    subprocess.run(["osmium", "tags-filter", pbf, "r/boundary=administrative", "-o", adm, "--overwrite", "--no-progress"], check=True)
    subprocess.run(["osmium", "export", adm, "--geometry-types=polygon", "-f", "geojsonseq", "-x", "print_record_separator=false",
                    "-o", f"{work}/adm.json", "--overwrite", "--no-progress"], check=True)
    areas, country = [], None
    for line in open(f"{work}/adm.json", encoding="utf-8"):
        if len(line) < 5:
            continue
        d = json.loads(line)
        p = d["properties"]
        lv = p.get("admin_level")
        if p.get("boundary") != "administrative" or not p.get("name") and lv != "2":
            continue
        gm = shape(d["geometry"])
        if lv == "2" and "Bangladesh" in (p.get("name:en", ""), p.get("int_name", "")) or p.get("name") == "বাংলাদেশ":
            country = gm if country is None or gm.area > country.area else country
        if lv in ("5", "6", "8"):
            local, en = two_names(p.get)
            for a in (" Subdistrict", " District", " Upazila", " Union", " Municipality", " Thana"):
                en = en.replace(a, "")
            for a in (" উপজেলা", " জেলা", " ইউনিয়ন", " ইউনিয়ন", " থানা"):
                local = local.replace(unicodedata.normalize("NFKC", a), "").strip()
            areas.append((int(lv), local, en, gm.simplify(0.0005)))
    if un:
        for f in json.load(open(un))["features"]:
            areas.append((9, clean(f["properties"]["shapeName"]), "", shape(f["geometry"]).simplify(0.0005)))
    if country is None:
        from shapely.ops import unary_union
        country = unary_union([a[3] for a in areas if a[0] == 5])
        print("country border from its districts", flush=True)
    dhk = prep(country.buffer(0.002))

    def inside(lat, lon):
        return dhk.contains(Point(lon, lat))

    # ---- OpenStreetMap
    named = f"{work}/named.osm.pbf"
    subprocess.run(["osmium", "tags-filter", pbf, "nwr/name", "nwr/name:en", "nwr/name:bn", "nwr/amenity", "nwr/shop", "nwr/office",
                    "nwr/tourism", "nwr/healthcare", "nwr/leisure", "nwr/historic", "nwr/place", "nwr/addr:housenumber",
                    "nwr/railway=station,halt", "nwr/highway=bus_stop", "nwr/aeroway", "nwr/craft", "w/highway",
                    "-o", named, "--overwrite", "--no-progress"], check=True)
    c = Collect()
    c.apply_file(named, locations=True, idx="flex_mem")
    near, rows, seen = Near(), [], set()
    c.rows.sort(key=lambda r: (-r[5], r[2]))
    for r in c.rows:
        if not inside(r[3], r[4]):
            continue
        k = (norm(r[0]), r[2], int(r[3] / 0.002), int(r[4] / 0.002)) if r[0] else (r[2], round(r[3], 4), round(r[4], 4))
        if k in seen:
            continue
        seen.add(k)
        if r[2] not in ("road", "river"):
            near.add(r)
        rows.append(r)
    print("osm", len(rows), flush=True)
    if gn:
        rows += geonames(gn, inside, near)
    if ov:
        rows += overture(ov, inside, near)

    rows = airports(rows)

    # ---- unions as places to search for
    if un:
        n = 0
        for lv, local, en, gm in areas:
            if lv == 9 and len(local) > 2:
                p = gm.representative_point()
                rows.append((local + " Union", "", "area", p.y, p.x, 50, "", "", "", "", "geoboundaries"))
                n += 1
        print("unions", n, flush=True)

    # ---- which union, upazila and district each place is in
    trees = {}
    for lv in (5, 6, 8, 9):
        ids = [i for i, a in enumerate(areas) if a[0] == lv]
        if ids:
            trees[lv] = (STRtree([areas[i][3] for i in ids]), ids)
    import numpy as np
    pts = np.array([Point(r[4], r[3]) for r in rows], dtype=object)
    cols = {}
    for lv, (tree, ids) in trees.items():
        col = [-1] * len(rows)
        a, b = tree.query(pts, predicate="within")
        for i, j in zip(a.tolist(), b.tolist()):
            col[i] = ids[j]
        cols[lv] = col
    with open(f"{work}/rows.tsv", "w", encoding="utf-8") as f:
        f.write("\t".join(FIELDS + ("union", "upazila", "district")) + "\n")
        for i, r in enumerate(rows):
            u = cols[8][i] if 8 in cols else -1
            if u < 0 and 9 in cols:
                u = cols[9][i]
            f.write("\t".join([r[0], r[1], str(NUM[r[2]]), "%.6f" % r[3], "%.6f" % r[4], str(r[5])] +
                              [x.replace("\t", " ") for x in r[6:11]] + [str(u), str(cols[6][i]), str(cols[5][i])]) + "\n")
    json.dump([(a[0], a[1], a[2]) for a in areas], open(f"{work}/areas.json", "w"), ensure_ascii=False)

    from collections import Counter
    print(Counter(r[2] for r in rows).most_common(), flush=True)
    print("rows", len(rows), flush=True)


if __name__ == "__main__":
    main()
