"""Writes the mapsforge tag mapping (which tags are kept, from which zoom) for the two map files.

make_mapping.py roads|buildings > mapping.xml
"""
import sys

from kinds import KINDS

WAYS = """
highway motorway 6|highway motorway_link 11|highway trunk 6|highway trunk_link 11|highway primary 8|highway primary_link 12
highway secondary 9|highway secondary_link 12|highway tertiary 11|highway satellite 13|highway tertiary_link 13|highway unclassified 12
highway residential 12|highway living_street 13|highway road 13|highway service 14|highway track 13|highway path 14
highway footway 15|highway pedestrian 14|highway cycleway 15|highway steps 16|highway construction 14|highway bridleway 15
bridge yes 13|tunnel yes 13|oneway yes 16|oneway -1 16
railway rail 8|railway narrow_gauge 12|railway subway 12|railway light_rail 12|railway platform 15|railway disused 15
route ferry 10|aeroway runway 11|aeroway taxiway 13|aeroway apron 13|aeroway aerodrome 12
natural sea 0|natural nosea 0|natural coastline 0|natural water 9|natural lake 12|natural pond 13|natural wood 10|natural wetland 12|natural beach 12
natural sand 13|natural scrub 13|natural grassland 13|water river 8|water lake 10
waterway river 8|waterway riverbank 8|waterway canal 12|waterway stream 14|waterway drain 15|waterway ditch 16|waterway dam 13
landuse forest 9|landuse residential 12|landuse industrial 12|landuse commercial 13|landuse retail 13|landuse military 12
landuse cemetery 14|landuse grass 14|landuse recreation_ground 14|landuse orchard 13|landuse farmland 13|landuse basin 13
landuse reservoir 11|landuse education 14|landuse religious 14|landuse salt_pond 13|landuse aquaculture 13|landuse meadow 14
leisure park 12|leisure garden 14|leisure pitch 15|leisure stadium 14|leisure nature_reserve 11|leisure playground 15
leisure swimming_pool 16|leisure golf_course 13|leisure sports_centre 15
amenity school 14|amenity college 14|amenity university 13|amenity hospital 14|amenity grave_yard 15|amenity marketplace 15
admin_level 2 0|admin_level 4 7|admin_level 5 9|admin_level 6 12
"""


def main():
    out = ['<?xml version="1.0" encoding="UTF-8"?>',
           '<tag-mapping xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" default-zoom-appear="16" '
           'profile-name="bdmap" xmlns="http://mapsforge.org/tag-mapping">']
    if sys.argv[1] == "buildings":
        out += ['<ways><osm-tag key="building" value="yes" zoom-appear="15"/></ways>']
    else:
        out.append("<pois>")
        out += ['<osm-tag key="poi" value="%s" renderable="false"/>' % k for k in KINDS.values()
                if k not in ("road", "river", "lake", "address", "forest")]
        out += ['<osm-tag key="show" value="%d" zoom-appear="%d"/>' % (z, z) for z in range(6, 19)]
        out.append("</pois><ways>")
        for item in WAYS.replace("\n", "|").split("|"):
            if item.strip():
                k, v, z = item.split()
                out.append('<osm-tag key="%s" value="%s" zoom-appear="%s"/>' % (k, v, z))
        out.append("</ways>")
    out.append("</tag-mapping>")
    print("\n".join(x for x in out if x))


main()
