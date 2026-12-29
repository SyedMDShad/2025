"""Stand-ins for the two-phone test: a mailbox that keeps the message service's rules, and a recorder.
Mailbox rules (docs of the service): 60 requests in a row then one every 5 s, 250 messages a day, each per internet address.
Port 8098 is the sharing phone's address, 8099 the watching phone's."""
import json, threading, time, queue, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs
L = threading.Lock(); topics = {}; files = {}; subs = {}; st = {}; block = False
NAME = {8098: 'share', 8099: 'view'}
def new(): return dict(bucket=60.0, at=time.time(), posts=0, asks=0, refused=0, t0=time.time(), full=None)
def reset():
    global block
    with L:
        block = False
        for n in NAME.values(): st[n] = new()
class Mail(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def say(self, code, o, ct='application/json'):
        b = o if isinstance(o, bytes) else json.dumps(o).encode()
        self.send_response(code); self.send_header('Content-Type', ct); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
    def allow(self, post):
        s = st[NAME[self.server.server_port]]; now = time.time()
        with L:
            s['bucket'] = min(60.0, s['bucket'] + (now - s['at']) / 5); s['at'] = now; s['asks'] += 1
            if block or s['bucket'] < 1: s['refused'] += 1; bad = 'limit reached: too many requests'
            elif post and s['posts'] >= 250: s['bucket'] -= 1; s['refused'] += 1; s['full'] = s['full'] or round(now - s['t0']); bad = 'limit reached: daily message quota reached'
            else:
                s['bucket'] -= 1; s['posts'] += post; return True
        self.say(429, {'code': 42901, 'http': 429, 'error': bad}); return False
    def do_POST(self):
        global block
        body = self.rfile.read(int(self.headers.get('Content-Length') or 0)) if self.headers.get('Transfer-Encoding') != 'chunked' else self.chunks()
        u = urlparse(self.path)
        if u.path == '/ctl/reset': reset(); return self.say(200, {})
        if u.path == '/ctl/block': block = body == b'1'; return self.say(200, {})
        if not self.allow(1): return
        t = u.path.strip('/'); m = {'id': uuid.uuid4().hex, 'time': int(time.time()), 'event': 'message', 'topic': t, 'message': body.decode()}
        if len(body) > 4096:
            files[m['id']] = body; m['message'] = 'You received a file'; m['attachment'] = {'url': f'http://10.0.2.2:{self.server.server_port}/file/{m["id"]}'}
        with L:
            topics.setdefault(t, []).append(m)
            for q in subs.get(t, []): q.put(m)
        self.say(200, m)
    def chunks(self):
        b = b''
        while True:
            n = int(self.rfile.readline().strip() or b'0', 16)
            if not n: self.rfile.readline(); return b
            b += self.rfile.read(n); self.rfile.readline()
    def do_GET(self):
        u = urlparse(self.path)
        if u.path == '/ctl/stats': return self.say(200, st)
        if u.path.startswith('/file/'): return self.say(200, files.get(u.path[6:], b''), 'text/plain')
        if not self.allow(0): return
        t = u.path.strip('/').split('/')[0]; q = queue.Queue(); since = parse_qs(u.query).get('since')
        with L:
            subs.setdefault(t, []).append(q)
            old = [m for m in topics.get(t, []) if since and m['time'] >= int(since[0])]
        try:
            self.send_response(200); self.send_header('Content-Type', 'application/x-ndjson'); self.send_header('Connection', 'close'); self.end_headers()
            def out(o): self.wfile.write((json.dumps(o) + '\n').encode()); self.wfile.flush()
            out({'event': 'open'})
            for m in old: out(m)
            while True:
                try: out(q.get(timeout=5))
                except queue.Empty: out({'event': 'keepalive'})
        except OSError: pass
        finally:
            with L: subs[t].remove(q)
            self.close_connection = True
BIG = bytes((i * 31) & 255 for i in range(6 << 20))
class Rec(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        b = b'hello from recorder' if self.path == '/hello' else BIG if self.path == '/big' else None
        self.send_response(200 if b else 404); self.send_header('Content-Length', str(len(b or b''))); self.end_headers(); self.wfile.write(b or b'')
if __name__ == '__main__':
    reset()
    for p, h in ((8098, Mail), (8099, Mail), (8097, Rec)):
        s = ThreadingHTTPServer(('0.0.0.0', p), h); s.daemon_threads = True; threading.Thread(target=s.serve_forever).start()
