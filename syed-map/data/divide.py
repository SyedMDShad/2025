"""Cuts the finished map into divisions: divide.py <folder with bd.map bd.graph bd.places packs.json> <districts.json> <out folder>

Every piece has the layout of the whole file, with zeros where something is not in it. Pieces laid over each other (OR) give more of the
file, and all of them give exactly the file of the whole country, so whoever has the whole map needs nothing new.
"base" = all places, the main roads of the country, the map up to zoom 11. divisions.json tells the app what there is; tiles.bin
(in divisions.json as base64) says which divisions hold a square of the map (zoom 13). Upload divisions.json last.
"""
import base64, gzip, hashlib, json, math, os, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
import shapely
from shapely.geometry import Polygon
from districts import DIV

SIZE = 16 << 20
Z = 13


def tx(l, z): return int((l + 180) / 360 * 2 ** z)
def ty(a, z):
    s = math.sin(math.radians(a))
    return int((.5 - math.log((1 + s) / (1 - s)) / (4 * math.pi)) * 2 ** z)
def lat(y, z): return math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * y / 2 ** z))))
def lon(x, z): return x / 2 ** z * 360 - 180


def squares(districts, bb):
    """for each square of zoom 13 the divisions in it, as bits; far from any (sea, abroad) the closest one"""
    x0, x1, y0, y1 = tx(bb[1], Z), tx(bb[3], Z), ty(bb[2], Z), ty(bb[0], Z)
    g = [[] for _ in DIV]
    for _, d, rings in districts:
        for r in rings:
            p, a, b = [], 0, 0
            for i in range(0, len(r), 2):
                a, b = (r[i], r[i + 1]) if i == 0 else (a + r[i], b + r[i + 1])
                p.append((a / 1000, b / 1000))
            g[d].append(shapely.make_valid(Polygon(p)))
    g = [shapely.unary_union(q).buffer(0.012) for q in g]
    m = np.zeros((y1 - y0 + 1, x1 - x0 + 1), np.uint8)
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            b = shapely.box(lon(x, Z), lat(y + 1, Z), lon(x + 1, Z), lat(y, Z))
            k = sum(1 << i for i, q in enumerate(g) if q.intersects(b))
            m[y - y0, x - x0] = k or 1 << min(range(8), key=lambda i: g[i].distance(b))
    return m, x0, y0


class Map:
    """which bytes of a mapsforge file belong to which divisions"""
    def __init__(s, b):
        s.b = b; s.i = 0
    def u(s, n):
        v = int.from_bytes(s.b[s.i:s.i + n], 'big'); s.i += n; return v
    def vu(s):
        v = k = 0
        while True:
            x = s.b[s.i]; s.i += 1; v |= (x & 127) << k; k += 7
            if x < 128: return v
    def text(s): n = s.vu(); s.i += n
    def head(s):
        s.i = 20; s.u(4); s.u(4); s.u(8); s.u(8)
        s.bb = [int.from_bytes(s.b[s.i + 4 * k:s.i + 4 * k + 4], 'big', signed=True) / 1e6 for k in range(4)]; s.i += 16
        s.u(2); s.text(); f = s.u(1)
        if f & 64: s.u(8)
        if f & 32: s.u(1)
        for q in (16, 8, 4):
            if f & q: s.text()
        for _ in range(2):
            for _ in range(s.u(2)): s.text()
        return [(s.u(1), s.u(1), s.u(1), s.u(8), s.u(8)) for _ in range(s.u(1))]


def owners_map(raw, sq):
    """per byte: 255 = base, else the bits of the divisions"""
    m, X, Y = sq
    own = np.full(len(raw), 255, np.uint8)
    f = Map(raw); iv = f.head(); bb = f.bb
    for bz, lo, hi, start, size in iv:
        if hi < 12: continue
        x0, x1, y0, y1 = tx(bb[1], bz), tx(bb[3], bz), ty(bb[2], bz), ty(bb[0], bz)
        w, n = x1 - x0 + 1, (x1 - x0 + 1) * (y1 - y0 + 1)
        t = np.frombuffer(raw[start:start + 5 * n], np.uint8).reshape(n, 5).astype(np.int64)
        off = (t[:, 0] & 127) << 32 | t[:, 1] << 24 | t[:, 2] << 16 | t[:, 3] << 8 | t[:, 4]
        end = np.append(off[1:], size)
        for k in np.nonzero(end > off)[0]:
            x, y = x0 + k % w, y0 + k // w
            d = bz - Z
            own[start + off[k]:start + end[k]] = m[(y >> d) - Y, (x >> d) - X]
    return own


