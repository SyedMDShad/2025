"""Gives small ponds and lakes a tag of their own, so they come on the map only when they are big enough to see.

ponds.py <in.osm.pbf> <out.osm.pbf>     natural=water -> natural=pond (below 0.12 km2) or natural=lake (below 1.2 km2)
"""
import sys

import osmium


class Pass(osmium.SimpleHandler):
    def __init__(self, w):
        super().__init__()
        self.w, self.n = w, 0

    def node(self, n):
        self.w.add_node(n)

    def way(self, w):
        t = w.tags
        if t.get("natural") == "water" and t.get("water") not in ("river", "canal", "stream") and len(w.nodes) > 3 and w.nodes[0].ref == w.nodes[-1].ref:
            c = [(n.lon * 102000, n.lat * 110900) for n in w.nodes if n.location.valid()]
            a = abs(sum(p[0] * q[1] - q[0] * p[1] for p, q in zip(c, c[1:]))) / 2
            if a < 1_200_000:
                tags = {x.k: x.v for x in t if x.k not in ("water",)}
                tags["natural"] = "pond" if a < 120_000 else "lake"
                self.w.add_way(w.replace(tags=tags))
                self.n += 1
                return
        self.w.add_way(w)


w = osmium.SimpleWriter(sys.argv[2], overwrite=True)
h = Pass(w)
h.apply_file(sys.argv[1], locations=True, idx="flex_mem")
w.close()
print("ponds and lakes", h.n)
