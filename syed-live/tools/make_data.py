#!/usr/bin/env python3
"""Builds the SYED Live channel list from the public iptv-org database and the Radio Browser directory.

Only channels that iptv-org lists as publicly and freely available are kept. Adult channels, closed channels
and anything on iptv-org's blocklist (for example takedown requests) are dropped. With --check every stream
is opened once, and the result is saved as "ok", so the app can show working channels first.

Usage: make_data.py OUT_DIR [--check]
"""
import concurrent.futures as cf
import json
import os
import sys
import time
import urllib.parse
import urllib.request

API = "https://iptv-org.github.io/api/"
UA = "Mozilla/5.0 (Linux; Android 15) SYEDLive/1.0"
RADIO_SERVERS = ["de1.api.radio-browser.info", "de2.api.radio-browser.info", "fi1.api.radio-browser.info",
                 "nl1.api.radio-browser.info", "at1.api.radio-browser.info"]


# Free sports: channels whose own broadcaster gives this stream away (state TV, club and league channels, and the
# broadcaster's own free ad-paid channel). Only the listed hosts count, so a copy on another server never gets in.
# Left out on purpose: pay channels (beIN Sports 1-8, ESPN, Eurosport, Sky, Star ...) and betting or poker channels.
# To add one: "iptv-org channel id": "text the stream's host must contain | another". The order here is the order in the app.
FREE_SPORTS = {
    "WillowSports.us": "amagi.tv", "CricketGold.au": "sofast.tv", "FIFAPlus.uk": "wurl.com", "FIFAPlusWomen.uk": "wurl.com",
    "beINSPORTSXTRA.us": "amagi.tv", "beINSPORTSXTRAenEspanol.us": "amagi.tv", "RealMadridTVEnglish.es": "rmtv.akamaized.net",
    "RealMadridTV.es": "rmtv.akamaized.net", "CBSSportsGolazoNetwork.us": "dai.google.com", "CBSSportsHQ.us": "cbsivideo.com",
    "F1Channel.ie": "amagi.tv", "RedBullTV.at": "redbull.com|rbmn-live.akamaized.net|wurl.com", "RallyTV.us": "rally-tv-live.akamaized.net",
    "TennisChannel2.us": "amagi.tv", "TennisChannel.us": "amagi.tv", "EurovisionSport.uk": "amagi.tv", "NBCSportsNOW.us": "nbcuni.com",
    "NBATV.us": "amagi.tv", "NFLChannel.us": "akamaized.net", "MLB.us": "akamaized.net", "NHLNetwork.us": "amagi.tv",
    "PGATour.us": "akamaized.net", "TyCSports.ar": "amagi.tv", "Sportitalia.it": "amagi.tv", "SportitaliaSolocalcio.it": "amagi.tv",
    "Teledeporte.es": "rtve.es", "TRTSporYildiz.tr": "trt.daioncdn.net", "TRTSpor.tr": "trt.daioncdn.net", "HTSporTV.tr": "ciner.daioncdn.net",
    "TVRSport.ro": "tvr-sport.lg.mncdn.com", "ORFSportPlus.at": "ors.at", "Esport3.es": "3catdirectes.cat",
    "SanMarinoRTVSport.sm": "d2hrvno5bw6tg2.cloudfront.net", "RealitateaSportiva.ro": "realitatea.net", "QazSport.kz": "qazcdn.com",
    "MNBSport.mn": "mnb.mn", "AlIraqiaSport.iq": "imn-live.esite-lab.com", "JordanSport.jo": "jrtv-live.ercdn.net",
    "KTVSport.kw": "mangomolo.com", "KTVSportPlus.kw": "mangomolo.com", "OmanSportsTV.om": "mgmlcdn.com",
    "BahrainSports1.bh": "5c7b683162943.streamlock.net", "BahrainSports2.bh": "5c7b683162943.streamlock.net",
    "Africa24Sport.fr": "infomaniak.com", "TraceSportStars.fr": "amagi.tv|trace.plus", "talkSPORT.uk": "wurl.com",
    "PFLMMA.us": "wurl.com", "GloryKickboxing.us": "wurl.com", "MMATVcom.ru": "sofast.tv", "SwerveCombat.us": "frequency.stream",
    "FloRacing.us": "amagi.tv", "FloHockey.us": "amagi.tv", "RacerNetwork.us": "amagi.tv", "RacerSelect.us": "amagi.tv",
    "RACERInternational.pl": "amagi.tv", "ACISportTV.it": "multistream.it", "MonsterJam.us": "wurl.com", "FUELTV.pt": "amagi.tv",
    "InTrouble.nl": "amagi.tv", "WorldofFreesports.de": "amagi.tv", "MoreThanSportsTV.de": "iptv-playoutcenter.de",
    "Unbeaten.us": "amagi.tv", "Stadium.us": "transmit.live", "FuboSportsNetwork.us": "wurlfubo.global.transmit.live",
    "ACCDigitalNetwork.us": "amagi.tv", "Pac12Insider.us": "amagi.tv", "PBRRidePass.us": "amagi.tv",
    "Strongman.us": "wurl.tv", "StrongmanChampionsLeague.uk": "wurl.tv", "BilliardTV.us": "akamaized.net", "KozoomTV.fr": "sofast.tv",
    "PickleballTV.us": "amagi.tv", "PickleballNow.in": "vgcdn.net", "ACLCornholeTV.us": "otteravision.com",
    "HorseTV.it": "sofast.tv", "NauticalChannel.it": "sofast.tv",
}