def owners_graph(raw, sq):
    m, X, Y = sq
    h = np.frombuffer(raw[:256], '<i4')
    V, E, G, N, R, cx, cy = (int(v) for v in h[2:9])
    o = [int(v) for v in h[16:33]]
    a = lambda i, n: np.frombuffer(raw[o[i]:o[i] + 4 * n], '<i4')
    own = np.full(len(raw), 255, np.uint8)
    la, lo = a(0, V) / 1e6, a(1, V) / 1e6
    x = ((lo + 180) / 360 * 2 ** Z).astype(int) - X
    s = np.sin(np.radians(la)); y = ((.5 - np.log((1 + s) / (1 - s)) / (4 * math.pi)) * 2 ** Z).astype(int) - Y
    nd = m[np.clip(y, 0, m.shape[0] - 1), np.clip(x, 0, m.shape[1] - 1)]
    A, B, I = a(4, E), a(5, E), a(7, E)
    c = I & 31
    e = nd[A] | nd[B]
    e[(c <= 3) | (c == 16)] = 255                       # main roads and ferries: everybody
    n = np.zeros(V, np.uint8)                           # a point belongs to all of its roads
    np.bitwise_or.at(n, A, e); np.bitwise_or.at(n, B, e)
    def put(i, w, v): own[o[i]:o[i] + w * len(v)] = np.repeat(v, w)
    put(0, 4, n); put(1, 4, n); put(10, 1, n)
    f = np.append(n, 0).astype(np.uint8); f[1:] |= n; put(2, 4, f)
    F = a(2, V + 1); put(3, 4, np.repeat(n, np.diff(F)))
    for i in range(4, 10): put(i, 4, e)
    cf = a(11, cx * cy + 1); put(12, 4, e[a(12, int(cf[-1]))])
    g = a(9, E); k = np.nonzero(g >= 0)[0]; k = k[np.argsort(g[k])]
    put(16, 1, np.repeat(e[k], np.diff(np.append(g[k], G))))
    return own


def piece(a):
    src, own, bit, at, dst = a
    raw = np.fromfile(src, np.uint8, SIZE, offset=at)
    w = np.fromfile(own, np.uint8, SIZE, offset=at)
    keep = w == 255 if bit < 0 else (w != 255) & (w >> bit & 1 > 0)
    z = gzip.compress(np.where(keep, raw, 0).tobytes(), 9, mtime=0)
    if not keep.any(): return None
    open(dst, 'wb').write(z)
    return {'at': at, 'name': os.path.basename(dst), 'size': len(z), 'raw': len(raw), 'sha256': hashlib.sha256(z).hexdigest()}


def main():
    src, dj, out = sys.argv[1:4]
    os.makedirs(out, exist_ok=True)
    info = json.load(open(f'{src}/packs.json')); v = info['version']
    raw = {n: np.memmap(f'{src}/{n}', mode='r') for n in ('bd.map', 'bd.graph', 'bd.places')}
    f = Map(bytes(raw['bd.map'][:200000])); f.head()
    sq = squares(json.load(open(dj)), f.bb)
    own = {'bd.map': owners_map(bytes(raw['bd.map']), sq), 'bd.graph': owners_graph(bytes(raw['bd.graph']), sq), 'bd.places': np.full(len(raw['bd.places']), 255, np.uint8)}
    for n, w in own.items(): w.tofile(f'{out}/{n}.own'); assert (w > 0).all(), n
    files = [{'file': n, 'raw': len(raw[n]), 'sha256': hashlib.sha256(raw[n]).hexdigest()} for n in raw]
    res = []
    with ProcessPoolExecutor(4) as ex:
        for bit in range(-1, 8):
            i = 'base' if bit < 0 else DIV[bit].lower()
            parts = []
            for n in raw:
                if bit >= 0 and n == 'bd.places': continue
                c = [x for x in ex.map(piece, [(f'{src}/{n}', f'{out}/{n}.own', bit, at, f'{out}/d{v}-{i}-{n[3:]}-{at // SIZE:02d}.gz') for at in range(0, len(raw[n]), SIZE)]) if x]
                parts.append({'file': n, 'chunks': c})
            res.append({'id': i, 'name': 'Base' if bit < 0 else DIV[bit], 'size': sum(x['size'] for p in parts for x in p['chunks']), 'parts': parts})
            print(i, res[-1]['size'] / 1e6)
    for n in own: os.remove(f'{out}/{n}.own')
    # all pieces together are the whole file
    for n in raw:
        t = np.zeros(len(raw[n]), np.uint8)
        for d in res:
            for p in d['parts']:
                if p['file'] == n:
                    for c in p['chunks']:
                        b = np.frombuffer(gzip.decompress(open(f"{out}/{c['name']}", 'rb').read()), np.uint8); t[c['at']:c['at'] + len(b)] |= b
        assert np.array_equal(t, raw[n]), n
    m, X, Y = sq
    json.dump({'version': v, 'date': info['date'], 'files': files, 'divisions': res,
               'squares': {'x': X, 'y': Y, 'w': m.shape[1], 'h': m.shape[0], 'bits': base64.b64encode(gzip.compress(m.tobytes(), 9, mtime=0)).decode()}},
              open(f'{out}/divisions.json', 'w'), separators=(',', ':'))
    print('ok', os.path.getsize(f'{out}/divisions.json'))


if __name__ == '__main__':
    main()
