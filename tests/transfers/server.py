"""Local emulator fixture: cookie-protected attachment, slow transfer and PDF page."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import time


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path in ("/file", "/slow"):
            if "ramora_session=test" not in self.headers.get("Cookie", ""):
                self.send_error(401)
                return
            data = b"RAMora authenticated download fixture\n"
            slow = self.path == "/slow"
            size = 32 * 1024 * 1024 if slow else len(data)
            self.send_response(200)
            self.send_header("Content-Type", "application/octet-stream")
            self.send_header("Content-Disposition", 'attachment; filename="%s"' % ("slow-test.bin" if slow else "ramora-test.txt"))
            self.send_header("Content-Length", str(size))
            self.end_headers()
            try:
                if slow:
                    for _ in range(size // 16384):
                        self.wfile.write(b"x" * 16384)
                        self.wfile.flush()
                        time.sleep(0.15)
                else:
                    self.wfile.write(data)
            except (BrokenPipeError, ConnectionResetError):
                pass
            return
        html = b'''<!doctype html><html><head><title>RAMora offline and download test</title>
        <meta name="viewport" content="width=device-width, initial-scale=1"></head>
        <body style="font:22px sans-serif;padding:24px"><h1>RAMora test page</h1>
        <p>This text must be visible offline in the saved PDF.</p>
        <p><a href="/file">Download authenticated file</a></p>
        <p><a href="/slow">Download slow file for cancellation</a></p>
        <button onclick="navigator.geolocation.getCurrentPosition(()=>document.getElementById('result').textContent='Location allowed',()=>document.getElementById('result').textContent='Location blocked')">Request site location</button>
        <p id="result">No location request yet</p>
        <p><button onclick="navigator.mediaDevices.getUserMedia({audio:true}).then(s=>{s.getTracks().forEach(t=>t.stop());document.getElementById('result').textContent='Microphone allowed'}).catch(()=>document.getElementById('result').textContent='Microphone blocked')">Request microphone</button></p>
        </body></html>'''
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Set-Cookie", "ramora_session=test; Path=/; SameSite=Lax")
        self.send_header("Content-Length", str(len(html)))
        self.end_headers()
        self.wfile.write(html)


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 3014), Handler).serve_forever()