def free_sports(channels):
    """The FREE_SPORTS channels, each with only the streams that come from its broadcaster."""
    by_id = {c["id"]: c for c in channels}
    out = []
    for cid, hosts in FREE_SPORTS.items():
        c = by_id.get(cid)
        if not c:
            print("free sports: not in the list now:", cid)
            continue
        good = [s for s in c["s"] if any(h in urllib.parse.urlparse(s["u"]).netloc for h in hosts.split("|"))]
        if good:
            out.append(dict(c, s=good))
    print("free sports:", len(out), "working:", sum(any(s.get("ok", 1) for s in c["s"]) for c in out))
    return out


def get_json(url, tries=4):
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=90) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception as e:  # noqa
            last = e
            time.sleep(5 * (i + 1))
    raise RuntimeError("could not read %s: %s" % (url, last))


def opt_json(name):
    try:
        return get_json(API + name)
    except Exception as e:  # noqa
        print("warning:", e)
        return []


def check_stream(s):
    """True when the stream answers with something that looks like video or audio."""
    headers = {"User-Agent": s.get("a") or UA}
    if s.get("r"):
        headers["Referer"] = s["r"]
    try:
        req = urllib.request.Request(s["u"], headers=headers)
        with urllib.request.urlopen(req, timeout=10) as r:
            if r.status >= 400:
                return False
            head = r.read(2048)
            ctype = (r.headers.get("Content-Type") or "").lower()
            if head.lstrip().startswith(b"#EXTM3U") or head.lstrip().startswith(b"<MPD") or b"<MPD" in head[:600]:
                return True
            if any(k in ctype for k in ("mpegurl", "video", "audio", "octet-stream", "dash", "mp2t")):
                return len(head) > 0
            return False
    except Exception:  # noqa
        return False


