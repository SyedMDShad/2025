"""Turns rows.tsv into the points of the map file: points.py <work> <out.osm.pbf>

Every point gets show=<zoom>: the zoom from which its icon is drawn. The important places come first and take their room;
a place that would lie on top of another one waits until the map is zoomed in further. So the map is never a heap of icons.
"""
import math
import sys

import osmium

from kinds import KINDS

SKIP = ("road", "river", "lake", "address", "forest")
AREAS = {"city": 6, "town": 9, "island": 13, "village": 12, "area": 12, "locality": 14, "airfield": 15}
FLOOR = dict(airport=10, train=12, metro=13, ghat=13, university=14, hospital=14, mall=14, bus_station=14, market=14, attraction=14,
             resort=15, beach=13, park=15, college=15, police=15, fuel=15, court=15, embassy=15, fire=15, shrine=15, historic=15,
             bus_stop=16, mosque=16, school=16, madrasa=15, hotel=16, clinic=16, bank=16, eidgah=16, temple=16, church=16, pagoda=16,
             graveyard=16, pharmacy=16, government=16, cinema=16, sports=15, diagnostic=16, library=16)
# Two of the same kind this close are one place listed twice (metres)
TWICE = {"airport": 2500, "university": 350, "train": 500, "metro": 300, "bus_station": 200, "hospital": 60, "mall": 80, "beach": 1500, "ghat": 120}
ROOM = 40  # the room an icon takes on the screen
LAST = 18


def main():
    work, dst = sys.argv[1:3]
    rows = []
    for line in open(f"{work}/rows.tsv", encoding="utf-8").readlines()[1:]:
        f = line.rstrip("\n").split("\t")
        k = KINDS[int(f[2])]
        if k not in SKIP and f[10] != "geoboundaries":
            rows.append((f[0], f[1], k, float(f[3]), float(f[4]), int(f[5])))
    show = [0] * len(rows)
    order = sorted((i for i, r in enumerate(rows) if r[2] not in AREAS), key=lambda i: (-rows[i][5], not rows[i][1], i))
    seen = {}
    todo = []
    for i in order:
        n, e, k, lat, lon, _ = rows[i]
        far = TWICE.get(k, 25)
        g = far / 111000 * 1.2
        y, x = int(lat / g), int(lon / g)
        name = (e or n).lower()
        near = [j for a in (-1, 0, 1) for b in (-1, 0, 1) for j in seen.get((k, y + a, x + b), ())]
        if any(math.hypot((rows[j][3] - lat) * 111000, (rows[j][4] - lon) * 101000) < far and
               (k in TWICE or (rows[j][1] or rows[j][0]).lower() == name) for j in near):
            show[i] = -1
            continue
        seen.setdefault((k, y, x), []).append(i)
        todo.append(i)
    count = {}
    grid = set_ = None
    placed = []
    for z in range(10, LAST + 1):
        size = 256 * 2 ** z / 360
        grid = {}
        def spot(i):
            lat = math.radians(rows[i][3])
            return rows[i][4] * size, math.degrees(math.asinh(math.tan(lat))) * size
        def free(x, y):
            a, b = int(x // ROOM), int(y // ROOM)
            for p in (a - 1, a, a + 1):
                for q in (b - 1, b, b + 1):
                    for u, v in grid.get((p, q), ()):
                        if abs(u - x) < ROOM and abs(v - y) < ROOM:
                            return False
            return True
        for i in placed:
            x, y = spot(i)
            grid.setdefault((int(x // ROOM), int(y // ROOM)), []).append((x, y))
        rest = []
        for i in todo:
            if FLOOR.get(rows[i][2], 17) <= z:
                x, y = spot(i)
                if z == LAST or free(x, y):
                    show[i] = z
                    count[z] = count.get(z, 0) + 1
                    placed.append(i)
                    grid.setdefault((int(x // ROOM), int(y // ROOM)), []).append((x, y))
                    continue
            rest.append(i)
        todo = rest
    w = osmium.SimpleWriter(dst, overwrite=True)
    nid = 100_000_000_000
    for i, r in enumerate(rows):
        z = AREAS.get(r[2], show[i])
        if z < 0:
            continue
        nid += 1
        tags = {"poi": r[2], "show": str(z)}
        if r[0]:
            tags["name"] = r[0]
            if r[1]:
                tags["name:en"] = r[1]
        w.add_node(osmium.osm.mutable.Node(id=nid, location=(r[4], r[3]), tags=tags, version=1))
    w.close()
    print("points", nid - 100_000_000_000, count, "twice", show.count(-1), flush=True)


main()
