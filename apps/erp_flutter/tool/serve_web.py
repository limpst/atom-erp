#!/usr/bin/env python3
"""개발용 같은-origin 서버: build/web 정적 파일 + /api/** 는 ERP 서버로 전달(reverse proxy).

운영에서는 ERP 서버(또는 Render 정적 사이트 + rewrite)가 같은 origin 에서 Flutter web 을 서빙한다.
서버에 CORS 설정이 없으므로 개발 때도 같은 origin 이 되게 이 스크립트로 묶는다.

사용: python3 tool/serve_web.py --port 8790 --backend http://127.0.0.1:8081 [--root build/web]
모르는 경로(/projects/… 등)는 index.html 을 돌려준다(SPA fallback · path URL 전략).
"""
import argparse
import http.client
import http.server
import os
import urllib.parse

HOP = {"connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "te", "trailers", "transfer-encoding", "upgrade", "host"}


def make_handler(root: str, backend: str):
    b = urllib.parse.urlsplit(backend)

    class H(http.server.SimpleHTTPRequestHandler):
        def __init__(self, *a, **kw):
            super().__init__(*a, directory=root, **kw)

        def log_message(self, fmt, *args):
            print("%s %s" % (self.address_string(), fmt % args), flush=True)

        def _proxy(self):
            n = int(self.headers.get("Content-Length") or 0)
            body = self.rfile.read(n) if n else None
            conn = http.client.HTTPConnection(b.hostname, b.port or 80, timeout=60)
            headers = {k: v for k, v in self.headers.items() if k.lower() not in HOP}
            conn.request(self.command, self.path, body=body, headers=headers)
            r = conn.getresponse()
            data = r.read()
            self.send_response(r.status, r.reason)
            for k, v in r.getheaders():
                if k.lower() not in HOP and k.lower() != "content-length":
                    self.send_header(k, v)
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def _static(self):
            path = urllib.parse.urlsplit(self.path).path
            full = os.path.join(root, path.lstrip("/"))
            if path != "/" and not os.path.exists(full):
                self.path = "/index.html"  # SPA fallback
            return super().do_GET() if self.command == "GET" else super().do_HEAD()

        def do_GET(self):
            return self._proxy() if self.path.startswith("/api/") else self._static()

        def do_HEAD(self):
            return self._proxy() if self.path.startswith("/api/") else self._static()

        def do_POST(self):
            return self._proxy()

        do_PUT = do_PATCH = do_DELETE = do_POST

    return H


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8790)
    ap.add_argument("--backend", default="http://127.0.0.1:8081")
    ap.add_argument("--root", default=os.path.join(os.path.dirname(__file__), "..", "build", "web"))
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    srv = http.server.ThreadingHTTPServer(("127.0.0.1", a.port), make_handler(root, a.backend))
    print(f"serving {root} on http://127.0.0.1:{a.port}  (/api → {a.backend})", flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
