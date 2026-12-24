"""Search keys for place names. TextKey.kt in the app does exactly the same; textkey_cases.tsv tests both.

norm(s): lower case, Bangla digits as 0-9, only letters and digits, single spaces.
key(word): the consonants of a word as they sound, the same for Bangla and English spelling:
           গৌরনদী, Gournadi and Gaurnadi all give "grnd".
"""
import unicodedata

VIRAMA = "\u09cd"
NUKTA = "\u09bc"
BN = {}
for chars, out in (
    ("কখ", "k"), ("গঘ", "g"), ("ঙং", "ng"), ("চছ", "c"), ("জঝয", "j"), ("ঞনণ", "n"), ("টঠতথৎ", "t"),
    ("ডঢদধ", "d"), ("প", "p"), ("ফ", "f"), ("বভ", "b"), ("ম", "m"), ("র", "r"), ("ল", "l"),
    ("শষস", "s"), ("হ", "h"), ("অআইঈউঊঋএঐওঔ", "a"),
):
    for ch in chars:
        BN[ch] = out
RI = "\u09c3"  # ৃ sounds as "ri"


def norm(s):
    out = []
    for ch in unicodedata.normalize("NFC", s).lower():
        o = ord(ch)
        if 0x09E6 <= o <= 0x09EF:
            out.append(chr(o - 0x09E6 + 48))
        elif ch in "\u200c\u200d'\u2019`.":
            continue
        elif 0xC0 <= o <= 0x24F and "a" <= unicodedata.normalize("NFD", ch)[0] <= "z":
            out.append(unicodedata.normalize("NFD", ch)[0])
        elif "a" <= ch <= "z" or "0" <= ch <= "9" or 0x0980 <= o <= 0x09E3:
            out.append(ch)
        else:
            out.append(" ")
    return " ".join("".join(out).split())


def _bangla(w):
    r = []
    i = 0
    while i < len(w):
        ch = w[i]
        nxt = w[i + 1] if i + 1 < len(w) else ""
        if ch == RI:
            r.append("r")
        elif ch in BN:
            after = i > 0 and w[i - 1] == VIRAMA
            if nxt == NUKTA:
                r.append("" if ch == "য" else "r")
                i += 1
            elif after and ch == "য":
                pass
            elif after and ch == "ব" and not (i > 1 and w[i - 2] == "ম"):
                pass
            elif after and ch == "ষ" and i > 1 and w[i - 2] == "ক":
                pass
            elif BN[ch] == "a":
                if not r and i == 0:
                    r.append("a")
            else:
                r.append(BN[ch])
        i += 1
    return "".join(r)


PAIRS = (("ksh", "k"), ("kkh", "k"), ("chh", "c"), ("ch", "c"), ("sh", "s"), ("th", "t"), ("dh", "d"), ("kh", "k"),
         ("gh", "g"), ("bh", "b"), ("ph", "f"), ("jh", "j"), ("rh", "r"), ("nkh", "nk"), ("nk", "ngk"), ("xm", "km"), ("ck", "k"))


def _latin(w):
    r = []
    i = 0
    while i < len(w):
        for a, b in PAIRS:
            if w.startswith(a, i):
                r.append(b)
                i += len(a)
                break
        else:
            ch = w[i]
            nxt = w[i + 1] if i + 1 < len(w) else ""
            if ch in "aeiouwy":
                if i == 0:
                    r.append("a")
            elif ch == "c":
                r.append("s" if nxt in ("e", "i") and nxt else "k")
            else:
                r.append({"z": "j", "q": "k", "x": "ks", "v": "b"}.get(ch, ch))
            i += 1
    return "".join(r)


def key(w):
    if any("0" <= ch <= "9" for ch in w):
        return w
    k = _bangla(w) if any(ch >= "\u0980" for ch in w) else _latin(w)
    out = []
    for ch in k:
        if not out or out[-1] != ch:
            out.append(ch)
    if len(out) > 1 and out[-1] == "h":
        out.pop()
    return "".join(out)
