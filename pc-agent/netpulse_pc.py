#!/usr/bin/env python3
"""
Developed by Syed MD Shad | Shad.Linux@Gmail.Com | +8801756684429
NetPulse PC agent: records daily network usage of this computer forever and
syncs it to your private GitHub repo (data/<device>.json), same format as the phone app.

  pip install psutil
  python netpulse_pc.py setup     # asks repo, token, device name
  python netpulse_pc.py run       # keeps running, samples every 30s, pushes every 30 min
  python netpulse_pc.py once      # one sample + push, for cron/launchd/Task Scheduler
"""
import base64, datetime, json, os, re, socket, sys, time, urllib.error, urllib.request

try:
    import psutil
except ImportError:
    sys.exit("Please run: pip install psutil")

DIR = os.path.join(os.path.expanduser("~"), ".netpulse")
CFG = os.path.join(DIR, "config.json")
STATE = os.path.join(DIR, "state.json")
SKIP = re.compile(r"^(lo\d*|loopback.*|docker.*|veth.*|br-.*|utun\d+|awdl\d+|llw\d+|gif\d+|stf\d+|anpi\d+|bridge\d+)$", re.I)


def load(path, default):
    try:
        with open(path) as f:
            return json.load(f)
    except Exception:
        return default


def save(path, data):
    os.makedirs(DIR, exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w") as f:
        json.dump(data, f)
    os.replace(tmp, path)


def total_bytes():
    t = 0
    for name, c in psutil.net_io_counters(pernic=True).items():
        if SKIP.match(name):
            continue
        t += c.bytes_sent + c.bytes_recv
    return t


def sample(state):
    now = total_bytes()
    last = state.get("last")
    if last is not None:
        delta = now - last if now >= last else now  # counter reset after reboot
        day = datetime.date.today().isoformat()
        d = state.setdefault("daily", {}).setdefault(day, [0, 0])
        d[1] += max(delta, 0)
    state["last"] = now
    return state


def api(method, url, token, body=None):
    req = urllib.request.Request(url, method=method, data=json.dumps(body).encode() if body else None)
    req.add_header("Authorization", "Bearer " + token)
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "netpulse-pc")
    if body:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read() or b"{}")
        except Exception:
            return e.code, {}


def ensure_repo(cfg):
    if cfg.get("repo"):
        return cfg["repo"]
    code, me = api("GET", "https://api.github.com/user", cfg["token"])
    if code != 200:
        raise RuntimeError("token rejected (%s)" % code)
    repo = me["login"] + "/netpulse-data"
    code, _ = api("GET", "https://api.github.com/repos/" + repo, cfg["token"])
    if code == 404:
        code, res = api("POST", "https://api.github.com/user/repos", cfg["token"],
                        {"name": "netpulse-data", "private": True, "auto_init": True, "description": "NetPulse usage data (private)"})
        if code not in (200, 201):
            raise RuntimeError("could not create repo: %s %s" % (code, str(res)[:100]))
    cfg["repo"] = repo
    save(CFG, cfg)
    return repo


def push(cfg, state):
    try:
        ensure_repo(cfg)
    except Exception as e:
        return False, str(e)
    device = cfg["device"]
    fname = re.sub(r"[^A-Za-z0-9_-]", "_", device) + ".json"
    url = "https://api.github.com/repos/%s/contents/data/%s" % (cfg["repo"], fname)
    code, cur = api("GET", url, cfg["token"])
    remote_daily = {}
    sha = None
    if code == 200:
        sha = cur.get("sha")
        try:
            remote_daily = json.loads(base64.b64decode(cur["content"]).decode()).get("daily", {})
        except Exception:
            pass
    merged = dict(remote_daily)  # never lose history: keep max per day
    for day, v in state.get("daily", {}).items():
        old = merged.get(day, [0, 0])
        merged[day] = [max(old[0], v[0]), max(old[1], v[1])]
    payload = {"device": device, "kind": "pc", "updated": int(time.time() * 1000), "daily": merged}
    body = {"message": "sync " + device, "content": base64.b64encode(json.dumps(payload).encode()).decode()}
    if sha:
        body["sha"] = sha
    code, res = api("PUT", url, cfg["token"], body)
    if code in (200, 201):
        # adopt merged history so reinstall of the agent restores it
        state["daily"] = merged
        return True, "pushed"
    return False, "push failed %s %s" % (code, str(res)[:120])


def setup():
    os.makedirs(DIR, exist_ok=True)
    cfg = load(CFG, {})
    print("Create a token at: https://github.com/settings/tokens/new?scopes=repo&description=NetPulse")
    cfg["token"] = input("Paste GitHub token [keep]: ").strip() or cfg.get("token", "")
    cfg["device"] = input("Device name [%s]: " % cfg.get("device", socket.gethostname())).strip() or cfg.get("device", socket.gethostname())
    save(CFG, cfg)
    print("Saved to", CFG)


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "run"
    if cmd == "setup":
        return setup()
    cfg = load(CFG, {})
    if not cfg.get("token"):
        sys.exit("Run: python netpulse_pc.py setup")
    state = load(STATE, {})
    if cmd == "once":
        state = sample(state)
        ok, msg = push(cfg, state)
        save(STATE, state)
        print(msg)
        return
    last_push = 0
    print("NetPulse PC agent running for", cfg["device"], "- Ctrl+C to stop")
    while True:
        state = sample(state)
        save(STATE, state)
        if time.time() - last_push > 1800:
            ok, msg = push(cfg, state)
            print(time.strftime("%H:%M:%S"), msg)
            save(STATE, state)
            if ok:
                last_push = time.time()
        time.sleep(30)


if __name__ == "__main__":
    main()
