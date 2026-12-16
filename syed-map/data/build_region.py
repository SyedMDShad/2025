"""Builds the offline routing graph and the place index for one SYED Map region.

Usage: python3 build_region.py region.osm.pbf out_prefix minLat minLon maxLat maxLon [--major]
Writes out_prefix.graph (binary, little-endian) and out_prefix.places (UTF-8 TSV).
--major keeps only big roads (tertiary and above), for the whole-country pack.
"""
import math
import struct
import sys

import osmium

CLASSES = ["motorway", "motorway_link", "trunk", "trunk_link", "primary", "primary_link",
           "secondary", "secondary_link", "tertiary", "tertiary_link", "unclassified",
           "residential", "living_street", "service", "road", "track", "pedestrian",
           "footway", "path", "cycleway", "steps", "bridleway"]
CLS = {c: i for i, c in enumerate(CLASSES)}
CAR, BIKE, FOOT = 1, 2, 4
NO = ("no", "private")


def modes_for(cls, tags):
    car = cls <= 15
    bike = cls not in (0, 1, 20)
    foot = cls not in (0, 1)
    acc = tags.get("access")
    if acc in NO:
        car = bike = foot = False
    if tags.get("motor_vehicle") in NO or tags.get("motorcar") in NO or tags.get("vehicle") in NO:
        car = False
    if tags.get("vehicle") in NO or tags.get("bicycle") in NO:
        bike = False
    if tags.get("foot") in NO:
        foot = False
    if tags.get("bicycle") in ("yes", "designated", "permissive"):
        bike = cls not in (0, 1)
    if tags.get("foot") in ("yes", "designated", "permissive"):
        foot = True
    if tags.get("motor_vehicle") in ("yes", "designated") or tags.get("motorcar") in ("yes", "designated"):
        car = cls <= 16
    return (CAR if car else 0) | (BIKE if bike else 0) | (FOOT if foot else 0)


def hav(lat1, lon1, lat2, lon2):
    r = 6371008.8
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = p2 - p1, math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(min(1.0, math.sqrt(a)))


# ------------------------------------------------------------------ places
def place_type(t):
    g = t.get
    pl = g("place")
    if pl:
        return {"city": "City", "town": "Town", "village": "Village", "hamlet": "Village",
                "suburb": "Area", "neighbourhood": "Area", "quarter": "Area", "locality": "Place",
                "isolated_dwelling": "Place", "island": "Island", "state": "Division",
                "district": "District", "county": "Upazila", "municipality": "Town"}.get(pl, "Place")
    am = g("amenity")
    if am:
        if am == "place_of_worship":
            rel = g("religion")
            return {"muslim": "Mosque", "hindu": "Temple", "buddhist": "Temple",
                    "christian": "Church"}.get(rel, "Place of worship")
        return {"school": "School", "college": "College", "university": "University",
                "kindergarten": "School", "hospital": "Hospital", "clinic": "Clinic",
                "doctors": "Doctor", "pharmacy": "Pharmacy", "bank": "Bank", "atm": "ATM",
                "restaurant": "Restaurant", "fast_food": "Restaurant", "cafe": "Cafe",
                "fuel": "Fuel station", "police": "Police", "post_office": "Post office",
                "bus_station": "Bus station", "marketplace": "Market", "townhall": "Office",
                "fire_station": "Fire station", "parking": "Parking", "toilets": "Toilet",
                "community_centre": "Community centre", "library": "Library",
                "cinema": "Cinema", "dentist": "Dentist", "courthouse": "Court",
                "madrasa": "Madrasa", "prep_school": "School"}.get(am, am.replace("_", " ").capitalize())
    if g("shop"):
        s = g("shop")
        return {"supermarket": "Supermarket", "mall": "Shopping mall", "convenience": "Shop",
                "clothes": "Clothes shop", "mobile_phone": "Mobile shop", "electronics": "Electronics",
                "bakery": "Bakery", "hardware": "Hardware"}.get(s, "Shop")
    if g("healthcare"):
        return "Health"
    if g("tourism"):
        return {"hotel": "Hotel", "guest_house": "Guest house", "attraction": "Attraction",
                "museum": "Museum", "viewpoint": "Viewpoint", "resort": "Resort"}.get(g("tourism"), "Tourism")
    if g("railway") in ("station", "halt"):
        return "Railway station"
    if g("aeroway") in ("aerodrome", "terminal"):
        return "Airport"
    if g("amenity") is None and g("public_transport") in ("station", "stop_position", "platform"):
        return "Bus stop" if g("bus") == "yes" or g("highway") == "bus_stop" else "Station"
    if g("highway") == "bus_stop":
        return "Bus stop"
    if g("leisure"):
        return {"park": "Park", "stadium": "Stadium", "playground": "Playground",
                "sports_centre": "Sports centre", "pitch": "Playground"}.get(g("leisure"), "Leisure")
    if g("office"):
        return "Office"
    if g("historic"):
        return "Historic"
    if g("bridge") and g("name"):
        return "Bridge"
    if g("waterway") in ("river", "canal"):
        return "River"
    if g("building"):
        return "Building"
    if g("landuse") in ("residential",) and g("name"):
        return "Area"
    return None


