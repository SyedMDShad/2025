"""Builds the offline road network for BD Map: every road, lane, path and ferry of the country.

build_graph.py <osm.pbf> <out.graph>

File "BDG1", little-endian, made to be memory-mapped and read in place:
  header   64 int32: magic, version, nodes N, edges E, geometry bytes G, names count, restrictions R,
           cells x, cells y, min lat, min lon (1e-6 degrees), cell size (1e-6), offsets of the parts (bytes)
  nodeLat, nodeLon   int32[N]
  first              int32[N+1]   first half-edge of a node
  half               int32[2E]    edge * 2 + (1 when leaving from the edge's end)
  edgeA, edgeB       int32[E]
  edgeLen            int32[E]     decimetres
  edgeInfo           int32[E]     class 5 bits | forward modes 4 | backward modes 4 | flags 8 | 3 free |
                             modes for which it is cut off 4 | not joined to the main network 4
  edgeName           int32[E]     index of the name, -1 none
  edgeGeo            int32[E]     offset of the shape in the geometry part, -1 none
  nodeFlag           int8[N]      1 = traffic lights, 2 = level crossing, 4 = small island of roads
  cellFirst          int32[cx*cy+1], cellEdge int32[...]   edges near each square, for finding the closest road
  restr              int32[R*3]   (from half-edge, to half-edge, 0) no-turn pairs sorted by the first
  nameOff            int32[names+1], names UTF-8 "bangla\\tenglish\\tref"
  geometry           per edge: varint count, then zigzag varint pairs of the shape points between its ends
Modes: 1 car, 2 motorbike, 4 bicycle, 8 walking. Flags: 1 roundabout, 2 link, 4 unpaved or bad, 8 toll, 16 bridge,
32 ferry, 64 built-up area.
"""
import math
import re
import sys
import time

import numpy as np
import osmium

from prepare import two_names

CLASSES = ["motorway", "trunk", "primary", "secondary", "tertiary", "unclassified", "residential", "living_street",
           "service", "track", "path", "footway", "pedestrian", "cycleway", "steps", "road", "ferry"]
CLS = {c: i for i, c in enumerate(CLASSES)}
CLS["bridleway"] = CLS["path"]
CAR, MOTO, CYCLE, WALK = 1, 2, 4, 8
NO = ("no", "private")
BAD = ("unpaved", "ground", "dirt", "earth", "mud", "sand", "grass", "gravel", "compacted", "fine_gravel", "clay")
# Ferries that carry cars but aren't marked so in OpenStreetMap (BIWTC and Roads Department ferries), by way id.
CAR_FERRIES = {28912014, 885927882, 161137029, 405440947, 469292484, 318034517, 468641436, 1303315666, 331456138}
GONE = {161137030}  # Mawa ferry, replaced by the Padma Bridge
T0 = time.time()


def log(*a):
    print("%5.0fs" % (time.time() - T0), *a, flush=True)


def modes(c, t):
    name = CLASSES[c]
    if name == "motorway":
        m = CAR | MOTO
    elif name in ("path",):
        m = MOTO | CYCLE | WALK
    elif name in ("footway", "pedestrian"):
        m = CYCLE | WALK if name == "pedestrian" else WALK
    elif name == "cycleway":
        m = CYCLE | WALK
    elif name == "steps":
        m = WALK
    else:
        m = CAR | MOTO | CYCLE | WALK
    if t.get("access") in NO:
        m = 0
    if t.get("vehicle") in NO:
        m &= WALK
    if t.get("motor_vehicle") in NO:
        m &= CYCLE | WALK
    for k, b in (("motorcar", CAR), ("motorcycle", MOTO), ("bicycle", CYCLE), ("foot", WALK)):
        v = t.get(k)
        if v in NO:
            m &= ~b
        elif v in ("yes", "designated", "permissive") and not (name == "steps"):
            m |= b
    if t.get("motor_vehicle") in ("yes", "designated", "permissive") and name in ("path", "track"):
        m |= CAR | MOTO
    w = re.match(r"[\d.]+", t.get("width") or "")
    if w and w.group(0).count(".") < 2 and w.group(0) != "." and float(w.group(0)) < 1.8:
        m &= ~CAR
    return m


