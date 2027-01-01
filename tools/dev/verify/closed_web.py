"""The web as a scenario's `web:` header leaves it to the mods: closed, or open for one host.

Some old mods ask a list, a shop or a statistics page of their author at each start. A test must not do that. ClosedWeb gives the game (and the
scenario's dedicated server) three things, all of them options of that Java process alone; nothing of the computer is changed:
- a proxy on this machine that refuses every request and writes down what was asked (HttpURLConnection, java.net.http and everything else that asks
  Java's default proxy selector),
- no proxy for the one open host,
- a names file that knows only this machine and the open host (jdk.net.hosts.file), so that a connection made past the proxy finds no address.
An address written as digits and opened past the proxy is not held back: no mod in the scenarios does that."""
import os
import re
import socket
import sys
import threading

HOST = re.compile(r"(none|(proxy )?[a-z0-9-]+(\.[a-z0-9-]+)+)$")  # `proxy <host>`: open through the proxy only, this computer does not know its name


class ClosedWeb:
    def __init__(self, host, out_dir, resolve=socket.gethostbyname_ex):
        """host: 'none' or the open one. out_dir gets web-refused.txt (one line per refused request) and the names file."""
        if not HOST.match(host):
            raise ValueError("web takes 'none' or the one host a mod may ask, not %r" % host)
        self.through = host.startswith("proxy ")
        host = host.split(" ")[-1]
        self.host, self.refused, self.lock = host, [], threading.Lock()
        os.makedirs(out_dir, exist_ok=True)
        self.list = os.path.abspath(os.path.join(out_dir, "web-refused.txt"))
        self.names = os.path.abspath(os.path.join(out_dir, "web-names.txt"))
        open(self.list, "w").close()
        lines = ["127.0.0.1 localhost", "127.0.0.1 " + socket.gethostname()]
        if host != "none" and not self.through:
            lines += [a + " " + host for a in resolve(host)[2]]
        with open(self.names, "w", encoding="ascii", errors="replace") as f:
            f.write("\n".join(lines) + "\n")
        self.sock = socket.create_server(("127.0.0.1", 0))
        self.port = self.sock.getsockname()[1]
        threading.Thread(target=self._serve, daemon=True).start()

    def props(self):
        """The Java properties, as `name=value`; the file name is quoted for JAVA_TOOL_OPTIONS, which splits at blanks."""
        open_hosts = "localhost|127.*" + ("" if self.host == "none" or self.through else "|" + self.host)
        out = ["http.nonProxyHosts=" + open_hosts]
        for scheme in ("http", "https"):
            out += [scheme + ".proxyHost=127.0.0.1", "%s.proxyPort=%d" % (scheme, self.port)]
        return out + ['jdk.net.hosts.file="%s"' % self.names.replace("\\", "/")]

    def _serve(self):
        while True:
            try:
                c, _ = self.sock.accept()
            except OSError:  # closed
                return
            threading.Thread(target=self._refuse, args=(c,), daemon=True).start()

    def _refuse(self, c):
        with c:
            try:
                c.settimeout(10)
                data = b""
                while b"\r\n\r\n" not in data and len(data) < 65536:
                    got = c.recv(4096)
                    if not got:
                        break
                    data += got
                # method and address; what stands behind a question mark may be somebody's key
                words = data.split(b"\r\n", 1)[0].decode("latin-1").split(" ")
                asked = " ".join(words[:2]).split("?")[0] or "(nothing)"
                if self.through and asked == "CONNECT %s:443" % self.host:
                    self._tunnel(c)
                    return
                with self.lock:
                    self.refused.append(asked)
                    with open(self.list, "a", encoding="utf-8") as f:
                        f.write(asked + "\n")
                print("  web refused: " + asked, file=sys.stderr, flush=True)
                c.sendall(b"HTTP/1.1 403 Closed for this test\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
            except OSError:
                pass

    def _tunnel(self, c):
        print("  web through the proxy: " + self.host, file=sys.stderr, flush=True)
        with socket.create_connection((self.host, 443), 20) as far:
            c.settimeout(120)
            far.settimeout(120)
            c.sendall(b"HTTP/1.1 200 Connection established\r\n\r\n")

            def pump(a, b):
                try:
                    while True:
                        data = a.recv(65536)
                        if not data:
                            break
                        b.sendall(data)
                    b.shutdown(socket.SHUT_WR)
                except OSError:
                    pass

            up = threading.Thread(target=pump, args=(c, far), daemon=True)
            up.start()
            pump(far, c)
            up.join(5)

    def close(self):
        self.sock.close()
