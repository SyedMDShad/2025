#!/bin/bash
mkdir -p out; cd out
UA="Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36"
get(){ n=$1; u=$2; c=$(curl -sL -m 30 -A "$UA" -o "$n.json" -w "%{http_code} %{size_download}" "$u"); echo "$c $n $u" | tee -a _index.txt; }
E=https://site.api.espn.com/apis
get cri_sum_test "$E/site/v2/sports/cricket/24484/summary?event=1525667"
get cri_sum_t20w "$E/site/v2/sports/cricket/24465/summary?event=1539521"
get cri_hdr_now "$E/v2/scoreboard/header?sport=cricket&lang=en&region=in"
LIVE=$(jq -r '[.sports[0].leagues[] as $l | $l.events[]? | select(.status=="in") | "\($l.id) \(.id)"][0] // empty' cri_hdr_now.json)
if [ -n "$LIVE" ]; then set -- $LIVE; get cri_sum_live "$E/site/v2/sports/cricket/$1/summary?event=$2"; fi
get cri_std_test "$E/v2/sports/cricket/24484/standings"
get soc_hdr_now "$E/v2/scoreboard/header?sport=soccer&lang=en&region=in"
