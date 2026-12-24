"""Cuts the finished files into pieces for the download: pack.py <version> <date> <folder with bd.map bd.graph bd.places> <out folder>

Each piece is 16 MB of the file, gzipped by itself, with its checksum: a broken download loses one piece at most.
packs.json tells the app what there is. It must be uploaded last.
"""
import gzip
import hashlib
import json
import os
import sys
from concurrent.futures import ProcessPoolExecutor

SIZE = 16 << 20
PARTS = [("map", "bd.map"), ("graph", "bd.graph"), ("places", "bd.places")]


def piece(a):
    path, at, dst = a
    with open(path, "rb") as f:
        f.seek(at)
        raw = f.read(SIZE)
    z = gzip.compress(raw, 9, mtime=0)
    assert gzip.decompress(z) == raw
    with open(dst, "wb") as f:
        f.write(z)
    return {"name": os.path.basename(dst), "size": len(z), "raw": len(raw), "sha256": hashlib.sha256(z).hexdigest()}


def main():
    version, date, src, out = int(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4]
    os.makedirs(out, exist_ok=True)
    parts = []
    with ProcessPoolExecutor(3) as ex:
        for i, f in PARTS:
            p = f"{src}/{f}"
            n = os.path.getsize(p)
            c = list(ex.map(piece, [(p, at, f"{out}/v{version}-{i}-{at // SIZE:02d}.gz") for at in range(0, n, SIZE)]))
            parts.append({"id": i, "file": f, "raw": n, "chunks": c})
            print(f, n, sum(x["size"] for x in c), len(c))
    json.dump({"version": version, "date": date, "parts": parts}, open(f"{out}/packs.json", "w"), indent=1)
    print("download", sum(x["size"] for p in parts for x in p["chunks"]))


main()
