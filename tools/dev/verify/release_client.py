#!/usr/bin/env python3
"""Starts a released Legacy Connector jar in a client set up by NeoForge's own installer, as a player has it: no Gradle, no build folder, offline player.

  release_client.py --jar <legacyconnector jar> --neo 21.1.269 --heap 4G --mods <folder> --out <folder> [--work <folder>] [--minutes 15] [--sample 3]

The jars of <folder> go into mods/ itself. Watches until the title screen's sounds are loaded and the log stays quiet, the game ends, the time is over, or a log
passes LOG_LIMIT. Writes to <out>: result.json (how it ended, exit code, peak memory of the process), the heads and tails of the logs, their most frequent
lines, crash reports, hs_err files, and with --sample every N seconds what the loading threads are doing. Needs a display. Standard library only.
"""
import argparse
import collections
import concurrent.futures
import hashlib
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import time
import urllib.request

MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
NEO = "https://maven.neoforged.net/releases/net/neoforged/neoforge/%s/neoforge-%s-installer.jar"
LOG_LIMIT = 200 << 20
OS = {"Windows": "windows", "Linux": "linux", "Darwin": "osx"}[platform.system()]
QUIET = 25  # seconds without a new log line after the title screen's resources were loaded


def get(url, path=None, sha1=None):
    if path and os.path.isfile(path) and (not sha1 or hashlib.sha1(open(path, "rb").read()).hexdigest() == sha1):
        return None
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "legacyconnector-test-fetch/1.0"}), timeout=120) as r:
                data = r.read()
            if sha1 and hashlib.sha1(data).hexdigest() != sha1:
                raise OSError("wrong bytes: " + url)
            break
        except OSError:
            if attempt == 3:
                raise
            time.sleep(3)
    if not path:
        return data
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data)
    return None


def allowed(entry, features=()):
    rules = entry.get("rules")
    if not rules:
        return True
    ok = False
    for r in rules:
        o = r.get("os", {})
        if o.get("name", OS) != OS or o.get("arch", "x86_64") not in ("x86_64", platform.machine().lower()):
            continue
        if "features" in r:
            continue
        ok = r["action"] == "allow"
    return ok


def install(root, neo, java):
    """The game, its libraries and assets, then NeoForge by its installer. Returns the two version files."""
    listed = json.loads(get(MANIFEST))["versions"]
    entry = next(v for v in listed if v["id"] == "1.21.1")
    vjson = os.path.join(root, "versions", "1.21.1", "1.21.1.json")
    get(entry["url"], vjson, entry["sha1"])
    game = json.load(open(vjson, encoding="utf-8"))
    client = game["downloads"]["client"]
    jobs = [(client["url"], os.path.join(root, "versions", "1.21.1", "1.21.1.jar"), client["sha1"])]
    for lib in game["libraries"]:
        if allowed(lib):
            a = lib["downloads"]["artifact"]
            jobs.append((a["url"], os.path.join(root, "libraries", a["path"]), a["sha1"]))
    index = os.path.join(root, "assets", "indexes", game["assetIndex"]["id"] + ".json")
    get(game["assetIndex"]["url"], index, game["assetIndex"]["sha1"])
    for o in {o["hash"] for o in json.load(open(index, encoding="utf-8"))["objects"].values()}:
        jobs.append(("https://resources.download.minecraft.net/%s/%s" % (o[:2], o), os.path.join(root, "assets", "objects", o[:2], o), o))
    with concurrent.futures.ThreadPoolExecutor(32) as pool:
        list(pool.map(lambda j: get(*j), jobs))
    installer = os.path.join(root, "installer.jar")
    get(NEO % (neo, neo), installer)
    with open(os.path.join(root, "launcher_profiles.json"), "w") as f:
        f.write('{"profiles": {}}')
    subprocess.run([java, "-jar", installer, "--installClient", root], check=True, cwd=root, stdout=subprocess.DEVNULL)
    name = "neoforge-" + neo
    loader = json.load(open(os.path.join(root, "versions", name, name + ".json"), encoding="utf-8"))
    shutil.copy(jobs[0][1], os.path.join(root, "versions", name, name + ".jar"))
    return game, loader, name


