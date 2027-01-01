#!/usr/bin/env python3
"""Plays the servers a mod asks, on a throwaway runner only (GITHUB_ACTIONS): the host names of a scene's `serve:` lines point to 127.0.0.1 and this answers.

  serve: http|https <host> <path> <text, or @file beside the scenario>     answers 200 with it ({date}, {epoch}, {epochms}: the game's faked moment)
  serve: silent <host>                                                      takes the call and never answers
  serve: ntp <host>                                                         answers the faked time on port 123

Certificates: an authority made fresh for the run; only the test game's own truststore knows it. Every call is written to <folder>/calls.txt.
"""
import datetime
import http.server
import json
import os
import shutil
import socket
import socketserver
import ssl
import struct
import subprocess
import sys
import threading
import time


def start(specs, offset, folder, scenes, java_home):
    """(process, truststore or None) for the parsed `serve:` lines; offset: seconds the game's calendar is away from the real one."""
    if os.environ.get("GITHUB_ACTIONS") != "true":
        raise SystemExit("serve: only on a throwaway runner")
    os.makedirs(folder, exist_ok=True)
    hosts = sorted({s[1] for s in specs})
    subprocess.run(["sudo", "tee", "-a", "/etc/hosts"], input="".join("127.0.0.1 %s\n" % h for h in hosts), text=True, stdout=subprocess.DEVNULL, check=True)
    trust = None
    if any(s[0] in ("https", "silent") for s in specs):
        sh = lambda *a: subprocess.run(a, cwd=folder, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        # made "in 2020": the game's faked day may lie before today
        old = ("faketime", "2020-01-01 00:00:00", "openssl")
        sh(*old, "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-keyout", "ca.key", "-out", "ca.pem", "-subj", "/CN=Scene test authority", "-days", "7300")
        sh("openssl", "req", "-newkey", "rsa:2048", "-nodes", "-keyout", "site.key", "-out", "site.csr", "-subj", "/CN=" + hosts[0])
        with open(os.path.join(folder, "san.txt"), "w") as f:
            f.write("subjectAltName=" + ",".join("DNS:" + h for h in hosts))
        sh(*old, "x509", "-req", "-in", "site.csr", "-CA", "ca.pem", "-CAkey", "ca.key", "-CAcreateserial", "-out", "site.pem", "-days", "7300", "-extfile", "san.txt")
        trust = os.path.join(folder, "trust.jks")
        shutil.copy2(os.path.join(java_home, "lib", "security", "cacerts"), trust)
        os.chmod(trust, 0o644)
        sh(os.path.join(java_home, "bin", "keytool"), "-importcert", "-noprompt", "-alias", "scene", "-file", "ca.pem", "-keystore", trust, "-storepass", "changeit")
    plan = {"specs": specs, "offset": offset, "scenes": scenes}
    with open(os.path.join(folder, "plan.json"), "w", encoding="utf-8") as f:
        json.dump(plan, f)
    log = open(os.path.join(folder, "server.txt"), "w")
    proc = subprocess.Popen(["sudo", sys.executable, os.path.abspath(__file__), folder], stdout=log, stderr=subprocess.STDOUT)
    for _ in range(50):
        if os.path.exists(os.path.join(folder, "ready")):
            return proc, trust
        time.sleep(0.2)
    raise SystemExit("the played servers did not start: " + open(os.path.join(folder, "server.txt")).read())


def main(folder):
    plan = json.load(open(os.path.join(folder, "plan.json"), encoding="utf-8"))
    specs, now = plan["specs"], lambda: time.time() + plan["offset"]

    def note(text):
        with open(os.path.join(folder, "calls.txt"), "a", encoding="utf-8") as f:
            f.write(text + "\n")

    class Answer(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            host = (self.headers.get("Host") or "").split(":")[0]
            note("%s %s %s" % (self.command, host, self.path))
            for kind, name, path, body in ((s + ["", ""])[:4] for s in specs):
                if name != host:
                    continue
                if kind == "silent":
                    time.sleep(3600)
                if kind in ("http", "https") and path == self.path.split("?")[0]:
                    t = now()
                    data = open(os.path.join(plan["scenes"], body[1:]), "rb").read() if body.startswith("@") else (
                        body.replace("{date}", datetime.datetime.fromtimestamp(t, datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S"))
                        .replace("{epochms}", str(int(t * 1000))).replace("{epoch}", str(int(t))).encode())
                    self.send_response(200)
                    self.send_header("Content-Length", str(len(data)))
                    self.end_headers()
                    if self.command != "HEAD":
                        self.wfile.write(data)
                    return
            self.send_error(404)

        do_HEAD = do_POST = do_GET

        def log_message(self, *a):
            pass

    class Many(socketserver.ThreadingMixIn, http.server.HTTPServer):
        daemon_threads = True

    def serve(port, tls):
        srv = Many(("127.0.0.1", port), Answer)
        if tls:
            ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
            ctx.load_cert_chain(os.path.join(folder, "site.pem"), os.path.join(folder, "site.key"))
            srv.socket = ctx.wrap_socket(srv.socket, server_side=True, do_handshake_on_connect=False)
        threading.Thread(target=srv.serve_forever, daemon=True).start()

    serve(80, False)
    if os.path.exists(os.path.join(folder, "site.pem")):
        serve(443, True)
    if any(s[0] == "ntp" for s in specs):
        def ntp():
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.bind(("127.0.0.1", 123))
            while True:
                data, who = s.recvfrom(512)
                note("NTP %d bytes" % len(data))
                t = now() + 2208988800
                stamp = struct.pack("!II", int(t), int((t % 1) * 2 ** 32))
                s.sendto(struct.pack("!BBbb", 0x24, 1, 0, -20) + b"\0" * 8 + b"LOCL" + stamp + data[40:48] + stamp + stamp, who)
        threading.Thread(target=ntp, daemon=True).start()
    open(os.path.join(folder, "ready"), "w").close()
    while True:
        time.sleep(60)


if __name__ == "__main__":
    main(sys.argv[1])
