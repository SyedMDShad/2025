"""Arabic (with harakat, Uthmani or simple script) to Bangla pronunciation. Approximate, for reading help."""
import re

FATHA, DAMMA, KASRA = '\u064e', '\u064f', '\u0650'
TF, TD, TK = '\u064b', '\u064c', '\u064d'
SHADDA = '\u0651'
SUKUNS = {'\u0652', '\u06e1'}
SUP_ALIF = '\u0670'
MADDAH = '\u0653'
SILENT = '\u06df'
SMALL_WAW, SMALL_YA = '\u06e5', '\u06e6'
WASLA = '\u0671'
OPEN_TAN = {'\u08f0': '\u064b', '\u08f1': '\u064c', '\u08f2': '\u064d'}
VOWELS = {FATHA, DAMMA, KASRA, TF, TD, TK}

CONS = {
    'ب': 'ব', 'ت': 'ত', 'ث': 'ছ', 'ج': 'জ', 'ح': 'হ', 'خ': 'খ', 'د': 'দ', 'ذ': 'য', 'ر': 'র', 'ز': 'য',
    'س': 'স', 'ش': 'শ', 'ص': 'স', 'ض': 'দ', 'ط': 'ত', 'ظ': 'য', 'غ': 'গ', 'ف': 'ফ', 'ق': 'ক', 'ك': 'ক',
    'ل': 'ল', 'م': 'ম', 'ن': 'ন', 'ه': 'হ', 'ة': 'ত', 'ک': 'ক', 'ی': 'ই',
}
CARRIERS = set('ءأإؤئعآ')
SIGN = {FATHA: 'া', KASRA: 'ি', DAMMA: 'ু', TF: 'ান', TK: 'িন', TD: 'ুন'}
INDEP = {FATHA: 'আ', KASRA: 'ই', DAMMA: 'উ', TF: 'আন', TK: 'ইন', TD: 'উন'}
LETTERS = set(CONS) | CARRIERS | set('اويىٱ')


def split(word):
    out = []
    for ch in word:
        if ch in LETTERS:
            out.append([ch, set()])
        elif out and ch in OPEN_TAN:
            out[-1][1].add(OPEN_TAN[ch])
        elif out and ('\u0610' <= ch <= '\u06ed'):
            out[-1][1].add(ch)
    return out


def vowel(m):
    for v in (FATHA, KASRA, DAMMA, TF, TK, TD):
        if v in m:
            return v
    return None


def lengthen(s, kind):
    if kind == 'i':
        if s.endswith('ি'): return s[:-1] + 'ী'
        if s.endswith('ই'): return s[:-1] + 'ঈ'
    if kind == 'u':
        if s.endswith('ইউ'): return s
        if s.endswith('ু'): return s[:-1] + 'ূ'
        if s.endswith('উ'): return s[:-1] + 'ঊ'
    return s


