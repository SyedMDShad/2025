"""Writes the look of the map (light and dark) for the map drawer: make_vtm_theme.py <out folder>"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kinds import WEIGHT
out = sys.argv[1]
os.makedirs(out, exist_ok=True)

LIGHT = dict(
    land="#F7F5F0", water="#B4DCEB", waterline="#93C7DB", watertext="#2E7391", wood="#D5E8CE", grass="#E1EFD8", farm="#F1F2E2",
    built="#EFEBE4", industry="#EAE6EA", sand="#F6EBCB", wet="#D3E8E0", school="#ECE9F6", hospital="#FBE6E6", grave="#DBE7D6",
    apron="#E8E9EE", runway="#D3D6DE", building="#E6E0D7", buildingline="#D6CEC3",
    motorway="#F2A35E", motorwayc="#CF7F38", trunk="#F6BC74", trunkc="#D79848", primary="#FBD793", primaryc="#DDB565",
    secondary="#FFECB8", secondaryc="#DCC98C", minor="#FFFFFF", minorc="#DAD5CB", track="#B8A98A", path="#B59B86",
    rail="#8C8896", railin="#FFFFFF", metro="#8E83B8", ferry="#5C9DB8", border="#A35A68", border2="#B9A6B0",
    text="#2B2F33", halo="#FFFFFF", roadtext="#4A4F55", area="#5F666E", village="#3E444A", green="#3E7A45", poi="#4A5057", ref="#7A4A16", refbg="#FFFFFF")
DARK = dict(
    land="#12181B", water="#0B2B3B", waterline="#12435A", watertext="#6FB3CF", wood="#14281C", grass="#17291D", farm="#151D1B",
    built="#171E21", industry="#1A1D25", sand="#2A2718", wet="#102A28", school="#1B1F2E", hospital="#2A191E", grave="#18261E",
    apron="#1C2229", runway="#2B323B", building="#1F272B", buildingline="#2B353A",
    motorway="#9A6231", motorwayc="#3A2614", trunk="#87602F", trunkc="#33260F", primary="#6E5A34", primaryc="#29220F",
    secondary="#4F4A36", secondaryc="#1F1D13", minor="#2F383C", minorc="#0E1315", track="#4A4433", path="#5B4C40",
    rail="#6C6B7A", railin="#1A1F24", metro="#8A7FB5", ferry="#3E7C96", border="#A8606E", border2="#55474F",
    text="#EDF1F2", halo="#12181B", roadtext="#B9C1C5", area="#9AA5AB", village="#C9D1D4", green="#7FBF88", poi="#C4CCD0", ref="#F0C48A", refbg="#12181B")

# "Clear": white or black ground, strong roads and water, for the sun and for tired eyes
CLEAR_LIGHT = dict(LIGHT, land="#FFFFFF", water="#7CC4F5", waterline="#4E9FD6", watertext="#0B4F80", wood="#D2EFC6", grass="#E3F6DA", farm="#FFFFFF", built="#F5F3EF",
    motorway="#E8650A", motorwayc="#9A3F00", trunk="#F28A1C", trunkc="#A65300", primary="#FFB52E", primaryc="#A87400", secondary="#FFDD66", secondaryc="#A89030", minorc="#8E8A80",
    text="#000000", roadtext="#1E2226", area="#30363C", village="#14181C", poi="#1E2428")
CLEAR_DARK = dict(DARK, land="#080A0E", water="#0C406E", waterline="#1C6CAC", watertext="#9AD4FF", wood="#0C2412", grass="#0E2212", farm="#0A0D10", built="#101318",
    motorway="#FFAA3C", motorwayc="#5A3300", trunk="#F0962A", trunkc="#4E2C00", primary="#D9A53A", primaryc="#453000", secondary="#A08C4A", secondaryc="#2E280E", minor="#5C666E", minorc="#08090B",
    text="#FFFFFF", halo="#080A0E", roadtext="#E6EBEE", area="#C8D0D6", village="#F0F4F6", poi="#E6EBEE", refbg="#080A0E")
def grey(c, keep=("border", "metro")):
    """the same map without colours, calm under a coloured route"""
    def one(v):
        r, g, b = (int(v[i:i + 2], 16) for i in (1, 3, 5))
        y = round(.3 * r + .59 * g + .11 * b)
        return "#%02X%02X%02X" % (y, y, min(255, y + 3))
    return {k: v if k in keep else one(v) for k, v in c.items()}
GREY_LIGHT = dict(grey(LIGHT), land="#F1F2F4", water="#CDD2DA", waterline="#B2B8C2", motorway="#9A9FA8", motorwayc="#7C818A", trunk="#ABB0B8", trunkc="#8A8F98", primary="#BEC2C9", primaryc="#9A9FA8", watertext="#5C6470")
GREY_DARK = dict(grey(DARK), land="#1E2024", water="#30343C", waterline="#434852", motorway="#787C84", motorwayc="#2A2C31", trunk="#6A6E76", trunkc="#2A2C31", primary="#585C64", primaryc="#26282C", secondary="#484C53", secondaryc="#222428",
    minor="#383B41", minorc="#17191C", halo="#1E2024", refbg="#1E2024", watertext="#A0A8B4", built="#23262A", building="#2A2D32", buildingline="#363A40", farm="#202226", wood="#24282A", grass="#25292B")

ICON = {l.split("\t")[0]: l.split("\t")[1] for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "icons.tsv"), encoding="utf8") if l.strip()}
# From which zoom a kind is drawn: icon, and its name
FROM = dict(airport=(10, 11), train=(12, 13), metro=(14, 15), ghat=(13, 14), university=(14, 14), hospital=(15, 15), mall=(14, 15), bus_station=(14, 15),
            market=(14, 15), attraction=(14, 14), resort=(15, 15), beach=(13, 13), park=(15, 15), college=(15, 16), police=(15, 16), fuel=(15, 16),
            court=(15, 16), embassy=(15, 16), fire=(15, 16), shrine=(15, 15), historic=(15, 15), bus_stop=(16, 17), mosque=(16, 17), school=(16, 16), madrasa=(16, 16),
            hotel=(16, 16), clinic=(16, 16), bank=(16, 17), eidgah=(16, 17), temple=(16, 17), church=(16, 17), graveyard=(16, 17),
            pharmacy=(16, 17), government=(16, 16), cinema=(16, 16), sports=(15, 16), diagnostic=(16, 17), library=(16, 17))

def theme(c, dark):
    o = []
    w = o.append
    w(f'<?xml version="1.0" encoding="UTF-8"?>\n<rendertheme xmlns="http://opensciencemap.org/rendertheme" version="1" map-background="{c["land"]}">')
    def area(k, v, fill, zmin=0, line=None):
        l = f'<area fill="{fill}"/>' + (f'<line stroke="{line}" width="1" fix="true" cap="butt"/>' if line else "")
        w(f'<m e="way" k="{k}" v="{v}" zoom-min="{zmin}">{l}</m>')
    w(f'<m e="way" k="natural" v="nosea"><area fill="{c["land"]}"/></m>')
    w(f'<m e="way" k="natural" v="sea"><area fill="{c["water"]}"/></m>')
    area("landuse", "farmland|orchard", c["farm"], 13)
    area("landuse", "residential|commercial|retail", c["built"], 12)
    area("landuse", "industrial|military", c["industry"], 12)
    area("natural", "sand|beach", c["sand"])
    area("landuse", "forest", c["wood"])
    area("natural", "wood|scrub", c["wood"])
    area("natural", "wetland", c["wet"])
    area("natural", "grassland", c["grass"])
    area("landuse", "grass|meadow|recreation_ground", c["grass"])
    area("leisure", "park|garden|nature_reserve|golf_course|playground", c["grass"])
    area("leisure", "pitch|stadium|sports_centre", c["wood"])
    area("landuse", "education", c["school"])
    area("amenity", "school|college|university", c["school"])
    area("amenity", "hospital", c["hospital"])
    area("amenity", "grave_yard", c["grave"])
    area("landuse", "cemetery", c["grave"])
    area("landuse", "salt_pond|aquaculture|basin|reservoir", c["water"])
    area("aeroway", "aerodrome|apron", c["apron"], 11)
    w(f'<m e="way" k="natural" v="water|lake|pond"><area fill="{c["water"]}"/></m>')
    w(f'<m e="way" k="waterway" v="riverbank"><area fill="{c["water"]}"/></m>')
    w(f'<m e="way" k="leisure" v="swimming_pool"><area fill="{c["water"]}"/></m>')
    w(f'<m e="way" k="waterway" closed="no"><m k="waterway" v="river"><m zoom-min="9" zoom-max="10"><line stroke="{c["water"]}" width="0.6" fix="true"/></m><m zoom-min="11" zoom-max="11"><line stroke="{c["water"]}" width="0.9" fix="true"/></m><m zoom-min="12"><line stroke="{c["water"]}" width="1.3"/></m></m>'
      f'<m k="waterway" v="canal" zoom-min="12"><line stroke="{c["water"]}" width="0.8"/></m>'
      f'<m k="waterway" v="stream|drain|ditch" zoom-min="14"><line stroke="{c["water"]}" width="0.45"/></m></m>')
    w(f'<m e="way" k="building" zoom-min="15"><area fill="{c["building"]}" stroke="{c["buildingline"]}" stroke-width="1" fade="15"/></m>')
    w(f'<m e="way" k="aeroway" v="runway"><m zoom-max="12"><line stroke="{c["runway"]}" width="3" fix="true" cap="butt"/></m><m zoom-min="13"><line stroke="{c["runway"]}" width="4.5" cap="butt"/></m></m>')
    w(f'<m e="way" k="aeroway" v="taxiway" zoom-min="13"><line stroke="{c["runway"]}" width="1.6" cap="butt"/></m>')
    w(f'<m e="way" k="route" v="ferry"><line stroke="#00000000" stipple="8" stipple-stroke="{c["ferry"]}" stipple-width="1" width="1.6" fix="true" cap="butt"/></m>')
    # Borders
    w(f'<m e="way" k="admin_level" v="5" zoom-max="13"><line stroke="{c["border2"]}" width="1" fix="true" cap="butt"/></m>')
    w(f'<m e="way" k="admin_level" v="4"><line stroke="{c["border2"]}" width="1" fix="true" cap="butt"/></m>')
    w(f'<m e="way" k="admin_level" v="2"><line stroke="{c["border"]}" width="1.4" fix="true" cap="butt"/></m>')
    # Roads, small ones first
    w('<m e="way" k="highway">')
    w(f'<outline-layer id="cm" stroke="{c["motorwayc"]}" width="0.18"/><outline-layer id="ct" stroke="{c["trunkc"]}" width="0.18"/>'
      f'<outline-layer id="cp" stroke="{c["primaryc"]}" width="0.18"/><outline-layer id="cs" stroke="{c["secondaryc"]}" width="0.16"/><outline-layer id="cn" stroke="{c["minorc"]}" width="0.16"/>')
    sat = "#3F4A4F" if dark else "#CFC8BA"
    w(f'<m v="satellite" zoom-min="13" zoom-max="13"><line stroke="{sat}" width="0.7" fix="true"/></m><m v="satellite" zoom-min="14" zoom-max="15"><line stroke="{sat}" width="1.2" fix="true"/></m><m v="satellite" zoom-min="16"><line stroke="{sat}" width="0.6"/></m>')
    w(f'<m v="track|construction" zoom-min="14"><line stroke="#00000000" stipple="6" stipple-stroke="{c["track"]}" stipple-width="1" width="1.8" fix="true" cap="butt"/></m>')
    w(f'<m v="path|footway|bridleway|cycleway|steps" zoom-min="15"><line stroke="#00000000" stipple="4" stipple-stroke="{c["path"]}" stipple-width="1" width="1.6" fix="true" cap="butt"/></m>')
    def road(v, col, cas, width, zmin, thin=None):
        """thin: width in pixels while zoomed out"""
        if thin:
            for z0, z1, px in thin:
                w(f'<m v="{v}" zoom-min="{z0}" zoom-max="{z1}"><line stroke="{col}" width="{px}" fix="true"/></m>')
        w(f'<m v="{v}" zoom-min="{zmin}"><line outline="{cas}" stroke="{col}" width="{width}"/></m>')
    thinc = c["minorc"] if not dark else c["minor"]
    w(f'<m v="residential|unclassified|living_street|road" zoom-min="13" zoom-max="13"><line stroke="{thinc}" width="0.7" fix="true"/></m>')
    road("service|pedestrian", c["minor"], "cn", 0.55, 15)
    w(f'<m v="service|pedestrian" zoom-min="14" zoom-max="14"><line stroke="{thinc}" width="0.8" fix="true"/></m>')
    road("residential|unclassified|living_street|road", c["minor"], "cn", 0.9, 14)
    road("tertiary|tertiary_link", c["minor"] if not dark else "#3A4448", "cn", 1.35, 13, [(11, 12, 1)] if dark else None)
    if not dark:
        w(f'<m v="tertiary|tertiary_link" zoom-min="11" zoom-max="12"><line stroke="{c["minorc"]}" width="1" fix="true"/></m>')
    road("motorway_link|trunk_link", c["trunk"], "ct", 1.1, 12, [(11, 11, 1.2)])
    road("primary_link", c["primary"], "cp", 1.1, 12)
    road("secondary|secondary_link", c["secondary"], "cs", 1.45, 12, [(9, 10, 1.3), (11, 11, 2)] if dark else None)
    if not dark:
        w(f'<m v="secondary|secondary_link" zoom-max="11"><line stroke="{c["secondaryc"]}" width="1.1" fix="true"/></m>')
    road("primary", c["primary"], "cp", 1.75, 11, [(8, 10, 2)] if dark else None)
    if not dark:
        w(f'<m v="primary" zoom-max="10"><line stroke="{c["primaryc"]}" width="1.4" fix="true"/></m>')
    road("trunk", c["trunk"], "ct", 1.9, 11, [(5, 8, 1.3), (9, 10, 1.8)])
    road("motorway", c["motorway"], "cm", 2.0, 11, [(5, 8, 1.5), (9, 10, 2.1)])
    w('</m>')
    # Railways above the roads
    w(f'<m e="way" k="railway" v="rail|narrow_gauge"><m zoom-max="10"><line stroke="{c["rail"]}" width="0.8" fix="true" cap="butt"/></m><m zoom-min="11" zoom-max="12"><line stroke="{c["rail"]}" width="1.1" fix="true" cap="butt"/></m>'
      f'<m zoom-min="13"><line stroke="{c["rail"]}" width="2.2" fix="true" cap="butt"/><line stroke="{c["rail"]}" stipple="12" stipple-stroke="{c["railin"]}" stipple-width="0.7" width="1.5" fix="true" cap="butt"/></m></m>')
    w(f'<m e="way" k="railway" v="disused" zoom-min="15"><line stroke="{c["rail"]}" width="1" fix="true" cap="butt"/></m>')
    w(f'<m e="way" k="railway" v="platform" zoom-min="15"><area fill="{c["runway"]}"/></m>')
    w(f'<m e="way" k="railway" v="subway|light_rail"><m zoom-min="12" zoom-max="13"><line stroke="{c["metro"]}" width="1" fix="true"/></m><m zoom-min="14"><line stroke="{c["metro"]}" width="1.5" fix="true"/></m></m>')
    # Names on lines
    def rt(size, col=None, pr=20):
        return f'<text k="name" size="{size}" fill="{col or c["roadtext"]}" stroke="{c["halo"]}" stroke-width="3" priority="{pr}"/>'
    w(f'<m e="way" k="highway"><m v="motorway|trunk|primary" zoom-min="13">{rt(12, pr=14)}</m><m v="secondary|tertiary" zoom-min="14">{rt(12, pr=16)}</m>'
      f'<m v="residential|unclassified|living_street|pedestrian|service|road" zoom-min="16">{rt(11, pr=22)}</m>'
      f'<m v="motorway|trunk|primary" zoom-min="9" zoom-max="14"><caption k="ref" size="10" font-style="bold" fill="{c["ref"]}" stroke="{c["refbg"]}" stroke-width="4" priority="18"/></m>'
      f'<m v="secondary" zoom-min="12" zoom-max="14"><caption k="ref" size="9" fill="{c["ref"]}" stroke="{c["refbg"]}" stroke-width="4" priority="24"/></m></m>')
    w(f'<m e="way" k="waterway" v="river|canal" zoom-min="11">{rt(12, c["watertext"], 15)}</m>')
    w(f'<m e="way" k="natural" v="water" zoom-min="13"><caption k="name" size="12" fill="{c["watertext"]}" stroke="{c["halo"]}" stroke-width="2" priority="21" area-size="0.03"/></m>')
    w(f'<m e="way" k="route" v="ferry" zoom-min="13">{rt(11, c["watertext"], 24)}</m>')
    # Settlements
    def place(v, z0, z1, size, col, pr, bold=False):
        w(f'<m e="node" k="poi" v="{v}" zoom-min="{z0}" zoom-max="{z1}"><caption k="name" size="{size}" fill="{col}" stroke="{c["halo"]}" stroke-width="3.5" priority="{pr}"{" font-style=\"bold\"" if bold else ""}/></m>')
    place("city", 6, 8, 13, c["text"], 1, True); place("city", 9, 11, 17, c["text"], 1, True); place("city", 12, 14, 20, c["text"], 2, True)
    place("town", 9, 10, 12, c["text"], 4); place("town", 11, 12, 14, c["text"], 4, True); place("town", 13, 15, 17, c["text"], 4, True)
    place("island", 13, 15, 13, c["village"], 8)
    place("area", 12, 13, 12, c["area"], 9, True); place("area", 14, 17, 14, c["area"], 8, True)
    place("village", 12, 13, 11, c["village"], 12); place("village", 14, 17, 14, c["village"], 9)
    place("locality", 14, 17, 11, c["area"], 19); place("airfield", 15, 18, 11, c["area"], 19)
    # Places with an icon: the important ones first
    for k in sorted(ICON, key=lambda k: -WEIGHT.get(k, 20)):
        zi, zn = FROM.get(k, (17, 17))
        pr = 10 + round((100 - WEIGHT.get(k, 20)) / 8)
        w(f'<m e="node" k="poi" v="{k}" zoom-min="{zi}">')
        for z in range(zi - 1, 19):
            w(f'<m k="show" v="{z}" zoom-min="{max(z, zi)}"><symbol src="assets:icons/{k}.svg" symbol-width="{21 if WEIGHT.get(k, 20) >= 50 else 18}"/>'
              f'<m zoom-min="{max(z, zn)}"><caption k="name" dy="-17" size="11" fill="{ICON[k] if not dark else c["poi"]}" stroke="{c["halo"]}" stroke-width="3" priority="{pr}"/></m></m>')
        w('</m>')
    w('</rendertheme>')
    return "\n".join(o)

for n, c in (("light", LIGHT), ("dark", DARK), ("clear-light", CLEAR_LIGHT), ("clear-dark", CLEAR_DARK), ("grey-light", GREY_LIGHT), ("grey-dark", GREY_DARK)):
    open(f"{out}/{n}.xml", "w", encoding="utf8").write(theme(c, n.endswith("dark")))
