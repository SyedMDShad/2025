#!/usr/bin/env python3
"""PC remote: status, files inside one shared folder, and fixed power actions. No shell access."""
import json, platform, shutil, subprocess, sys, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from common import Base, load_config, serve  # noqa: E402

CFG = load_config(HERE / "config.json", {"host": "0.0.0.0", "port": 8765, "token": "", "share": str(Path.home() / "RemoteShare"), "allow_power": True})
SHARE = Path(CFG["share"]).expanduser().resolve()
SHARE.mkdir(parents=True, exist_ok=True)
MAX_UPLOAD = 2 * 1024**3

POWER = {
    "Windows": {"lock": ["rundll32.exe", "user32.dll,LockWorkStation"], "sleep": [sys.executable, "-c", "import ctypes; ctypes.windll.powrprof.SetSuspendState(0, 0, 0)"],
                "restart": ["shutdown", "/r", "/t", "5"], "shutdown": ["shutdown", "/s", "/t", "5"]},
    "Darwin": {"lock": ["osascript", "-e", 'tell application "System Events" to keystroke "q" using {control down, command down}'], "sleep": ["pmset", "sleepnow"],
               "restart": ["osascript", "-e", 'tell application "System Events" to restart'],
               "shutdown": ["osascript", "-e", 'tell application "System Events" to shut down']},
    "Linux": {"lock": ["loginctl", "lock-session"], "sleep": ["systemctl", "suspend"], "restart": ["systemctl", "reboot"], "shutdown": ["systemctl", "poweroff"]},
}


def inside(rel):
    p = (SHARE / rel).resolve()
    if p != SHARE and SHARE not in p.parents:
        raise PermissionError
    return p


def uptime():
    try:
        if platform.system() == "Windows":
            import ctypes
            ctypes.windll.kernel32.GetTickCount64.restype = ctypes.c_ulonglong
            return ctypes.windll.kernel32.GetTickCount64() / 1000
        if platform.system() == "Linux":
            return float(Path("/proc/uptime").read_text().split()[0])
        out = subprocess.check_output(["sysctl", "-n", "kern.boottime"], text=True)
        return time.time() - int(out.split("sec = ")[1].split(",")[0])
    except Exception:
        return None


class Handler(Base):
    app = "remote"

    def api_get(self, path, q):
        if path == "/api/status":
            d = shutil.disk_usage(SHARE)
            return self.send(200, {"host": platform.node(), "os": f"{platform.system()} {platform.release()}", "disk_free": d.free, "disk_total": d.total, "uptime": uptime()})
        if path == "/api/list":
            items = [{"name": p.name, "dir": p.is_dir(), "size": 0 if p.is_dir() else p.stat().st_size}
                     for p in inside(q.get("path", "")).iterdir() if p.exists() and not p.name.startswith(".")]
            return self.send(200, {"items": sorted(items, key=lambda i: (not i["dir"], i["name"].lower()))})
        if path == "/api/file":
            f = inside(q.get("path", ""))
            if not f.is_file():
                raise FileNotFoundError
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Length", str(f.stat().st_size))
            self.cors()
            self.end_headers()
            with f.open("rb") as src:
                shutil.copyfileobj(src, self.wfile)
            return
        self.send(404, {"error": "not found"})

    def api_post(self, path, q):
        if path == "/api/upload":
            target = inside(q.get("path", ""))
            n = int(self.headers.get("Content-Length", 0))
            if n < 0 or n > MAX_UPLOAD or target.is_dir():
                raise PermissionError
            if target.exists():  # never overwrite
                target = target.with_name(f"{target.stem}-{int(time.time())}{target.suffix}")
            part = target.with_name(target.name + f".{time.time_ns()}.part")
            with part.open("xb") as out:
                while n > 0:
                    chunk = self.rfile.read(min(n, 1 << 20))
                    if not chunk:
                        break
                    out.write(chunk)
                    n -= len(chunk)
            if n:  # connection dropped: keep nothing
                part.unlink()
                return self.send(400, {"error": "incomplete upload"})
            part.rename(target)
            return self.send(200, {"ok": True})
        if path == "/api/power":
            action = json.loads(self.body(1000)).get("action")
            cmd = POWER.get(platform.system(), {}).get(action)
            if not CFG["allow_power"] or not cmd:
                raise PermissionError
            if action == "lock" and platform.system() == "Darwin":
                if subprocess.run(cmd, timeout=15).returncode:
                    raise RuntimeError("Mac lock needs Accessibility permission for the terminal")
                return self.send(200, {"ok": True})
            self.send(200, {"ok": True})
            subprocess.Popen(cmd)
            return
        self.send(404, {"error": "not found"})


if __name__ == "__main__":
    print(f"Shared folder: {SHARE}")
    serve(Handler, CFG, "PC Remote")