def render_word(letters, start_of_verse, end_of_verse):
    """Returns (attach_to_previous, text, joined) where attach_to_previous is text glued to the previous word."""
    attach = ''
    glue = False
    s = ''
    i = 0
    n = len(letters)
    # last letter that carries a short vowel (for stopping at the verse end)
    stop_at = -1
    if end_of_verse:
        for k in range(n - 1, -1, -1):
            b, m = letters[k]
            if SILENT in m:
                continue
            if vowel(m) or (b == 'ة'):
                rest = [x for x in letters[k + 1:] if SILENT not in x[1]]
                if not rest or (len(rest) == 1 and rest[0][0] in 'اى' and vowel(m) == TF):
                    stop_at = k
                break
            break
    # article / wasla at the start
    if n and (letters[0][0] == WASLA or (letters[0][0] == 'ا' and not vowel(letters[0][1]) and n > 1 and letters[1][0] == 'ل')):
        nxt = letters[1] if n > 1 else None
        if nxt and nxt[0] == 'ل' and (nxt[1] & SUKUNS):  # al- with a pronounced lam
            if start_of_verse:
                s = 'আল'
            else:
                attach = 'ল'
            i = 2
        elif nxt and nxt[0] == 'ل' and not vowel(nxt[1]) and not (nxt[1] & SUKUNS) and n > 2 and SHADDA in letters[2][1]:
            # lam not read, next letter doubled (sun letter or Allah)
            third = letters[2][0]
            if start_of_verse:
                s = 'আ'
            elif third == 'ل':
                glue = True
            else:
                attach = CONS.get(third, '')
                letters = letters[:2] + [[third, letters[2][1] - {SHADDA}]] + letters[3:]
            i = 2
        elif nxt and nxt[0] == 'ل' and SHADDA in nxt[1]:
            # e.g. ٱلَّذِي written with the lam doubled on the lam itself
            if start_of_verse:
                s = 'আ'
            else:
                glue = True
            i = 1
        else:
            # wasla before a verb: read with i (or u) at the start, silent in the middle
            if start_of_verse:
                third = letters[2][1] if n > 2 else set()
                s = 'উ' if DAMMA in third else 'ই'
            else:
                glue = True
            i = 1
    prev_vowel = None
    while i < n:
        b, m = letters[i]
        if SILENT in m or b == WASLA:
            i += 1; continue
        v = vowel(m)
        stop = (i == stop_at)
        sh = SHADDA in m
        if b == 'ى' and (v or sh):
            b = 'ي'
        if sh and i == 0:
            sh = False  # doubled first letter: the doubling belongs to the previous word's ending
        if b == 'ل' and not v and not (m & SUKUNS) and i + 1 < n and SHADDA in letters[i + 1][1] and i > 0 and letters[i - 1][0] == WASLA:
            i += 1; continue  # lam of the article not read before a sun letter
        if b in 'اى':
            if SUP_ALIF in m:
                s += 'া' if s and not s.endswith(('া', 'আ')) else ''
            elif v:
                s += INDEP[v]
            elif MADDAH in m and b == 'ا' and not s:
                s += 'আ'
            elif b == 'ى' and prev_vowel == KASRA:
                s = lengthen(s, 'i')
            # plain alif / alif maqsura after a: long a, nothing more to write
            prev_vowel = None if not v else v
            i += 1; continue
        if b in CARRIERS:
            if b == 'آ':
                s += 'আ'; prev_vowel = FATHA
            elif v:
                if stop:
                    s += 'আ' if v == TF else ''
                else:
                    s += INDEP[v]
                prev_vowel = v
            elif SUP_ALIF in m:
                s += 'আ'
            else:
                if b == 'ع' and (m & SUKUNS):
                    s += "'"
                prev_vowel = None
            if SUP_ALIF in m and v:
                pass
            i += 1; continue
        if b in 'وي':
            is_w = b == 'و'
            if SUP_ALIF in m and not v:
                if not s.endswith('া'): s += 'া'
                prev_vowel = None; i += 1; continue
            if v:
                base = 'ওয়' if is_w else 'য়'
                if not s and not attach:
                    base = 'ওয়' if is_w else 'ইয়'
                if sh and not is_w:
                    base = 'য়্য' if s else 'ইয়্য'
                if stop:
                    s += base + ('া' if v == TF else '')
                elif not is_w and not s and v == DAMMA:
                    s += 'ইউ'
                elif is_w and v == DAMMA:
                    s += 'উ' if not s else 'ওয়ু'
                else:
                    s += base + SIGN[v]
                if SUP_ALIF in m:
                    s += 'া' if not s.endswith('া') else ''
                prev_vowel = v
            else:
                if prev_vowel == DAMMA and is_w:
                    s = lengthen(s, 'u')
                elif prev_vowel == KASRA and not is_w:
                    s = lengthen(s, 'i')
                elif prev_vowel == FATHA and (m & SUKUNS or True):
                    s += 'ও' if is_w else 'ই'
                elif not s:
                    s += 'ও' if is_w else 'ই'
                else:
                    s += 'ও' if is_w else 'ই'
                prev_vowel = None
            i += 1; continue
        c = CONS.get(b, '')
        if b == 'ة' and stop:
            s += 'হ'; prev_vowel = None; i += 1; continue
        if sh and c:
            c = c + '্' + c
        if v and not stop:
            s += c + SIGN[v]
        elif v and stop:
            s += c + ('া' if v == TF else '')
        else:
            s += c
        if SUP_ALIF in m:
            s = s[:-1] + 'া' if s.endswith(('া',)) else s + 'া'
        if SMALL_WAW in m:
            s = lengthen(s, 'u')
        if SMALL_YA in m:
            s = lengthen(s, 'i')
        prev_vowel = v
        i += 1
    return attach, s, glue


NAMES = {'ا': 'আলিফ', 'ل': 'লাম', 'م': 'মীম', 'ص': 'সোয়াদ', 'ر': 'রা', 'ك': 'কাফ', 'ه': 'হা', 'ي': 'ইয়া', 'ى': 'ইয়া',
         'ع': 'আইন', 'ط': 'তোয়া', 'س': 'সীন', 'ح': 'হা', 'ق': 'কাফ', 'ن': 'নূন'}


def letters_only(letters):
    return len(letters) <= 5 and all(b in NAMES and not vowel(m) and SHADDA not in m for b, m in letters)


def verse(text, first_ayah=False):
    words = [w for w in text.split() if split(w)]
    out = []
    for k, w in enumerate(words):
        letters = split(w)
        if not letters:
            continue
        if first_ayah and k == 0 and letters_only(letters):
            out.append(' '.join(NAMES[b] for b, _ in letters))
            continue
        attach, s, glue = render_word(letters, k == 0, k == len(words) - 1)
        if out and attach:
            out[-1] += attach
        if out and glue:
            out[-1] += s
        else:
            out.append(s)
    return re.sub('লল্লা', 'ল্লা', ' '.join(x for x in out if x).replace('  ', ' ').strip())


if __name__ == '__main__':
    import sys
    for line in sys.stdin:
        print(verse(line.strip()))