def server(root, neo, java, heap, folder):
    """A dedicated server by NeoForge's installer, in the game folder."""
    installer = os.path.join(root, "installer.jar")
    get(NEO % (neo, neo), installer)
    subprocess.run([java, "-jar", installer, "--installServer", folder], check=True, cwd=root, stdout=subprocess.DEVNULL)
    if os.environ.get("MINECRAFT_EULA") != "true":
        raise SystemExit("set MINECRAFT_EULA=true if you accept https://aka.ms/MinecraftEULA")
    for name, text in (("eula.txt", "eula=true\n"), ("server.properties", "server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=4\nsimulation-distance=4\n")):
        with open(os.path.join(folder, name), "w") as f:
            f.write(text)
    return [java, "-Xmx" + heap, "@libraries/net/neoforged/neoforge/%s/%s_args.txt" % (neo, "win" if OS == "windows" else "unix"), "nogui"]


def command(root, game, loader, name, java, heap, folder):
    libs, seen = [], set()
    for lib in loader["libraries"] + game["libraries"]:
        if not allowed(lib):
            continue
        parts = lib["name"].split(":")
        key = (parts[0], parts[1], parts[3] if len(parts) > 3 else "")
        if key in seen:
            continue
        seen.add(key)
        libs.append(os.path.join(root, "libraries", *lib["downloads"]["artifact"]["path"].split("/")))
    libs.append(os.path.join(root, "versions", name, name + ".jar"))
    missing = [p for p in libs if not os.path.isfile(p)]
    if missing:
        raise SystemExit("not installed: %s" % missing[:5])
    natives = os.path.join(root, "natives")
    os.makedirs(natives, exist_ok=True)
    values = dict(auth_player_name="Player", version_name=name, game_directory=folder, assets_root=os.path.join(root, "assets"), assets_index_name=game["assetIndex"]["id"],
                  auth_uuid="00000000000000000000000000000001", auth_access_token="0", clientid="0", auth_xuid="0", user_type="legacy", version_type="release",
                  natives_directory=natives, launcher_name="test", launcher_version="1", classpath=os.pathsep.join(libs),
                  library_directory=os.path.join(root, "libraries"), classpath_separator=os.pathsep)

    def words(kind):
        out = []
        for part in game["arguments"][kind] + loader["arguments"].get(kind, []):
            if isinstance(part, dict):
                if not allowed(part):
                    continue
                part = part["value"]
            out += part if isinstance(part, list) else [part]
        return [re.sub(r"\$\{(\w+)\}", lambda m: values[m.group(1)], w) for w in out]

    return [java, "-Xmx" + heap] + words("jvm") + [loader["mainClass"]] + words("game")


def memory(pid):
    """Bytes the process holds now (Windows: its peak commit too), or 0."""
    try:
        if OS == "linux":
            text = open("/proc/%d/status" % pid).read()
            return int(re.search(r"VmHWM:\s+(\d+)", text).group(1)) << 10
        text = subprocess.run(["powershell", "-NoProfile", "-Command", "(Get-Process -Id %d).PeakWorkingSet64" % pid], capture_output=True, text=True, timeout=30).stdout
        return int(text.strip() or 0)
    except (OSError, AttributeError, ValueError, subprocess.SubprocessError):
        return 0


def sample(java, pid, out, at):
    tool = os.path.join(os.path.dirname(java), "jcmd")
    try:
        text = subprocess.run([tool, str(pid), "Thread.print"], capture_output=True, text=True, timeout=30).stdout
    except (OSError, subprocess.SubprocessError):
        return
    for block in text.split("\n\n"):
        if re.match(r'"(modloading-|Render thread|main")', block) and "\tat " in block:
            out.write("== %d s\n%s\n" % (at, "\n".join(l[:200] for l in block.splitlines()[:45])))
    out.flush()


def digest_log(path, dest):
    size = os.path.getsize(path)
    head, tail, kinds = [], collections.deque(maxlen=1500), collections.Counter()
    with open(path, encoding="utf-8", errors="replace") as f:
        for n, line in enumerate(f):
            line = line[:600].rstrip("\n")
            if n < 2500:
                head.append(line)
            else:
                tail.append(line)
            kinds[re.sub(r"\d+", "#", re.sub(r"^\[[^\]]*\] ?", "", line))[:200]] += 1
    with open(dest, "w", encoding="utf-8") as f:
        f.write("%s: %d bytes, %d lines\nmost frequent:\n" % (os.path.basename(path), size, sum(kinds.values())))
        f.writelines("%8d  %s\n" % (n, k) for k, n in kinds.most_common(25))
        f.write("\n" + "\n".join(head) + "\n")
        if tail:
            f.write("... the last lines\n" + "\n".join(tail) + "\n")


