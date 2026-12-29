#!/bin/bash
# run.sh <bd.graph> <out.json>  Needs kotlinc and java. Four runs side by side, about a minute.
S=$(cd "$(dirname "$0")" && pwd); T=$(mktemp -d)
kotlinc "$S"/../../app/src/main/java/bd/shad/map/route/*.kt "$S/Main.kt" -include-runtime -d "$T/r.jar"
for i in 0 1 2 3; do java -Xmx3g -cp "$T/r.jar" MainKt "$1" "$S/towns.tsv" $i 4 > "$T/$i.tsv" & done; wait
python3 "$S/pack.py" "$S/towns.tsv" "$2" "$T"/?.tsv
