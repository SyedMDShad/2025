"""Makes the lines and areas of the map file quick to build and to draw.

mapbase.py <base.osm.pbf> <land.gpkg> <out.osm.pbf>
Large areas (rivers, the Sundarbans, the sea) are cut into squares, borders of districts become lines of their own.
The output holds only the new objects; all relations of the base file are to be left out.
"""
import sqlite3
import sys

import osmium
from osmium.osm.mutable import Node, Relation, Way
from shapely import wkb
from shapely.geometry import Polygon, box

KEEP = ("natural", "water", "waterway", "landuse", "leisure", "amenity", "name", "name:en", "name:bn")
BOX = (88.0, 20.3, 92.75, 26.7)


class Out:
    def __init__(self, path):
        self.nodes, self.ways, self.rels = [], [], []
        self.nid = 200_000_000_000
        self.path = path

    def ring(self, coords, tags):
        ids = []
        for x, y in list(coords)[:-1]:
            self.nid += 1
            self.nodes.append((self.nid, x, y))
            ids.append(self.nid)
        ids.append(ids[0])
        self.nid += 1
        self.ways.append((self.nid, ids, tags))
        return self.nid

    def line(self, coords, tags):
        ids = []
        for x, y in coords:
            self.nid += 1
            self.nodes.append((self.nid, x, y))
            ids.append(self.nid)
        self.nid += 1
        self.ways.append((self.nid, ids, tags))

    def polygon(self, p, tags):
        if p.is_empty or p.area < 1e-10:
            return
        holes = [h for h in p.interiors if Polygon(h).area > 2e-9]
        if not holes:
            self.ring(p.exterior.coords, tags)
            return
        outer = self.ring(p.exterior.coords, {})
        inner = [self.ring(h.coords, {}) for h in holes]
        self.nid += 1
        self.rels.append((self.nid, [("w", outer, "outer")] + [("w", i, "inner") for i in inner], {**tags, "type": "multipolygon"}))

    def cut(self, g, tags):
        """Adds an area; a large one square by square."""
        n = sum(len(p.exterior.coords) + sum(len(h.coords) for h in p.interiors) for p in parts(g))
        if n < 600:
            for p in parts(g):
                self.polygon(p, tags)
            return
        x1, y1, x2, y2 = g.bounds
        self.square(g, tags, x1, y1, x2, y2)

    def square(self, g, tags, x1, y1, x2, y2):
        """Halves the area until each piece is small: far quicker than cutting every square out of the whole."""
        for p in parts(g):
            n = len(p.exterior.coords) + sum(len(h.coords) for h in p.interiors)
            a, b, c, d = p.bounds
            if n < 400 or max(c - a, d - b) < 0.01:
                self.polygon(p, tags)
                continue
            if c - a > d - b:
                m = (a + c) / 2
                halves = (box(a, b, m, d), box(m, b, c, d))
            else:
                m = (b + d) / 2
                halves = (box(a, b, c, m), box(a, m, c, d))
            for h in halves:
                self.square(p.intersection(h), tags, *h.bounds)

    def write(self):
        w = osmium.SimpleWriter(self.path, overwrite=True)
        for i, x, y in self.nodes:
            w.add_node(Node(id=i, location=(x, y), version=1))
        for i, ids, t in self.ways:
            w.add_way(Way(id=i, nodes=ids, tags=t, version=1))
        for i, m, t in self.rels:
            w.add_relation(Relation(id=i, members=m, tags=t, version=1))
        w.close()
        print("new nodes", len(self.nodes), "ways", len(self.ways), "relations", len(self.rels), flush=True)


def parts(g):
    if g.geom_type == "Polygon":
        return [g] if not g.is_empty else []
    return [p for p in getattr(g, "geoms", ()) if p.geom_type == "Polygon" and not p.is_empty]


class Areas(osmium.SimpleHandler):
    def __init__(self, out):
        super().__init__()
        self.out, self.f, self.n = out, osmium.geom.WKBFactory(), 0

    def area(self, a):
        if a.from_way():
            return
        t = {k: a.tags[k] for k in KEEP if k in a.tags}
        if not any(k in t for k in ("natural", "waterway", "landuse", "leisure", "amenity")):
            return
        try:
            g = wkb.loads(self.f.create_multipolygon(a), hex=True)
        except RuntimeError:
            return
        self.n += 1
        self.out.cut(g if g.is_valid else g.buffer(0), t)


def main():
    base, land, dst = sys.argv[1:4]
    out = Out(dst)
    h = Areas(out)
    h.apply_file(base, locations=True, idx="flex_mem")
    print("areas from relations", h.n, flush=True)

    # Borders: each border line once, with the most important border it belongs to
    level = {}
    for r in osmium.FileProcessor(base, osmium.osm.RELATION):
        if r.tags.get("boundary") == "administrative" and r.tags.get("admin_level") in ("2", "4", "5", "6"):
            for m in r.members:
                if m.type == "w":
                    level[m.ref] = min(level.get(m.ref, "9"), r.tags["admin_level"])
    for w in osmium.FileProcessor(base, osmium.osm.NODE | osmium.osm.WAY).with_locations("flex_mem"):
        if w.is_way() and w.id in level and w.tags.get("maritime") != "yes" and w.tags.get("natural") != "coastline":
            c = [(n.lon, n.lat) for n in w.nodes if n.location.valid()]
            if len(c) > 1:
                for i in range(0, len(c) - 1, 200):
                    out.line(c[i:i + 201], {"admin_level": level[w.id]})
    print("border lines", len(level), flush=True)

    # The sea: everything in the frame that isn't land
    db = sqlite3.connect(land)
    tab = db.execute("select table_name, column_name from gpkg_geometry_columns").fetchone()
    lands = []
    for (b,) in db.execute("select %s from %s" % (tab[1], tab[0])):
        env = {0: 0, 1: 32, 2: 48, 3: 48, 4: 64}[b[3] >> 1 & 7]
        lands.append(wkb.loads(bytes(b[8 + env:])))
    n = 0
    from shapely.strtree import STRtree
    tree = STRtree(lands)
    x = BOX[0]
    while x < BOX[2]:
        y = BOX[1]
        while y < 23.2:
            sq = box(x, y, min(x + 0.25, BOX[2]), y + 0.25)
            sea = sq
            for i in tree.query(sq):
                sea = sea.difference(lands[i])
            for p in parts(sea):
                out.cut(p, {"natural": "sea"})
                n += 1
            y += 0.25
        x += 0.25
    print("sea pieces", n, flush=True)
    out.write()


if __name__ == "__main__":
    main()