def clean(s):
    return (s or "").replace("\t", " ").replace("\n", " ").replace("\r", " ").strip()


class Builder(osmium.SimpleHandler):
    def __init__(self, major):
        super().__init__()
        self.major = major
        self.ways = []  # (cls, fwdModes, bwdModes, name, [(id, lat, lon)])
        self.use = {}
        self.places = []
        self.road_names = {}

    def add_place(self, tags, lat, lon):
        name = clean(tags.get("name"))
        en = clean(tags.get("name:en"))
        if not name and en:
            name = en
        if not name:
            return
        t = place_type(tags)
        if t is None:
            return
        if en == name:
            en = ""
        self.places.append((name, en, t, lat, lon))

    def node(self, n):
        if not n.tags or "name" not in n.tags and "name:en" not in n.tags:
            return
        if not n.location.valid():
            return
        self.add_place(n.tags, n.location.lat, n.location.lon)

    def way(self, w):
        tags = w.tags
        hw = tags.get("highway")
        pts = []
        for nd in w.nodes:
            if nd.location.valid():
                pts.append((nd.ref, nd.location.lat, nd.location.lon))
        if len(pts) < 2:
            return
        if hw in CLS:
            cls = CLS[hw]
            if self.major and cls > 9:
                pass
            elif tags.get("area") == "yes":
                pass
            else:
                m = modes_for(cls, tags)
                if m:
                    fwd, bwd = m, m
                    ow = tags.get("oneway")
                    vehicle_oneway = ow in ("yes", "1", "true") or tags.get("junction") in ("roundabout", "circular") \
                        or (cls in (0, 1) and ow != "no")
                    if ow == "-1":
                        fwd = m & FOOT
                        if tags.get("oneway:bicycle") == "no":
                            fwd |= m & BIKE
                    elif vehicle_oneway:
                        bwd = m & FOOT
                        if tags.get("oneway:bicycle") == "no" or tags.get("cycleway") in ("opposite", "opposite_lane"):
                            bwd |= m & BIKE
                    name = clean(tags.get("name:en") or tags.get("name") or tags.get("ref"))
                    if tags.get("name") and tags.get("name:en") and tags.get("name") != tags.get("name:en"):
                        name = clean(tags.get("name:en"))
                    self.ways.append((cls, fwd, bwd, name, pts))
                    for i, p in enumerate(pts):
                        k = p[0]
                        self.use[k] = self.use.get(k, 0) + (2 if i in (0, len(pts) - 1) else 1)
            # named roads go into search once per ~400 m stretch
            nm = clean(tags.get("name"))
            if nm and cls < 16:
                mid = pts[len(pts) // 2]
                lst = self.road_names.setdefault(nm, [])
                if all(hav(mid[1], mid[2], a, b) > 400 for a, b in lst):
                    lst.append((mid[1], mid[2]))
                    en = clean(tags.get("name:en"))
                    self.places.append((nm, "" if en == nm else en, "Road", mid[1], mid[2]))
            return
        if "name" in tags or "name:en" in tags:
            lat = sum(p[1] for p in pts) / len(pts)
            lon = sum(p[2] for p in pts) / len(pts)
            self.add_place(tags, lat, lon)


def main():
    pbf, out = sys.argv[1], sys.argv[2]
    bbox = [float(x) for x in sys.argv[3:7]]
    major = "--major" in sys.argv
    b = Builder(major)
    b.apply_file(pbf, locations=True, idx="flex_mem")
    print("ways", len(b.ways), "places", len(b.places), flush=True)

    # ---- junctions
    jid = {}
    nlat, nlon = [], []

    def junction(p):
        k = p[0]
        if k not in jid:
            jid[k] = len(nlat)
            nlat.append(round(p[1] * 1e6))
            nlon.append(round(p[2] * 1e6))
        return jid[k]

    ea, eb, ed, ec, em, en, eo, el = [], [], [], [], [], [], [], []
    glat, glon = [], []
    names = {}
    name_list = []

    def name_idx(s):
        if not s:
            return -1
        if s not in names:
            names[s] = len(name_list)
            name_list.append(s)
        return names[s]

    for cls, fwd, bwd, name, pts in b.ways:
        ni = name_idx(name)
        start = 0
        for i in range(1, len(pts)):
            last = i == len(pts) - 1
            if last or b.use.get(pts[i][0], 0) >= 2:
                seg = pts[start:i + 1]
                if seg[0][0] == seg[-1][0] and len(seg) <= 2:
                    start = i
                    continue
                a = junction(seg[0])
                z = junction(seg[-1])
                d = 0.0
                for j in range(1, len(seg)):
                    d += hav(seg[j - 1][1], seg[j - 1][2], seg[j][1], seg[j][2])
                ea.append(a); eb.append(z); ed.append(max(d, 0.1)); ec.append(cls)
                em.append(fwd | (bwd << 3)); en.append(ni); eo.append(len(glat)); el.append(len(seg) - 2)
                for p in seg[1:-1]:
                    glat.append(round(p[1] * 1e6)); glon.append(round(p[2] * 1e6))
                start = i
    N, E = len(nlat), len(ea)
    print("nodes", N, "edges", E, "shape points", len(glat), flush=True)

    # ---- adjacency (CSR)
    deg = [0] * (N + 1)
    for i in range(E):
        deg[ea[i]] += 1
        deg[eb[i]] += 1
    first = [0] * (N + 1)
    for i in range(N):
        first[i + 1] = first[i] + deg[i]
    pos = first[:]
    adj = [0] * (2 * E)
    for i in range(E):
        adj[pos[ea[i]]] = i * 2; pos[ea[i]] += 1
        adj[pos[eb[i]]] = i * 2 + 1; pos[eb[i]] += 1

    # ---- connected parts (any mode, both ways); the big ones are "main"
    comp = [-1] * N
    sizes = []
    for s in range(N):
        if comp[s] >= 0:
            continue
        cid = len(sizes)
        stack = [s]
        comp[s] = cid
        cnt = 0
        while stack:
            u = stack.pop()
            cnt += 1
            for k in range(first[u], first[u + 1]):
                e = adj[k] >> 1
                v = eb[e] if adj[k] & 1 == 0 else ea[e]
                if comp[v] < 0:
                    comp[v] = cid
                    stack.append(v)
        sizes.append(cnt)
    big = max(sizes) if sizes else 0
    main = bytes(1 if sizes[comp[i]] >= max(200, big * 0.02) else 0 for i in range(N))
    print("parts", len(sizes), "biggest", big, flush=True)

    with open(out + ".graph", "wb") as f:
        f.write(b"SMG1")
        f.write(struct.pack("<iiiii", 1, N, E, len(glat), len(name_list)))
        f.write(struct.pack("<iiii", *[round(v * 1e6) for v in bbox]))
        f.write(struct.pack("<%di" % N, *nlat))
        f.write(struct.pack("<%di" % N, *nlon))
        f.write(main)
        f.write(struct.pack("<%di" % E, *ea))
        f.write(struct.pack("<%di" % E, *eb))
        f.write(struct.pack("<%df" % E, *ed))
        f.write(bytes(ec))
        f.write(bytes(em))
        f.write(struct.pack("<%di" % E, *en))
        f.write(struct.pack("<%di" % E, *eo))
        f.write(struct.pack("<%di" % E, *el))
        f.write(struct.pack("<%di" % (N + 1), *first))
        f.write(struct.pack("<%di" % (2 * E), *adj))
        f.write(struct.pack("<%di" % len(glat), *glat))
        f.write(struct.pack("<%di" % len(glon), *glon))
        for s in name_list:
            bs = s.encode("utf-8")
            f.write(struct.pack("<i", len(bs)))
            f.write(bs)
        f.write(b"END1")

    # ---- places: drop duplicates (same name and type within 150 m)
    seen = {}
    rows = []
    for name, en_, t, lat, lon in b.places:
        if not (bbox[0] <= lat <= bbox[2] and bbox[1] <= lon <= bbox[3]):
            continue
        key = (name.lower(), t)
        lst = seen.setdefault(key, [])
        if any(hav(lat, lon, a, c) < 150 for a, c in lst):
            continue
        lst.append((lat, lon))
        rows.append("%s\t%s\t%s\t%.6f\t%.6f" % (name, en_, t, lat, lon))
    with open(out + ".places", "w", encoding="utf-8") as f:
        f.write("\n".join(rows))
        f.write("\n")
    print("places kept", len(rows), flush=True)


if __name__ == "__main__":
    main()
