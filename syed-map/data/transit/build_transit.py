"""Makes assets/transit.json: Dhaka city buses, metro, trains, government services and helplines, all for use offline.

seba.json      data of the older app SYED Seba, with its sources and dates
busstops.json  where the bus stops are (matched with OpenStreetMap; a stop with no sure position has none)
stations.json  Bangla names and positions of the railway stations
trains1/2.txt  train times: name|number|weekly off day|Station HHMM;...  (---- = not known)
"""
import json, os, re
here = os.path.dirname(os.path.abspath(__file__))
def load(n): return json.load(open(os.path.join(here, n), encoding='utf8'))
seba, spots, stations = load('seba.json'), load('busstops.json'), load('stations.json')
bus, metro = seba['bus'], seba['metro']
METRO = dict(zip([s['en'] for s in metro['stations']], [None] * 16))
MP = {'Uttara North': (23.869107, 90.367530), 'Uttara Center': (23.859721, 90.365183), 'Uttara South': (23.845904, 90.363153),
      'Pallabi': (23.826157, 90.364186), 'Mirpur 11': (23.819096, 90.365281), 'Mirpur 10': (23.808365, 90.368261),
      'Kazipara': (23.799241, 90.371988), 'Shewrapara': (23.790963, 90.375509), 'Agargaon': (23.778427, 90.380050),
      'Bijoy Sarani': (23.766394, 90.383097), 'Farmgate': (23.759039, 90.387111), 'Karwan Bazar': (23.751266, 90.392776),
      'Shahbagh': (23.739465, 90.395985), 'Dhaka University': (23.731683, 90.396823), 'Bangladesh Secretariat': (23.730013, 90.407484),
      'Motijheel': (23.728059, 90.419055)}
HAND = {'Babubazar': (23.710, 90.402), 'Purobi': (23.819, 90.365), 'Khejur Bagan': (23.760, 90.383), 'Tejgaon College': (23.758, 90.388),
        'Chunkutia': (23.695, 90.398), 'Rajlakshmi': (23.864, 90.3995), 'Nabisco': (23.769, 90.400), 'Ittefaq Mor': (23.721, 90.421),
        'Uttar Badda': (23.785, 90.425), 'Keraniganj New Jail': (23.661, 90.381), 'Sikder Medical College': (23.741, 90.360),
        'Rampura TV Centre': (23.765, 90.423), 'Joydebpur': (24.000, 90.422), 'Atibazar': (23.730, 90.333), 'Shib Bari': (23.996, 90.417)}
NAME = {'Paristhan': ('Poristhan', 'পরিস্থান')}
stops, ids = [], {}
def add(kind, en, bn, p):
    k = (kind, en)
    if k not in ids:
        ids[k] = len(stops)
        stops.append([en, bn, kind] + ([round(p[0], 5), round(p[1], 5)] if p else []))
    return ids[k]
def busstop(en):
    en = en.strip()
    a = spots['A'].get(en)
    bn = spots['S'][en].replace('সায়েন্সল্যাব', 'সায়েন্স ল্যাব')
    return add(0, en, bn, a[2:4] if a else HAND.get(en))
def norm(s): return re.sub('[^a-z0-9]', '', s.lower())
known = {norm(s): s for s in spots['S']}
out = {'checked': seba['checked']}
out['metro'] = {'stops': [add(1, s['en'], s['bn'], next((v for k, v in MP.items() if norm(k).rstrip('h')[:9] == norm(s['en']).rstrip('h')[:9] and (k[-2:] == s['en'][-2:] or k[:3] == 'Sha')), None)) for s in metro['stations']],
                **{k: metro[k] for k in ('fares', 'fareRule', 'fareMissing', 'hours', 'hoursSource', 'rules')}}
def runs(l):
    o = []
    # One list has the metro's Shewrapara where the road between MES and Kuril has the stop Shewra
    l = ['Shewra' if x == 'Shewrapara' and 0 < i < len(l) - 1 and l[i - 1] == 'MES' and l[i + 1].startswith('Kuril') else x for i, x in enumerate(l)]
    for s in l:
        i = busstop(s)
        if not o or o[-1] != i: o.append(i)
    return o
out['bus'] = [[*NAME.get(r['name'], (r['name'], r['nameBn'])), runs(r['stops'])] for r in bus['routes']]
def lead(n):
    m = re.match(r'(\d+)', n)
    return (0, int(m.group(1)), n) if m else (1, 0, n.lower())
out['bus'].sort(key=lambda r: lead(r[0]))
out['chart'] = [[r['code'], r['name'], [[busstop(s['en']), s['km'], s['fare']] for s in r['stops']]] for r in bus['chart']]
new = []
for f in bus['franchise']['routes']:
    ends = re.split(r' - ', re.sub(r'\(.*?\)|Circular:', '', f['name']))
    l = []
    for s in [ends[0]] + f['via'] + [ends[-1]]:
        s = s.strip(); m = known.get(norm(s)) or known.get(norm(s) + 'bridge')
        l.append([s, busstop(m) if m else -1])
    new.append({'name': f['name'], 'company': re.sub(r'\s*\(.*', '', f['company']), 'type': f.get('type', ''), 'km': f.get('km', 0),
                'buses': f.get('buses', 0), 'stops': [x for i, x in enumerate(l) if i == 0 or x[0] != l[i - 1][0]], 'date': '1 Nov 2026'})
out['newbus'] = new
out['busText'] = {k: bus[k] for k in ('fareRule', 'fareSource', 'routesSource', 'notice', 'chartSource')}
trains = []
for f in ('trains1.txt', 'trains2.txt'):
    for l in open(os.path.join(here, f), encoding='utf8'):
        l = l.strip()
        if not l or l[0] == '#': continue
        name, no, off, s = l.split('|')
        last, c = None, []
        for x in s.split(';'):
            a, t = x.rsplit(' ', 1)
            e = stations[a]; i = add(2, e[0], e[1], e[2:4] if e[2] else None)
            if t == '----': c.append([i, -1]); continue
            m = int(t[:2]) * 60 + int(t[2:])
            if last is not None: m = last + (m - last) % 1440
            last = m
            c.append([i, m])
        assert c[0][1] >= 0 and c[-1][1] >= 0 and last - c[0][1] < 1000, l
        trains.append([name, no, off, c])
trains.sort(key=lambda t: (t[0], int(t[1])))
assert len({t[1] for t in trains}) == len(trains)
out['trains'] = trains
out['trainText'] = 'Times from trainjatri.com, updated there on 24 Aug 2026 and read on 24 Dec 2026. This is not the railway\'s own list, and trains run late. Ask the station before you travel.'
out['services'] = seba['govt']['services']
for s in out['services']:
    for x in s['fees']:
        x['item'] = x['item'].replace('..', '')
out['helplines'] = seba['govt']['helplines']
out['stops'] = stops
p = os.path.join(here, '../../app/src/main/assets/transit.json')
json.dump(out, open(p, 'w', encoding='utf8'), ensure_ascii=False, separators=(',', ':'))
no = [s[0] for s in stops if len(s) < 5]
print(len(stops), 'stops,', len(no), 'without a position;', len(out['bus']), 'buses,', len(trains), 'trains,', os.path.getsize(p) // 1024, 'KB')
print('metro', [(stops[i][0], stops[i][3:]) for i in out['metro']['stops']])
print('new buses', [[x[0] for x in n['stops'] if x[1] < 0] for n in new])