class Reader(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.ways, self.rel, self.names, self.name_id = [], [], [], {}
        self.nflag = {}
        self.block = set()

    def node(self, n):
        t = n.tags
        if not t:
            return
        h = t.get("highway")
        if h == "traffic_signals":
            self.nflag[n.id] = 1
        elif t.get("railway") == "level_crossing":
            self.nflag[n.id] = 2
        b = t.get("barrier")
        if b in ("bollard", "block", "wall", "fence", "jersey_barrier", "debris") and t.get("motor_vehicle") not in ("yes", "permissive") and t.get("access") != "yes":
            self.block.add(n.id)

    def name(self, t):
        local, en = two_names(t.get)
        ref = (t.get("ref") or "").strip()
        s = "%s\t%s\t%s" % (local, en, ref)
        if s == "\t\t":
            return -1
        i = self.name_id.get(s)
        if i is None:
            i = self.name_id[s] = len(self.names)
            self.names.append(s)
        return i

    def way(self, w):
        t = w.tags
        h = t.get("highway")
        ferry = t.get("route") == "ferry"
        if not h and not ferry:
            return
        if t.get("area") == "yes":
            return
        if h == "satellite":  # found on satellite pictures: most likely a small village road
            h = "track"
        fl = 0
        if ferry:
            c = CLS["ferry"]
            if w.id in GONE or t.get("access") == "no":
                return
            m = WALK
            if w.id in CAR_FERRIES or t.get("motorcar") == "yes" or t.get("ferry") in ("trunk", "primary", "secondary", "tertiary") \
                    or t.get("motor_vehicle") in ("yes", "designated") and t.get("motorcar") != "no":
                m |= CAR | MOTO | CYCLE
            if t.get("motorcycle") == "yes":
                m |= MOTO
            fl |= 32
        else:
            if h.endswith("_link"):
                h = h[:-5]
                fl |= 2
            if h not in CLS:
                return
            c = CLS[h]
            m = modes(c, t)
        if not m:
            return
        f = b = m
        one = t.get("oneway")
        rnd = t.get("junction") in ("roundabout", "circular")
        if rnd:
            fl |= 1
        if one in ("yes", "1", "true") or (rnd or CLASSES[c] == "motorway") and one != "no":
            b = m & WALK
            if t.get("oneway:bicycle") == "no":
                b |= m & CYCLE
        elif one in ("-1", "reverse"):
            f = m & WALK
        if t.get("surface") in BAD or t.get("smoothness") in ("bad", "very_bad", "horrible", "impassable"):
            fl |= 4
        if t.get("toll") == "yes":
            fl |= 8
        if t.get("bridge") not in (None, "no"):
            fl |= 16
        ids, la, lo = [], [], []
        for n in w.nodes:
            if n.location.valid():
                ids.append(n.ref)
                la.append(round(n.lat * 1e6))
                lo.append(round(n.lon * 1e6))
        if len(ids) > 1:
            self.ways.append((w.id, c | f << 5 | b << 9 | fl << 13, self.name(t), ids, la, lo))

    def relation(self, r):
        t = r.tags
        if t.get("type") != "restriction":
            return
        k = t.get("restriction") or t.get("restriction:motorcar") or ""
        if not (k.startswith("no_") or k.startswith("only_")):
            return
        fr = [m.ref for m in r.members if m.role == "from" and m.type == "w"]
        to = [m.ref for m in r.members if m.role == "to" and m.type == "w"]
        via = [m.ref for m in r.members if m.role == "via" and m.type == "n"]
        if len(via) == 1 and fr and to:
            self.rel += [(a, via[0], b, k.startswith("only_")) for a in fr for b in to]


def join_ferries(r):
    """Ferry lines often end in the water a little off the road. A short straight piece joins them to it."""
    on_road, grid = set(), {}
    for _, info, _, ids, la, lo in r.ways:
        if info & 31 != CLS["ferry"]:
            on_road.update(ids)
            car = info >> 5 & CAR
            for i, y, x in zip(ids, la, lo):
                grid.setdefault((y // 5000, x // 5000), []).append((i, y, x, car))
    extra = []
    for _, info, _, ids, la, lo in r.ways:
        if info & 31 != CLS["ferry"]:
            continue
        for k in (0, -1):
            y, x = la[k], lo[k]
            car = info >> 5 & CAR
            best = None
            for a in range(y // 5000 - 1, y // 5000 + 2):
                for b in range(x // 5000 - 1, x // 5000 + 2):
                    for i, yy, xx, c in grid.get((a, b), ()):
                        d = math.hypot((yy - y) * 0.111, (xx - x) * 0.102)
                        if d < 600 and (c or not car) and (best is None or d < best[0]):
                            best = (d, i, yy, xx)
            if best and best[1] != ids[k]:
                m = info >> 5 & 15
                extra.append((0, CLS["path"] | m << 5 | m << 9, -1, [ids[k], best[1]], [y, best[2]], [x, best[3]]))
    r.ways += extra
    log("ferry joints", len(extra))


def varint(out, v):
    v = v << 1 if v >= 0 else (-v << 1) - 1
    while v > 127:
        out.append(v & 127 | 128)
        v >>= 7
    out.append(v)


def main():
    pbf, dst = sys.argv[1], sys.argv[2]
    r = Reader()
    r.apply_file(pbf, locations=True, idx="flex_mem")
    log("ways", len(r.ways), "restrictions", len(r.rel), "names", len(r.names))

    join_ferries(r)
    use = {}
    for _, _, _, ids, _, _ in r.ways:
        use[ids[0]] = 2
        use[ids[-1]] = 2
        for i in ids[1:-1]:
            use[i] = use.get(i, 0) + 1
    for _, v, _, _ in r.rel:
        if v in use:
            use[v] = 2
    nid, nla, nlo = {}, [], []
    A, B, L, I, N, G = [], [], [], [], [], []
    geo = bytearray()
    wedge = {}

    def node(i, la, lo):
        k = nid.get(i)
        if k is None:
            k = nid[i] = len(nla)
            nla.append(la)
            nlo.append(lo)
        return k

    for wid, info, nm, ids, la, lo in r.ways:
        s = 0
        n = len(ids)
        d = 0.0
        kx = math.cos(math.radians(la[0] / 1e6)) * 0.111195
        for i in range(1, n):
            d += math.hypot((lo[i] - lo[i - 1]) * kx, (la[i] - la[i - 1]) * 0.111195)
            if i < n - 1 and use[ids[i]] < 2 and ids[i] not in r.block:
                continue
            a, b = node(ids[s], la[s], lo[s]), node(ids[i], la[i], lo[i])
            if a == b and i - s < 2:
                s = i
                d = 0.0
                continue
            e = len(A)
            A.append(a)
            B.append(b)
            L.append(max(1, round(d * 10)))
            I.append(info)
            N.append(nm)
            if i - s > 1:
                G.append(len(geo))
                varint(geo, i - s - 1)
                pa, po = la[s], lo[s]
                for j in range(s + 1, i):
                    varint(geo, la[j] - pa)
                    varint(geo, lo[j] - po)
                    pa, po = la[j], lo[j]
            else:
                G.append(-1)
            if r.rel:
                wedge.setdefault(wid, []).append(e)
            s = i
            d = 0.0
    V, E = len(nla), len(A)
    log("nodes", V, "edges", E, "shape bytes", len(geo))
    A, B, L, I, N, G = (np.array(x, np.int32) for x in (A, B, L, I, N, G))
    lat, lon = np.array(nla, np.int32), np.array(nlo, np.int32)

    # Bollards and walls: nobody drives through
    flag = np.zeros(V, np.int8)
    for o, f in r.nflag.items():
        k = nid.get(o)
        if k is not None:
            flag[k] |= f
    for o in r.block:
        k = nid.get(o)
        if k is not None:
            flag[k] |= 8

    # Half-edges sorted by node; roads joined to nothing else are marked as islands, per way of travel
    src = np.concatenate([A, B])
    ent = np.concatenate([np.arange(E, dtype=np.int64) * 2, np.arange(E, dtype=np.int64) * 2 + 1]).astype(np.int32)
    order = np.argsort(src, kind="stable")
    half = ent[order]
    first = np.zeros(V + 1, np.int32)
    np.cumsum(np.bincount(src, minlength=V), out=first[1:])
    from scipy.sparse import coo_matrix
    from scipy.sparse.csgraph import connected_components
    any_m = (I >> 5 | I >> 9) & 15
    island = np.zeros(E, np.int32)
    for bit in (1, 2, 4, 8):
        ok = (any_m & bit) != 0
        fw, bw = (I >> 5 & bit) != 0, (I >> 9 & bit) != 0
        s2 = np.concatenate([A[fw], B[bw]])
        d2 = np.concatenate([B[fw], A[bw]])
        _, lab = connected_components(coo_matrix((np.ones(len(s2), np.int8), (s2, d2)), shape=(V, V)), directed=True, connection="strong")
        cnt = np.bincount(lab)
        big, main = cnt[lab] >= 300, lab == cnt.argmax()
        inside = big[A] & big[B]
        island[ok & ~inside] |= bit
        island[ok & ~(main[A] & main[B])] |= bit << 4
        log("mode", bit, "edges", int(ok.sum()), "cut off", int((ok & ~inside).sum()), "largest", int(cnt.max()))
    I = (I.astype(np.int64) | island.astype(np.int64) << 24).astype(np.uint32).view(np.int32)

    # Built-up areas: many junctions close by. People drive slower there.
    q = 5000
    cy, cx = lat // q, lon // q
    code = cy.astype(np.int64) * 100000 + cx
    u, inv, cnt = np.unique(code, return_inverse=True, return_counts=True)
    dense = cnt[inv] >= 45
    I = np.where(dense[A] & dense[B], I | (64 << 13), I).astype(np.int32)

    # Turn restrictions
    pairs = set()
    A_l, B_l = A.tolist(), B.tolist()
    for wa, via, wb, only in r.rel:
        v = nid.get(via)
        if v is None:
            continue
        inn = [e * 2 + (0 if B_l[e] == v else 1) for e in wedge.get(wa, ()) if v in (A_l[e], B_l[e])]
        out = [e * 2 + (0 if A_l[e] == v else 1) for e in wedge.get(wb, ()) if v in (A_l[e], B_l[e])]
        if not inn or not out:
            continue
        for i in inn:
            if only:
                pairs |= {(i, int(h)) for h in half[first[v]:first[v + 1]] if int(h) not in out and (int(h) >> 1) != (i >> 1)}
            else:
                pairs |= {(i, o) for o in out}
    restr = np.array(sorted(pairs), np.int32).reshape(-1, 2)
    log("no-turn pairs", len(restr))

    # Squares of about 550 m for finding the nearest road
    size = 5000
    la0, lo0 = int(lat.min()) - size, int(lon.min()) - size
    ny, nx = (int(lat.max()) - la0) // size + 2, (int(lon.max()) - lo0) // size + 2
    ce, cc = [], []
    raw = bytes(geo)
    for e in range(E):
        a, b = A_l[e], B_l[e]
        ya, xa, yb, xb = nla[a], nlo[a], nla[b], nlo[b]
        y1, y2, x1, x2 = min(ya, yb), max(ya, yb), min(xa, xb), max(xa, xb)
        o = int(G[e])
        if o >= 0:
            def rd():
                nonlocal o
                s = v = 0
                while True:
                    c = raw[o]
                    o += 1
                    v |= (c & 127) << s
                    s += 7
                    if c < 128:
                        return v >> 1 if not v & 1 else -((v + 1) >> 1)
            py, px = ya, xa
            for _ in range(rd()):
                py += rd()
                px += rd()
                y1, y2, x1, x2 = min(y1, py), max(y2, py), min(x1, px), max(x2, px)
        for y in range((y1 - la0) // size, (y2 - la0) // size + 1):
            for x in range((x1 - lo0) // size, (x2 - lo0) // size + 1):
                cc.append(y * nx + x)
                ce.append(e)
    cc, ce = np.array(cc, np.int32), np.array(ce, np.int32)
    o = np.argsort(cc, kind="stable")
    cell_edge = ce[o]
    cell_first = np.zeros(nx * ny + 1, np.int32)
    np.cumsum(np.bincount(cc, minlength=nx * ny), out=cell_first[1:])
    log("squares", nx, ny, "entries", len(cell_edge))

    nb = [s.encode() for s in r.names]
    noff = np.zeros(len(nb) + 1, np.int32)
    np.cumsum([len(x) for x in nb], out=noff[1:])
    parts = [lat, lon, first, half, A, B, L, I, N, G, flag, cell_first, cell_edge, restr, noff, b"".join(nb), raw]
    head = np.zeros(64, np.int32)
    head[:12] = [0x31474442, 1, V, E, len(geo), len(nb), len(restr), nx, ny, la0, lo0, size]
    pos = 256
    for i, p in enumerate(parts):
        head[16 + i] = pos
        pos += (len(p) if isinstance(p, bytes) else p.nbytes) + 7 & ~7
    with open(dst, "wb") as f:
        f.write(head.astype("<i4").tobytes())
        for i, p in enumerate(parts):
            f.write(b"\0" * (int(head[16 + i]) - f.tell()))
            f.write(p if isinstance(p, bytes) else (p if p.dtype == np.int8 else p.astype("<i4")).tobytes())
        f.write(b"\0" * (pos - f.tell()))
    log("size", pos)


if __name__ == "__main__":
    main()
