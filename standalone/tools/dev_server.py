# -*- coding: utf-8 -*-
"""本地调试静态服务器：模拟安卓 WebView 的资源映射，用于在桌面浏览器验证单机版 H5。
/            -> assets/www
/seed/*      -> assets/seed/*
/uploads/*   -> assets/seed/uploads/*   （种子图片相对路径）
"""
import http.server, os, sys
from urllib.parse import unquote, urlparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "android", "app", "src", "main", "assets")
WWW = os.path.join(ASSETS, "www")
SEED = os.path.join(ASSETS, "seed")
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 5188

MIME = {".html": "text/html; charset=utf-8", ".js": "application/javascript", ".css": "text/css", ".json": "application/json; charset=utf-8",
        ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".svg": "image/svg+xml", ".onnx": "application/octet-stream", ".gguf": "application/octet-stream"}

class H(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        p = unquote(urlparse(self.path).path)
        if p.startswith("/seed/"): fp = os.path.join(SEED, p[6:])
        elif p.startswith("/uploads/"): fp = os.path.join(SEED, p[1:])
        else:
            fp = os.path.join(WWW, p.lstrip("/"))
            if not os.path.isfile(fp): fp = os.path.join(WWW, "index.html")
        if not os.path.isfile(fp):
            self.send_response(404); self.end_headers(); return
        self.send_response(200)
        self.send_header("Content-Type", MIME.get(os.path.splitext(fp)[1].lower(), "application/octet-stream"))
        self.send_header("Content-Length", str(os.path.getsize(fp)))
        self.end_headers()
        with open(fp, "rb") as f: self.wfile.write(f.read())

if __name__ == "__main__":
    print("serving http://127.0.0.1:%d" % PORT)
    http.server.ThreadingHTTPServer(("127.0.0.1", PORT), H).serve_forever()
