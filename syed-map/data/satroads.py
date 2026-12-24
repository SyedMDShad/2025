"""Roads that Microsoft found on satellite pictures and that OpenStreetMap does not have yet.

satroads.py <hw.pbf> <msroads-bgd.tsv.gz> <out.pbf>

Every line is cut to the parts that lie well away from any known road. The ends are joined to the nearest road, so
directions can use them. They get highway=satellite: they have no name and nobody has checked them.
Data: Microsoft, Bing Maps, Open Database License, drop of 28 April 2025.
"""
import gzip
import json
import sys

import numpy as np
import osmium
from scipy.spatial import cKDTree

KX, KY = 102000.0, 110900.0  # metres in a degree, in the middle of the country
STEP = 12.0     # metres between the points that are compared
FAR = 24.0      # closer than this to a known road = the same road
KEEP = 70.0     # shorter new pieces are left out: mostly yards and errors
JOIN = 45.0
SKIP = {"proposed", "construction", "razed", "abandoned", "steps", "corridor", "elevator", "platform"}


class Roads(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.pts, self.ids, self.xy = [], [], []

    def way(self, w):
        h = w.tags.get("highway")
        if not h or h in SKIP:
            return
        try:
            c = np.array([(n.lon * KX, n.lat * KY) for n in w.nodes])
        except osmium.InvalidLocationError:
            return
        if len(c) < 2:
            return
        self.ids.extend(n.ref for n in w.nodes)
        self.xy.append(c.astype(np.float32))
        self.pts.append(dense(c)[0].astype(np.float32))


def dense(c):
    """The line as points not more than STEP apart, with the metres from its start."""
    d = np.hypot(*np.diff(c, axis=0).T)
    s = np.concatenate([[0], np.cumsum(d)])
    n = max(2, int(s[-1] / STEP) + 2)
    at = np.unique(np.concatenate([np.linspace(0, s[-1], n), s]))
    return np.column_stack([np.interp(at, s, c[:, 0]), np.interp(at, s, c[:, 1])]), at


def main():
    hw, ms, dst = sys.argv[1:4]
    r = Roads()
    r.apply_file(hw, locations=True)
    known = cKDTree(np.concatenate(r.pts))
    node = cKDTree(np.concatenate(r.xy))
    ids = np.array(r.ids, dtype=np.int64)
    print("known road points", known.n)
    lines, km = [], 0.0
    with gzip.open(ms, "rt") as f:
        for t in f:
            g = json.loads(t.split("\t", 1)[1])["geometry"]
            for c in ([g["coordinates"]] if g["type"] == "LineString" else g["coordinates"]):
                if len(c) > 1:
                    p, at = dense(np.array(c)[:, :2] * (KX, KY))
                    lines.append((p, at))
                    km += at[-1] / 1000
    print("satellite lines", len(lines), "km", round(km))
    far = known.query(np.concatenate([p for p, _ in lines]), distance_upper_bound=FAR, workers=-1)[0] > FAR
    new, i = [], 0
    for p, at in lines:
        f = far[i:i + len(p)]
        i += len(p)
        if not f.any():
            continue
        e = np.flatnonzero(np.diff(np.concatenate([[0], f.astype(np.int8), [0]])))
        # Short looks at a known road in between do not cut the new one
        runs = [[a, b] for a, b in zip(e[::2], e[1::2])]
        out = [runs[0]]
        for a, b in runs[1:]:
            if at[a] - at[out[-1][1] - 1] < 30:
                out[-1][1] = b
            else:
                out.append([a, b])
        for a, b in out:
            if at[b - 1] - at[a] >= KEEP:
                new.append(p[max(a - 1, 0):b + 1])
    print("new pieces", len(new), "km", round(sum(np.hypot(*np.diff(p, axis=0).T).sum() for p in new) / 1000))
    # Simplify, then join what meets: ends to known roads, and ends of new pieces to each other
    import shapely
    new = [shapely.get_coordinates(shapely.simplify(shapely.linestrings(p), 2.5)) for p in new]
    at0, base = {}, 15_000_000_000_000
    w = osmium.SimpleWriter(dst, overwrite=True)
    ends = np.array([q for p in new for q in (p[0], p[-1])])
    d, n = node.query(ends, distance_upper_bound=JOIN, workers=-1)
    allnew = np.concatenate(new)
    owner = np.repeat(np.arange(len(new)), [len(p) for p in new])
    tn = cKDTree(allnew)
    nid = np.arange(len(allnew), dtype=np.int64) + base
    start = np.concatenate([[0], np.cumsum([len(p) for p in new])])
    joined = 0
    link = {}
    for k in range(len(ends)):
        if np.isfinite(d[k]):
            continue
        me = k // 2
        for j in tn.query_ball_point(ends[k], 25.0):
            if owner[j] != me:
                link[k] = int(nid[j])
                break
    for j, (x, y) in enumerate(allnew):
        w.add_node(osmium.osm.mutable.Node(id=int(nid[j]), location=(float(x / KX), float(y / KY)), version=1))
    for m, p in enumerate(new):
        refs = [int(x) for x in nid[start[m]:start[m + 1]]]
        for side in (0, 1):
            k = 2 * m + side
            x = int(ids[n[k]]) if np.isfinite(d[k]) else link.get(k)
            if x is not None and x not in refs:
                joined += 1
                refs = [x] + refs if side == 0 else refs + [x]
        w.add_way(osmium.osm.mutable.Way(id=base + m, nodes=refs, tags={"highway": "satellite"}, version=1))
    w.close()
    print("ends joined", joined, "of", len(ends))


main()
