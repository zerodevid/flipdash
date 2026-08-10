"""A minimal ntfy protocol stand-in: streaming GET /<topic>/json + POST /<topic> to publish.

Useful for exercising FlipDash's notification support without spending ntfy.sh's daily
publish quota. Point "ntfy.server" in the config at http://<your-ip>:8790.
"""
import json, time, threading, queue
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

subs = {}          # topic -> list of Queue
lock = threading.Lock()

class H(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass

    def do_GET(self):
        topic = self.path.strip('/').split('/')[0]
        q = queue.Queue()
        with lock: subs.setdefault(topic, []).append(q)
        self.send_response(200)
        self.send_header('Content-Type', 'application/x-ndjson')
        self.send_header('Transfer-Encoding', 'chunked')
        self.end_headers()
        def chunk(obj):
            data = (json.dumps(obj) + '\n').encode()
            self.wfile.write(f'{len(data):X}\r\n'.encode() + data + b'\r\n')
            self.wfile.flush()
        try:
            chunk({"id":"open","time":int(time.time()),"event":"open","topic":topic})
            while True:
                try:
                    chunk(q.get(timeout=20))
                except queue.Empty:
                    chunk({"id":"ka","time":int(time.time()),"event":"keepalive","topic":topic})
        except Exception:
            pass
        finally:
            with lock: subs.get(topic, []).remove(q)

    def do_POST(self):
        topic = self.path.strip('/').split('/')[0]
        n = int(self.headers.get('Content-Length', 0))
        body = self.rfile.read(n).decode() if n else ''
        msg = {"id": str(time.time()), "time": int(time.time()), "event": "message",
               "topic": topic, "message": body,
               "title": self.headers.get('Title', ''),
               "priority": int(self.headers.get('Priority', 3) or 3),
               "tags": [t.strip() for t in (self.headers.get('Tags','') or '').split(',') if t.strip()]}
        with lock: qs = list(subs.get(topic, []))
        for q in qs: q.put(msg)
        out = json.dumps({"ok": True, "delivered": len(qs)}).encode()
        self.send_response(200); self.send_header('Content-Length', str(len(out))); self.end_headers()
        self.wfile.write(out)

ThreadingHTTPServer(('0.0.0.0', 8790), H).serve_forever()
