#!/bin/bash
# Builds the whole offline map in the current folder from bd.pbf, land.gpkg, geonames-BD.zip and bgd-ADM4.geojson.
# Needs osmium-tool, osmosis with the mapsforge map writer (OSMOSIS=path), and Python with osmium numpy scipy shapely pyarrow.
set -e
S=$(cd "$(dirname "$0")" && pwd)
export JAVACMD_OPTIONS=-Xmx${HEAP:-9g} JAVA_OPTS=-Xmx${HEAP:-9g}
Q="--overwrite --no-progress"
unzip -oq geonames-BD.zip BD.txt
[ -s overture.parquet ] || python3 "$S/overture.py" overture.parquet
mkdir -p w
osmium tags-filter -i bd.pbf wr/building 'n/*' -o noB.pbf $Q
osmium tags-filter noB.pbf w/highway w/railway w/route=ferry nwr/aeroway nwr/natural nwr/landuse nwr/leisure nwr/amenity nwr/waterway nwr/water wr/boundary=administrative -o base.pbf $Q
osmium tags-filter bd.pbf w/highway w/route=ferry r/type=restriction n/highway=traffic_signals n/railway=level_crossing n/barrier -o hw.pbf $Q
python3 "$S/satroads.py" hw.pbf msroads-bgd.tsv.gz ms.pbf
osmium merge hw.pbf ms.pbf -o hwms.pbf $Q
python3 "$S/build_graph.py" hwms.pbf bd.graph & G=$!
python3 "$S/mapbase.py" base.pbf land.gpkg shapes.pbf & M=$!
python3 "$S/prepare.py" bd.pbf w overture.parquet BD.txt bgd-ADM4.geojson
wait $G; wait $M
python3 "$S/points.py" w pts.pbf
python3 "$S/build_places.py" w bd.places
osmium cat -t node -t way base.pbf -o nr0.pbf $Q
python3 "$S/ponds.py" nr0.pbf nr.pbf
osmium merge nr.pbf pts.pbf ms.pbf shapes.pbf -o roads.pbf $Q
python3 "$S/make_mapping.py" roads > roads.xml
"$OSMOSIS" -q --rbf roads.pbf --mapfile-writer file=bd.map bbox=20.55,88.00,26.65,92.70 type=ram preferred-languages=bn,en \
  tag-conf-file="$PWD/roads.xml" zoom-interval-conf=7,0,8,10,9,11,13,12,13,15,14,21 threads=3 comment="BD Map" skip-invalid-relations=true progress-logs=false 2>&1 | tail -5
ls -la bd.map bd.graph bd.places
test "$(stat -c %s bd.map)" -gt 120000000; test "$(stat -c %s bd.graph)" -gt 60000000; test "$(stat -c %s bd.places)" -gt 50000000
DATE=$(osmium fileinfo -g header.option.osmosis_replication_timestamp bd.pbf | cut -c1-10)
python3 "$S/pack.py" "$(cat "$S/VERSION")" "${DATE:-$(date -u +%F)}" . out
