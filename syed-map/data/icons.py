"""Draws the map's round icons from Google's Material icons (Apache 2.0): icons.py <glyph folder> <out folder>"""
import os, re, sys
glyphs, out = sys.argv[1:3]
here = os.path.dirname(os.path.abspath(__file__))
os.makedirs(out, exist_ok=True)
def write(name, col, svg, big=False):
    body = re.sub(r"</?svg[^>]*>", "", svg)
    body = re.sub(r'<path [^>]*fill="none"[^>]*/>', "", body)
    body = re.sub(r"<g[^>]*>\s*</g>", "", body).replace('fill="none"', "")
    s = 0.56
    with open(f"{out}/{name}.svg", "w") as f:
        f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24">'
                f'<circle cx="12" cy="12" r="11.6" fill="#ffffff"/><circle cx="12" cy="12" r="10.4" fill="{col}"/>'
                f'<g transform="translate({12-12*s:.2f} {12-12*s:.2f}) scale({s})" fill="#ffffff">{body}</g></svg>')
for l in open(f"{here}/icons.tsv", encoding="utf8"):
    if l.strip():
        k, c, g = l.rstrip("\n").split("\t")
        write(k, c, open(f"{glyphs}/{g}.svg").read())