def build_tv(check):
    channels = get_json(API + "channels.json")
    streams = get_json(API + "streams.json")
    blocklist = opt_json("blocklist.json")
    categories = opt_json("categories.json")
    countries = opt_json("countries.json")
    logos = opt_json("logos.json")
    blocked = {b.get("channel") for b in blocklist}

    logo_of = {}
    for l in logos:
        ch = l.get("channel")
        if not ch or not l.get("url"):
            continue
        if l.get("feed"):  # prefer the channel's main logo
            logo_of.setdefault(ch, l["url"])
        else:
            logo_of[ch] = l["url"]

    keep = {}
    for c in channels:
        cid = c.get("id")
        if not cid or cid in blocked or c.get("is_nsfw") or c.get("closed"):
            continue
        cats = [x for x in (c.get("categories") or []) if x != "xxx"]
        if "xxx" in (c.get("categories") or []):
            continue
        keep[cid] = {
            "id": cid,
            "n": c.get("name") or cid,
            "c": (c.get("country") or "").upper(),
            "k": cats,
            "l": c.get("logo") or logo_of.get(cid, ""),
            "s": [],
        }

    for s in streams:
        cid = s.get("channel")
        url = s.get("url") or ""
        if not cid or cid not in keep or not url.startswith("http"):
            continue
        st = {"u": url}
        ref = s.get("referrer") or s.get("http_referrer")
        ua = s.get("user_agent")
        if ref:
            st["r"] = ref
        if ua:
            st["a"] = ua
        q = s.get("quality") or ""
        if q:
            st["q"] = q
        label = (s.get("label") or "").lower()
        if "geo" in label:
            st["g"] = 1
        if "24/7" in label:
            st["p"] = 1  # part time
        if not any(x["u"] == url for x in keep[cid]["s"]):
            keep[cid]["s"].append(st)

    out = [c for c in keep.values() if c["s"]]

    if check:
        flat = [s for c in out for s in c["s"]]
        print("checking", len(flat), "streams")
        t0 = time.time()
        with cf.ThreadPoolExecutor(max_workers=96) as ex:
            for s, ok in zip(flat, ex.map(check_stream, flat)):
                s["ok"] = 1 if ok else 0
        print("checked in %.0fs, working %d" % (time.time() - t0, sum(s["ok"] for s in flat)))
        for c in out:
            c["s"].sort(key=lambda s: -s.get("ok", 0))

    used_countries = {c["c"] for c in out}
    used_cats = {k for c in out for k in c["k"]}
    out.sort(key=lambda c: (c["c"] != "BD", c["n"].lower()))
    return {
        "sports": free_sports(out),
        "channels": out,
        "countries": [{"code": x["code"], "name": x["name"], "flag": x.get("flag", "")}
                      for x in countries if x.get("code") in used_countries],
        "categories": [{"id": x["id"], "name": x["name"]} for x in categories if x.get("id") in used_cats],
        "checked": 1 if check else 0,
    }


def radio(path):
    for host in RADIO_SERVERS:
        try:
            return get_json("https://%s/json/%s" % (host, path), tries=2)
        except Exception as e:  # noqa
            print("radio server failed", host, e)
    return []


def slim_station(s):
    return {k: s.get(k, "") for k in ("stationuuid", "name", "url_resolved", "favicon", "countrycode", "country",
                                      "tags", "codec", "bitrate", "language")}


def main():
    out_dir = sys.argv[1]
    check = "--check" in sys.argv
    os.makedirs(out_dir, exist_ok=True)
    tv = build_tv(check)
    now = int(time.time())
    tv["version"] = now
    with open(os.path.join(out_dir, "channels.json"), "w", encoding="utf-8") as f:
        json.dump(tv, f, ensure_ascii=False, separators=(",", ":"))
    print("channels:", len(tv["channels"]), "BD:", sum(1 for c in tv["channels"] if c["c"] == "BD"))

    bd = radio("stations/bycountrycodeexact/BD?hidebroken=true&order=clickcount&reverse=true&limit=300")
    top = radio("stations/topclick/150?hidebroken=true")
    radio_out = {"version": now, "bd": [slim_station(s) for s in bd], "top": [slim_station(s) for s in top]}
    with open(os.path.join(out_dir, "radio.json"), "w", encoding="utf-8") as f:
        json.dump(radio_out, f, ensure_ascii=False, separators=(",", ":"))
    print("radio BD:", len(radio_out["bd"]), "top:", len(radio_out["top"]))
    if len(tv["channels"]) < 500:
        sys.exit("too few channels, something is wrong")


if __name__ == "__main__":
    main()
