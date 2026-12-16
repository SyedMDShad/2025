import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
import names, duas, guides, timeline, words
out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "../../app/src/main/assets/learn")
os.makedirs(out, exist_ok=True)
def w(name, obj):
    with open(os.path.join(out, name), "w", encoding="utf-8") as f: json.dump(obj, f, ensure_ascii=False, indent=0)
w("names.json", names.names)
w("duas.json", {"cats": duas.cats})
w("wudu.json", guides.wudu)
w("salah.json", guides.salah)
w("sirah.json", timeline.sirah)
w("history.json", timeline.history)
w("words.json", words.words)
print(os.listdir(out))
