"""Writes what the app asks for when it looks for updates: app.json and the packed bus, metro and train lists.
python3 appjson.py BUILD APK URL OUT"""
import gzip, hashlib, json, os, re, sys
build, apk, url, out = sys.argv[1:]
here = os.path.dirname(os.path.abspath(__file__))
os.makedirs(out, exist_ok=True)
raw = open(os.path.join(here, '../app/src/main/assets/transit.json'), 'rb').read()
lists = json.loads(raw)
name = 'lists-%d-%d.json.gz' % (lists['format'], lists['version'])
gz = gzip.compress(raw, 9, mtime=0)
open(os.path.join(out, name), 'wb').write(gz)
a = open(apk, 'rb').read()
sha = lambda b: hashlib.sha256(b).hexdigest()
notes = open(os.path.join(here, '../NOTES.md'), encoding='utf8').read().strip()
version = re.search(r'versionName = "([^"]+)"', open(os.path.join(here, '../app/build.gradle.kts')).read()).group(1)
json.dump({'build': int(build), 'name': version, 'url': url, 'size': len(a), 'sha256': sha(a), 'notes': notes,
           'transit': {'format': lists['format'], 'version': lists['version'], 'file': name, 'sha256': sha(gz)}},
          open(os.path.join(out, 'app.json'), 'w', encoding='utf8'), ensure_ascii=False)
print(name, len(gz), 'bytes, app', len(a))
