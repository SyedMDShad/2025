#!/bin/bash
# Fetch sample JSON from free public score feeds so the app parsers match real data.
mkdir -p out; cd out
UA="Mozilla/5.0 (Linux; Android 14; SM-S938B) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36"
get(){ n=$1; u=$2; c=$(curl -sL -m 30 -A "$UA" -o "$n.json" -w "%{http_code} %{size_download}" "$u"); echo "$c $n $u" | tee -a _index.txt; }
E=https://site.api.espn.com/apis
get hdr_cricket "$E/v2/scoreboard/header?sport=cricket&lang=en&region=in"
get hdr_soccer "$E/v2/scoreboard/header?sport=soccer&lang=en&region=gb"
get soc_eng1 "$E/site/v2/sports/soccer/eng.1/scoreboard"
get soc_all "$E/site/v2/sports/soccer/all/scoreboard"
get soc_ucl "$E/site/v2/sports/soccer/uefa.champions/scoreboard"
get soc_eng1_range "$E/site/v2/sports/soccer/eng.1/scoreboard?dates=20261210-20261224"
get soc_std "$E/v2/sports/soccer/eng.1/standings"
get soc_teams "$E/site/v2/sports/soccer/eng.1/teams"
get soc_leagues "$E/site/v2/sports/soccer/leagues"
EID=$(jq -r '[.events[]|select(.status.type.state!="pre")][0].id // .events[0].id' soc_eng1_range.json 2>/dev/null)
get soc_summary "$E/site/v2/sports/soccer/eng.1/summary?event=$EID"
TID=$(jq -r '.sports[0].leagues[0].teams[0].team.id' soc_teams.json 2>/dev/null)
get soc_team_sched "$E/site/v2/sports/soccer/eng.1/teams/$TID/schedule"
get soc_team_sched_fix "$E/site/v2/sports/soccer/eng.1/teams/$TID/schedule?fixture=true"
# cricket: find league ids and events from header
jq -r '.sports[0].leagues[]? | "\(.id) \(.slug) \(.name)"' hdr_cricket.json | tee cricket_leagues.txt
LG=$(jq -r '.sports[0].leagues[0].id' hdr_cricket.json); EV=$(jq -r '.sports[0].leagues[0].events[0].id' hdr_cricket.json)
get cri_scoreboard "$E/site/v2/sports/cricket/$LG/scoreboard"
get cri_summary "$E/site/v2/sports/cricket/$LG/summary?event=$EV"
get cri_web_summary "https://site.web.api.espn.com/apis/site/v2/sports/cricket/$LG/summary?event=$EV"
# a live/finished one if any
EV2=$(jq -r '[.sports[0].leagues[].events[]|select(.status=="in")][0].id // empty' hdr_cricket.json)
LG2=$(jq -r '[.sports[0].leagues[]|select(any(.events[];.status=="in"))][0].id // empty' hdr_cricket.json)
[ -n "$EV2" ] && get cri_summary_live "$E/site/v2/sports/cricket/$LG2/summary?event=$EV2"
EV3=$(jq -r '[.sports[0].leagues[].events[]|select(.status=="post")][0].id // empty' hdr_cricket.json)
LG3=$(jq -r '[.sports[0].leagues[]|select(any(.events[];.status=="post"))][0].id // empty' hdr_cricket.json)
[ -n "$EV3" ] && get cri_summary_post "$E/site/v2/sports/cricket/$LG3/summary?event=$EV3"
get cri_scoreboard_lg3 "$E/site/v2/sports/cricket/$LG3/scoreboard"
get cri_scoreboard_dates "$E/site/v2/sports/cricket/scoreboard?dates=20261216"
get cri_web_header "https://site.web.api.espn.com/apis/v2/scoreboard/header?sport=cricket"
get cinfo_current "https://hs-consumer-api.espncricinfo.com/v1/pages/matches/current?lang=en&latest=true"
get tsdb_next "https://www.thesportsdb.com/api/v1/json/3/eventsnextleague.php?id=4328"
get tsdb_table "https://www.thesportsdb.com/api/v1/json/3/lookuptable.php?l=4328&s=2026-2027"
get tsdb_search "https://www.thesportsdb.com/api/v1/json/3/searchteams.php?t=Bangladesh"
for f in *.json; do s=$(stat -c%s "$f"); if [ "$s" -gt 2500000 ]; then head -c 2500000 "$f" > t && mv t "$f"; fi; done
