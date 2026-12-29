"""towns, then for each pair i < j: 0.1 km, minutes, 1 = with a ferry"""
import json, sys
P = [l.rstrip('\n').split('\t') for l in open(sys.argv[1])]; D = {}
for f in sys.argv[3:]:
    for l in open(f): q = [int(x) for x in l.split()]; D[q[0], q[1]] = q[2:]
n = len(P); k = [D[i, j] for i in range(n) for j in range(i + 1, n)]; assert all(x[0] > 0 for x in k)
json.dump({'towns': [[p[0], float(p[1]), float(p[2])] for p in P], 'km': [x[0] for x in k], 'min': [x[1] for x in k], 'ferry': [i for i, x in enumerate(k) if x[2]]}, open(sys.argv[2], 'w'), separators=(',', ':'))
