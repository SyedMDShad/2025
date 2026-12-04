"""Shared HTTP plumbing for the PC servers: token auth, rate limit, static web UI."""
import hmac, json, mimetypes, secrets, socket, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse, parse_qs

ROOT = Path(__file__).resolve().parent.parent
APPS = ROOT / "apps"


def load_config(path, defaults):
    cfg = dict(defaults)
    if path.exists():
        cfg.update(json.loads(path.read_text(encoding="utf-8")))
    if not cfg.get("token"):
        cfg["token"] = secrets.token_urlsafe(18)
    if not path.exists():
        path.write_text(json.dumps(cfg, indent=2), encoding="utf-8")
    return cfg


class Base(BaseHTTPRequestHandler):
    token = ""
    app = ""
    fails = {}

    def send(self, code, body=b"", ctype="application/json", extra=None):
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.cors()
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def cors(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "X-Token, Content-Type")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Private-Network", "true")

    def do_OPTIONS(self):
        self.send(204)

    def authorized(self):
        ip, now = self.client_address[0], time.time()
        recent = [t for t in self.fails.get(ip, []) if now - t < 300]
        if len(recent) >= 10:
            self.send(429, {"error": "too many attempts"})
            return False
        given = self.headers.get("X-Token", "")
        if hmac.compare_digest(given.encode(), self.token.encode()):
            return True
        self.fails[ip] = recent + [now]
        self.send(401, {"error": "bad token"})
        return False

    def static(self, path):
        """Serve only the files of this server's web app and the shared assets."""
        if path in ("", "/"):
            self.send(302, extra={"Location": f"/{self.app}/index.html"})
            return
        allowed = {f"/{d}/{f.name}": f for d in (self.app, "common") for f in (APPS / d).iterdir() if f.is_file()}
        f = allowed.get(path)
        if not f:
            self.send(404, {"error": "not found"})
            return
        self.send(200, f.read_bytes(), (mimetypes.guess_type(f.name)[0] or "text/plain") + "; charset=utf-8")

    def do_GET(self):
        u = urlparse(self.path)
        if not u.path.startswith("/api/"):
            return self.static(u.path)
        if self.authorized():
            self.guard(self.api_get, u.path, {k: v[0] for k, v in parse_qs(u.query).items()})

    def do_POST(self):
        u = urlparse(self.path)
        if self.authorized():
            self.guard(self.api_post, u.path, {k: v[0] for k, v in parse_qs(u.query).items()})

    def guard(self, fn, *args):
        try:
            fn(*args)
        except PermissionError:
            self.send(403, {"error": "not allowed"})
        except FileNotFoundError:
            self.send(404, {"error": "not found"})
        except Exception as e:
            self.send(500, {"error": str(e)[:300]})

    def body(self, limit=2_000_000):
        n = int(self.headers.get("Content-Length", 0))
        if n < 0 or n > limit:
            raise PermissionError
        return self.rfile.read(n)


def lan_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1))
        return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        s.close()


def serve(handler, cfg, name):
    handler.token = cfg["token"]
    httpd = ThreadingHTTPServer((cfg["host"], cfg["port"]), handler)
    print(f"\n{name} running\n  Open:  http://{lan_ip()}:{cfg['port']}\n  Token: {cfg['token']}\n  Ctrl+C to stop\n")
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        pass
