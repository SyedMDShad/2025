"""Makes the two SYED Map render themes (light and dark) from the Mapsforge default theme.

Usage: python3 make_theme.py default.xml out_dir
The light theme keeps the default look with SYED Map's own water, land and park colours.
The dark theme flips lightness (dark land, dark roads, light labels) with a deep navy-teal tint.
"""
import colorsys
import re
import sys

src, out = sys.argv[1], sys.argv[2]
xml = open(src, encoding="utf-8").read()

COLOR = re.compile(r'(fill|stroke|map-background|map-background-outside)="#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})"')


def split(h):
    if len(h) == 8:
        return h[:2], h[2:]
    return "", h


def rgb(h):
    return tuple(int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))


def hexs(r, g, b):
    return "%02X%02X%02X" % tuple(max(0, min(255, round(v * 255))) for v in (r, g, b))


# ---------- light: a few swaps so the map has its own clean, cool look
LIGHT_SWAP = {
    "F8F8F8": "F3F6F4",  # land
    "B3DDFF": "A6DDEB",  # sea, rivers, lakes
    "DDDDDD": "E3E8E6",  # outside the map
    "BBC7F1A3": "BBC9EBBE",  # parks
    "0092DA": "1E9BC0",  # river labels and symbols
    "6C96E6": "2D8FB0",  # water names
}


def light(m):
    attr, h = m.group(1), m.group(2).upper()
    if h in LIGHT_SWAP:
        return '%s="#%s"' % (attr, LIGHT_SWAP[h])
    a, c = split(h)
    if a + c in LIGHT_SWAP:
        return '%s="#%s"' % (attr, LIGHT_SWAP[a + c])
    if c in LIGHT_SWAP and len(LIGHT_SWAP[c]) == 6:
        return '%s="#%s%s"' % (attr, a, LIGHT_SWAP[c])
    return m.group(0)


# ---------- dark: lightness flipped into a narrow dark range, neutrals tinted navy-teal
def dark_color(h):
    a, c = split(h.upper())
    r, g, b = rgb(c)
    hue, lum, sat = colorsys.rgb_to_hls(r, g, b)
    # water stays clearly blue-teal
    if c in ("B3DDFF", "A6DDEB", "B5D6F1", "D3E7F6") or (0.5 < hue < 0.62 and sat > 0.5 and lum > 0.6):
        return a + "123F4F"
    new_l = 0.07 + (1 - lum) * 0.84
    if sat < 0.08:  # greys: tint them
        hue, sat = 0.53, 0.16
    else:
        sat = sat * 0.55
    if new_l > 0.55:  # light text colours: keep them soft, not glaring
        sat = min(sat, 0.35)
    r2, g2, b2 = colorsys.hls_to_rgb(hue, new_l, sat)
    return a + hexs(r2, g2, b2)


def dark(m):
    attr, h = m.group(1), m.group(2)
    if attr == "map-background":
        return 'map-background="#%s"' % dark_color(h)
    if attr == "map-background-outside":
        return 'map-background-outside="#060E11"'
    return '%s="#%s"' % (attr, dark_color(h))


light_xml = COLOR.sub(light, xml)
dark_xml = COLOR.sub(dark, xml)
# pattern pictures (forest, military) are bright: use flat dark fills instead
dark_xml = re.sub(r'<area src="jar:patterns/[^"]*"', '<area fill="#1A2E25"', dark_xml)
dark_xml = re.sub(r'(<area fill="#[0-9A-F]+") fill="#[0-9A-F]+"', r'\1', dark_xml)
# the road network: make major roads glow a little in the dark
open(out + "/light.xml", "w", encoding="utf-8").write(light_xml)
open(out + "/dark.xml", "w", encoding="utf-8").write(dark_xml)
print("themes written", len(light_xml), len(dark_xml))
