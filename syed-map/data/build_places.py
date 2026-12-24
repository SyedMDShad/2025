"""Builds the offline search file (SQLite) of BD Map from prepare.py's rows.

build_places.py <work dir> <out.places>

p      one row per place; id 1 is the best known one, so a search that stops early still finds the important ones
a      union, upazila and district names
f      full text index: n = words and sound keys of the names, w = the same for the area, c = map square
"""
import json
import os
import sqlite3
import sys

from kinds import KINDS
from textkey import key, norm

CELL = 0.1


def words(*names):
    out = []
    for s in names:
        for x in norm(s).split():
            out.append(x)
            k = key(x)
            if k and k != x:
                out.append("z" + k)
    return " ".join(dict.fromkeys(out))


def main():
    work, dst = sys.argv[1], sys.argv[2]
    areas = json.load(open(f"{work}/areas.json"))
    rows = [line.rstrip("\n").split("\t") for line in open(f"{work}/rows.tsv", encoding="utf-8")][1:]
    for r in rows:
        if r[2] == "105" and "international" in (r[0] + r[1]).lower():
            r[5] = "97"  # the big airports before the small ones
    rows.sort(key=lambda r: (-int(r[5]), r[0]))
    if os.path.exists(dst):
        os.remove(dst)
    db = sqlite3.connect(dst)
    db.executescript("""
        PRAGMA page_size=4096; PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;
        CREATE TABLE a(id INTEGER PRIMARY KEY, name TEXT, en TEXT);
        CREATE TABLE p(id INTEGER PRIMARY KEY, name TEXT, en TEXT, kind INT, lat INT, lon INT, w INT, u INT, z INT, d INT,
                       cell INT, phone TEXT, web TEXT, hours TEXT, address TEXT);
        CREATE VIRTUAL TABLE f USING fts4(content="", n, w, c, tokenize=simple, matchinfo=fts3);
    """)
    db.executemany("INSERT INTO a VALUES(?,?,?)", [(i, a[1], a[2]) for i, a in enumerate(areas)])
    aw = [words(a[1], a[2]) for a in areas]

    def none(s):
        return s or None

    def make():
        for i, r in enumerate(rows, 1):
            lat, lon = float(r[3]), float(r[4])
            cell = int((lat - 20) / CELL) * 1000 + int((lon - 88) / CELL)
            u, z, d = int(r[11]), int(r[12]), int(r[13])
            yield i, r, lat, lon, cell, u, z, d

    db.executemany("INSERT INTO p VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", (
        (i, none(r[0]), none(r[1]), int(r[2]), round(lat * 1e6), round(lon * 1e6), int(r[5]), u, z, d, cell,
         none(r[6]), none(r[7]), none(r[8]), none(r[9])) for i, r, lat, lon, cell, u, z, d in make()))
    db.executemany("INSERT INTO f(docid,n,w,c) VALUES(?,?,?,?)", (
        (i, words(r[0], r[1], r[9] if r[2] == "10" else ""),
         " ".join(aw[x] for x in (u, z, d) if x >= 0), "c%d" % cell) for i, r, lat, lon, cell, u, z, d in make()))
    count = {}
    for r in rows:
        for x in {key(x) for s in (r[0], r[1]) for x in norm(s).split()}:
            if 2 < len(x) < 14 and x.isalpha():
                count[x] = count.get(x, 0) + 1
    db.execute("CREATE TABLE v(k TEXT, n INT)")  # sound keys of all names, for words written a little wrong
    db.executemany("INSERT INTO v VALUES(?,?)", sorted(count.items(), key=lambda a: (-a[1], a[0])))
    db.execute("CREATE INDEX pc ON p(cell, kind)")
    db.execute("CREATE TABLE info(k TEXT, v TEXT)")
    db.execute("INSERT INTO info VALUES('kinds',?)", (json.dumps(KINDS),))
    db.commit()
    db.execute("INSERT INTO f(f) VALUES('optimize')")
    db.commit()
    db.execute("ANALYZE")
    db.execute("VACUUM")
    db.commit()
    print("places", len(rows), "bytes", os.path.getsize(dst))


main()
