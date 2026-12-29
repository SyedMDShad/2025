"""Long road bridges, car ferries and ghats as a small asset: bridges.py <folder with bd.graph bd.places> <out.json>
[kind, name, bangla, lat, lon, length in m, toll car, toll motorbike]; kind 0 bridge or tunnel, 1 ferry that takes cars, 2 ghat. toll 0 = none known, -1 = not allowed.
Tolls: Padma and Jamuna bridges, Karnaphuli tunnel, Dhaka elevated expressway as listed in Sep 2026; Payra order of 4 Mar 2021."""
import collections, json, math, sqlite3, sys
import numpy as np
P = sys.argv[1] + '/'
TOLL = {'Padma Bridge': (750, 100), 'Jamuna Bridge': (550, 50), 'Payra Bridge': (95, 20), 'Karnaphuli Tunnel': (200, -1), 'Dhaka Elevated Expressway': (80, -1)}
LONG = {'Padma Bridge': 6150, 'Jamuna Bridge': 4800}
SAY = {'Jamuna Multi-purpose Bridge': 'Jamuna Bridge', 'Jamuna Multi-Purpose Bridge': 'Jamuna Bridge', 'Daudkandee Bridge': 'Daudkandi (Gomti) Bridge', 'Khan Jahan Ali Bridge (Rupsha Setu)': 'Rupsha Bridge',
       'Babu Bazar Bridge(Buriganga 2nd Bridge)': 'Babubazar Bridge (2nd Buriganga)', '1st Bangladesh-China Friendship Bridge': '1st Buriganga Bridge', 'Hazi shariyatullah bridge': 'Haji Shariatullah Bridge',
       'Shaheed Abdur Rab Serniabat Bridge': 'Dapdapia Bridge', 'Shaheed Osman Bin Hadi Bridge': '3rd Shitalakshya Bridge'}
MORE = [(0, 'Karnaphuli Tunnel', 'কর্ণফুলী টানেল', 22.2262, 91.8056, 3315, 200, -1), (0, 'Dhaka Elevated Expressway', 'ঢাকা এলিভেটেড এক্সপ্রেসওয়ে', 23.7843, 90.4004, 0, 80, -1)]
m = np.memmap(P + 'bd.graph', mode='r'); h = np.frombuffer(m[:256].tobytes(), '<i4'); V, E, G, N = map(int, h[2:6]); o = [int(x) for x in h[16:33]]
a = lambda i, n: np.frombuffer(m[o[i]:o[i] + 4 * n].tobytes(), '<i4')
la, lo = a(0, V) / 1e6, a(1, V) / 1e6; A, B, L, I, nm = a(4, E), a(5, E), a(6, E) / 10, a(7, E), a(8, E); c = I & 31; f = I >> 13 & 255
no = a(14, N + 1); nb = m[o[15]:o[15] + no[-1]].tobytes(); name = lambda i: nb[no[i]:no[i + 1]].decode().split('\t') if i >= 0 else ['', '', '']
db = sqlite3.connect(P + 'bd.places')
BR = db.execute('select name,en,lat/1e6,lon/1e6 from p where kind=152').fetchall(); GH = db.execute('select name,en,lat/1e6,lon/1e6 from p where kind=104').fetchall()
def km(p, q): return 111.2 * math.hypot((p[1] - q[1]) * math.cos(math.radians(p[0])), p[0] - q[0])
def groups(sel):
    e = np.nonzero(sel)[0]; ad = collections.defaultdict(list); seen = set()
    for i in e: ad[A[i]].append(i); ad[B[i]].append(i)
    for i in e:
        if i in seen: continue
        st, g = [i], []; seen.add(i)
        while st:
            j = st.pop(); g.append(j)
            for n in (A[j], B[j]):
                for k in ad[n]:
                    if k not in seen: seen.add(k); st.append(k)
        yield g
NOT = ('flyover', 'elevated', 'expressway', 'rail', 'metro', 'highway', 'ফ্লাইওভার', 'এক্সপ্রেস', 'মহাসড়ক', 'bypass', 'রেল', 'link')
IS = ('bridge', 'setu', 'সেতু', 'ব্রিজ', 'ব্রীজ')
def fits(s): return any(x in s.lower() for x in IS) and not any(x in s.lower() for x in NOT)
out = []
for g in groups((c <= 4) & (f & 16 > 0)):
    n = np.concatenate([A[g], B[g]]); p = list(zip(la[n], lo[n])); w = max(p, key=lambda q: km(p[0], q)); s = max(km(w, q) for q in p)
    if s < .35: continue
    mid = (float(np.mean(la[n])), float(np.mean(lo[n])))
    q = [x for x in (name(nm[i])[:2] for i in g) if fits(x[0] + ' ' + x[1])]
    q += [[b[0] or '', b[1] or ''] for b in sorted(BR, key=lambda b: km(mid, b[2:])) if km(mid, b[2:]) < .7 and fits((b[0] or '') + ' ' + (b[1] or ''))]
    if not q: continue
    b, e = q[0]; e = e or (b if b.isascii() else ''); e = SAY.get(e, e)
    if any(km(mid, x[3:5]) < .8 for x in out): continue
    out.append([0, e, b if not b.isascii() else '', round(mid[0], 5), round(mid[1], 5), LONG.get(e, int(round(s * 1000, -1))), *TOLL.get(e, (0, 0))])
if not any(x[1] == 'Padma Bridge' for x in out): MORE.append((0, 'Padma Bridge', 'পদ্মা সেতু', 23.4443, 90.2610, 6150, 750, 100))
out += [list(x) for x in MORE]
car = (I >> 5 | I >> 9) & 1 > 0
for g in groups((c == 16) & car):
    for i in g:
        if L[i] < 250: continue
        for k in (A[i], B[i]):
            p = (float(la[k]), float(lo[k]))
            if any(x[0] == 1 and km(p, x[3:5]) < .9 for x in out): continue
            q = sorted(GH, key=lambda b: km(p, b[2:]))[0]; q = q if km(p, q[2:]) < 2.5 else ('', '')
            if not (q[0] or q[1]): continue
            out.append([1, q[1] or '', q[0] or '', round(p[0], 5), round(p[1], 5), int(L[i]), 0, 0])
for b in GH:
    if (b[0] or b[1]) and not any(x[0] and km(b[2:], x[3:5]) < .35 for x in out): out.append([2, b[1] or '', b[0] or '', round(b[2], 5), round(b[3], 5), 0, 0, 0])
for x in out: x[1] = x[1] or (x[2] if x[2].isascii() else '')
json.dump(out, open(sys.argv[2], 'w'), ensure_ascii=False, separators=(',', ':'))
print(collections.Counter(x[0] for x in out)); [print(x) for x in out if x[0] < 2 and (x[0] or x[5] > 900 or x[6])]
