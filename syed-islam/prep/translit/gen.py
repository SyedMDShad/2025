"""Writes Bangla pronunciation (approximate) for the Quran and the learn files. Run from syed-islam/."""
import sys, json
sys.path.insert(0, 'prep/translit')
import bntr

A = 'app/src/main/assets/'
ar = open(A + 'quran/ar.txt', encoding='utf-8').read().rstrip('\n').split('\n')
meta = json.load(open(A + 'quran/meta.json'))
start, first = [0], set()
for s in meta['surahs']:
    first.add(start[-1]); start.append(start[-1] + s['count'])
first.add(start[41] + 1)  # 42:2 ain sin qaf
out = [bntr.verse(a, i in first) for i, a in enumerate(ar)]
open(A + 'quran/bnp.txt', 'w', encoding='utf-8').write('\n'.join(out) + '\n')


def walk(o):
    if isinstance(o, dict):
        if isinstance(o.get('ar'), str) and o['ar'].strip():
            o['bnp'] = bntr.verse(o['ar'])
        for v in o.values(): walk(v)
    elif isinstance(o, list):
        for v in o: walk(v)


for f in ['duas', 'names', 'words', 'salah', 'wudu', 'ramadan']:
    try: x = json.load(open(A + 'learn/' + f + '.json'))
    except FileNotFoundError: continue
    walk(x)
    json.dump(x, open(A + 'learn/' + f + '.json', 'w'), ensure_ascii=False, indent=0)
print('ok', len(out))