def main():
    p = argparse.ArgumentParser()
    for a in ("jar", "neo", "heap", "mods", "out"):
        p.add_argument("--" + a, required=True)
    p.add_argument("--work", default="release-client")
    p.add_argument("--minutes", type=int, default=15)
    p.add_argument("--server", action="store_true", help="a dedicated server instead of the client, until it is done")
    p.add_argument("--sample", type=int, default=0)
    o = p.parse_args()
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java" + (".exe" if OS == "windows" else ""))
    root, out = os.path.abspath(o.work), os.path.abspath(o.out)
    folder = os.path.join(root, "game")
    os.makedirs(os.path.join(folder, "mods"), exist_ok=True)
    os.makedirs(out, exist_ok=True)
    shutil.copy(o.jar, os.path.join(folder, "mods"))
    for d, _, files in os.walk(o.mods):
        for f in files:
            if f.endswith(".jar"):
                shutil.copy(os.path.join(d, f), os.path.join(folder, "mods"))
    with open(os.path.join(folder, "options.txt"), "w") as f:
        f.write("onboardAccessibility:false\nsoundCategory_master:0.0\nnarrator:0\npauseOnLostFocus:false\n")
    if o.server:
        cmd = server(root, o.neo, java, o.heap, folder)
    else:
        game, loader, name = install(root, o.neo, java)
        cmd = command(root, game, loader, name, java, o.heap, folder)
    print("mods:", sorted(os.listdir(os.path.join(folder, "mods"))), flush=True)
    start, peak, ended, last, size, menu, sampled = time.time(), 0, None, time.time(), 0, None, 0
    log = os.path.join(folder, "logs", "latest.log")
    with open(os.path.join(out, "console.txt"), "wb") as console, open(os.path.join(out, "samples.txt"), "w", encoding="utf-8") as samples:
        proc = subprocess.Popen(cmd, cwd=folder, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        import threading

        def drain():
            kept = 0
            for block in iter(lambda: proc.stdout.read1(65536), b""):
                if kept < 4 << 20:
                    console.write(block)
                    console.flush()
                    kept += len(block)
                recent.append(block)
        recent = collections.deque(maxlen=20)
        reader = threading.Thread(target=drain, daemon=True)
        reader.start()
        while ended is None:
            time.sleep(1)
            now = time.time()
            peak = max(peak, memory(proc.pid) if int(now - start) % 5 == 0 or OS == "linux" else 0)
            if proc.poll() is not None:
                ended = "the game ended by itself"
                break
            logs = [os.path.join(folder, "logs", f) for f in os.listdir(os.path.join(folder, "logs"))] if os.path.isdir(os.path.join(folder, "logs")) else []
            if any(os.path.getsize(f) > LOG_LIMIT for f in logs):
                ended = "a log passed %d MB" % (LOG_LIMIT >> 20)
            elif now - start > o.minutes * 60:
                ended = "time over"
            if os.path.isfile(log) and os.path.getsize(log) != size:
                with open(log, encoding="utf-8", errors="replace") as f:
                    f.seek(size)
                    new = f.read(8 << 20)
                size, last = os.path.getsize(log), now
                if menu is None and ("! For help, type" if o.server else "Sound engine started") in new:
                    menu = now
            if menu and now - last > QUIET:
                ended = "server done" if o.server else "title screen"
            if o.sample and now - sampled >= o.sample and not menu:
                sampled = now
                sample(java, proc.pid, samples, now - start)
        code = proc.poll()
        if code is None:
            sample(java, proc.pid, samples, time.time() - start)
            proc.kill()
            proc.wait()
        reader.join(10)
    with open(os.path.join(out, "console-end.txt"), "wb") as f:
        f.write(b"".join(recent)[-200000:])
    result = dict(ended=ended, exit_code=code, seconds=round(time.time() - start), menu_after=menu and round(menu - start), peak_mb=peak >> 20, heap=o.heap, neo=o.neo, jar=os.path.basename(o.jar), os=OS)
    for d, pattern in ((os.path.join(folder, "crash-reports"), r".*\.txt$"), (folder, r"hs_err.*\.log$")):
        for f in os.listdir(d) if os.path.isdir(d) else ():
            if re.match(pattern, f):
                shutil.copy(os.path.join(d, f), out)
                result.setdefault("reports", []).append(f)
    for f in ("latest.log", "debug.log", "legacyconnector-report.txt"):
        if os.path.isfile(os.path.join(folder, "logs", f)):
            digest_log(os.path.join(folder, "logs", f), os.path.join(out, f.replace(".log", "-log") + ("" if f.endswith(".txt") else ".txt")))
    with open(os.path.join(out, "result.json"), "w") as f:
        json.dump(result, f, indent=1)
    print(json.dumps(result), flush=True)


if __name__ == "__main__":
    sys.exit(main())
