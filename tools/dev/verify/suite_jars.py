#!/usr/bin/env python3
"""The mod jars of the regression suites from their public source (Modrinth, else MCArchive, else CurseForge, else a release on GitHub), for a machine without our gitignored jar folders (GitHub's runners).

  suite_jars.py pin <resolved.txt>   writes jars/<suite>.json from `tools/dev/verify.sh --list` output of a machine that has the jars
  suite_jars.py pin-client <list.txt>                the same for client scenarios (jars/client/<scenario>.json, ci_client.py), from lines
                                                     `<scenario> ok <version> <fragment> <absolute path>`; only scenarios with every jar there
  suite_jars.py check [suite ...]                    offline: the manifests still say what the suite files ask for (exit 1 when not)
  suite_jars.py table                                offline: suite, jars with a source, jars without
  suite_jars.py matrix                               reads $SUITES (`owed` = all owed-*), prints matrix=<json> of the suites in it that can run, count=<how many>
                                                     and left_out=<each other word or suite, and why>: the workflow runs the first and then fails for the last
  suite_jars.py fetch <suite> <dir>                  downloads the suite's jars to <dir>/<version>/, every one checked against size and SHA-512

A manifest names a file by project, version id and hashes and holds nothing of the mod itself. Four sources, no other: Modrinth; for files it
does not have MCArchive (mods of Beta to 1.6, which probe.yml reads as well), whose address holds the file's SHA-256; then CurseForge's download server, whose
address holds the file's number there. CurseForge cannot be asked for a file by its hash without a key, so jars/curseforge.txt names the number of each such
file (tools/compat/fetch_curseforge.py <slug> --mc <version> --list finds it) and `pin` compares the bytes. Last, the release files of the GitHub
accounts in RELEASE_OWNERS, for mods whose project publishes there: jars/github-releases.txt names repository, tag and file by SHA-256. A jar whose exact bytes are on none is listed
under "missing" and never fetched from elsewhere. Look into a jar before you pin it: classes and resources only, no installer, no script. A suite with less than half of its jars there gets no manifest: such a game says nothing about the suite. Pinned files only: nothing here asks for "the newest". Standard library only.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import picker  # noqa: E402

SUITES = os.path.join(HERE, "suites")
JARS = os.path.join(HERE, "jars")
CLIENT = os.path.join(JARS, "client")
API = "https://api.modrinth.com/v2"
CDN = "https://cdn.modrinth.com/data/"
ARCHIVE = "https://b2.mcarchive.net/file/mcarchive/"
CURSE = "https://mediafilez.forgecdn.net/files/"
CURSE_FILES = os.path.join(JARS, "curseforge.txt")
RELEASES = "https://github.com/"
RELEASE_FILES = os.path.join(JARS, "github-releases.txt")
# whose repositories count: the project that makes the mod's build and publishes it there, never somebody's copy
RELEASE_OWNERS = ("GTNewHorizons",)
AGENT = {"User-Agent": "mod-suite-fetch/1.0"}
# the folder under mods/: "." is mods/ itself (native 1.21.1 jars), "1.12.2/api" the libraries of a version, "fabric-1.20.1", "fabric-1.19.2", "fabric-1.18.2", "fabric-1.16.5" the Fabric lane
VERSION = re.compile(r"^(?:lib|\.|b1\.7\.3|fabric-1\.(?:16\.5|18\.2|19\.2|20\.1)|1\.\d{1,2}(?:\.\d{1,2})?(?:/api)?)$")
NAME = re.compile(r"^[a-z0-9][a-z0-9_-]{0,63}$")
FILE = re.compile(r"^[^/\\:*?\"<>|\x00-\x1f]{1,200}\.(?:jar|zip|litemod)$", re.I)
MAX_BYTES = 300 << 20
GENERATOR = re.compile(r"^gen_[a-z0-9_]+_mod\.py$")
MAX_SUITES = 40
# what an empty input means: complete suites that cover most owed checks (docs/wiki/Development.md, "Suites on GitHub's runners")
DEFAULT = os.path.join(JARS, "default.txt")


def request(url, data=None):
    for attempt in range(4):
        try:
            headers = dict(AGENT, **({"Content-Type": "application/json"} if data else {}))
            return urllib.request.urlopen(urllib.request.Request(url, data=data, headers=headers), timeout=120)
        except OSError:
            if attempt == 3:
                raise
            time.sleep(3 * (attempt + 1))


def suite_lines(suite):
    return [list(p) for p in picker.parse_suite(os.path.join(SUITES, suite + ".txt"))]


def manifest(suite):
    with open(os.path.join(JARS, suite + ".json"), encoding="utf-8") as f:
        return json.load(f)


def known():
    return sorted(n[:-5] for n in os.listdir(JARS) if n.endswith(".json") and os.path.isfile(os.path.join(SUITES, n[:-5] + ".txt")))


def digest(path, kind):
    h = hashlib.new(kind)
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def parse_list(text):
    """{suite: [(status, version, fragment, path)]} of `verify.sh --list` output (fixed columns)."""
    out = {}
    for line in text.splitlines():
        hit = re.match(r"^(\S+)\s+(ok|missing|setup)\s+(\S+)\s+(.*)$", line)
        if not hit:
            continue
        suite, status, ver, rest = hit.groups()
        rest = rest.split("   NOTE: ")[0]
        path = re.search(r"\s((?:[A-Za-z]:)?/.*)$", rest)
        out.setdefault(suite, []).append((status, ver, (rest[:path.start()] if path else rest).strip(), path.group(1).strip() if path else ""))
    return out


def lookup(hashes):
    """{sha1: Modrinth version object}."""
    found = {}
    for i in range(0, len(hashes), 200):
        body = json.dumps({"hashes": hashes[i:i + 200], "algorithm": "sha1"}).encode()
        with request(API + "/version_files", body) as r:
            found.update(json.load(r))
    return found


def archived(path):
    """MCArchive's entry for exactly these bytes, or None."""
    sha256, name = digest(path, "sha256"), os.path.basename(path)
    url = ARCHIVE + sha256 + "/" + urllib.parse.quote(name)
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT, method="HEAD"), timeout=60) as r:
            if int(r.headers.get("Content-Length") or -1) != os.path.getsize(path):
                return None
    except OSError:
        return None
    return {"file": name, "project": "mcarchive", "version": sha256, "size": os.path.getsize(path), "sha1": digest(path, "sha1"), "sha512": digest(path, "sha512"), "url": url}


def curse_url(number, name):
    return "%s%d/%d/%s" % (CURSE, int(number) // 1000, int(number) % 1000, urllib.parse.quote(name))


def curse_files(path=None):
    """{SHA-1: (file number, file name)} of jars/curseforge.txt."""
    out = {}
    with open(path or CURSE_FILES, encoding="utf-8") as f:
        for line in f:
            words = line.split("#")[0].split(None, 2)
            if words:
                out[words[0]] = (words[1], words[2].strip())
    return out


def cursed(path, sha1, files):
    """CurseForge's entry for exactly these bytes, or None: the file its table names is downloaded once and compared."""
    if sha1 not in files:
        return None
    number, name = files[sha1]
    url, h = curse_url(number, name), hashlib.sha512()
    try:
        with request(url) as r:
            for block in iter(lambda: r.read(1 << 20), b""):
                h.update(block)
    except OSError:
        return None
    if h.hexdigest() != digest(path, "sha512"):
        return None
    return {"file": name, "project": "curseforge", "version": number, "size": os.path.getsize(path), "sha1": sha1, "sha512": h.hexdigest(), "url": url}


def release_url(where, name):
    """The address of a release's file, None when `where` is not <allowed owner>/<repository>/<tag>."""
    owner, repo, tag = (where.split("/") + ["", "", ""])[:3]
    if where.count("/") != 2 or owner not in RELEASE_OWNERS or not all(re.match(r"^[A-Za-z0-9_][A-Za-z0-9._+-]{0,99}$", w) for w in (repo, tag)):
        return None
    return "%s%s/%s/releases/download/%s/%s" % (RELEASES, owner, repo, urllib.parse.quote(tag), urllib.parse.quote(name))


def release_files(path=None):
    """{SHA-256: (owner/repository/tag, file name)} of jars/github-releases.txt."""
    out = {}
    with open(path or RELEASE_FILES, encoding="utf-8") as f:
        for line in f:
            words = line.split("#")[0].split(None, 3)
            if words:
                out[words[0]] = (words[1] + "/" + words[2], words[3].strip())
    return out


def released(path, files):
    """The entry of a GitHub release for exactly these bytes, or None: the file its table names is downloaded once and compared."""
    sha256 = digest(path, "sha256")
    where, name = files.get(sha256, ("", ""))
    url, h, again = release_url(where, name), hashlib.sha512(), hashlib.sha256()
    if not url:
        return None
    try:
        with request(url) as r:
            for block in iter(lambda: r.read(1 << 20), b""):
                h.update(block)
                again.update(block)
    except OSError:
        return None
    if again.hexdigest() != sha256:
        return None
    return {"file": name, "project": "github", "version": where, "size": os.path.getsize(path), "sha1": digest(path, "sha1"), "sha256": sha256, "sha512": h.hexdigest(), "url": url}


def known_source(entry):
    """Whether the address is a file of one of the four sources, and of the project and version the entry names."""
    if entry["project"] == "mcarchive":
        return bool(re.match(r"^[0-9a-f]{64}$", entry["version"])) and entry["url"] == ARCHIVE + entry["version"] + "/" + urllib.parse.quote(entry["file"])
    if entry["project"] == "curseforge":
        return bool(re.match(r"^[1-9][0-9]{3,9}$", entry["version"])) and entry["url"] == curse_url(entry["version"], entry["file"])
    if entry["project"] == "github":
        url = release_url(entry["version"], entry["file"])
        return url is not None and entry["url"] == url and bool(re.match(r"^[0-9a-f]{64}$", entry.get("sha256", "")))
    return entry["url"].startswith(CDN + entry["project"] + "/versions/")


def pin(listing, folder=JARS):
    rows, hashes = parse_list(listing), {}
    for lines in rows.values():
        for status, _, _, path in lines:
            if status == "ok" and path not in hashes:
                hashes[path] = digest(path, "sha1")
    found = lookup(sorted(set(hashes.values())))
    os.makedirs(folder, exist_ok=True)
    written, numbers, releases = [], curse_files(), release_files()
    for suite, lines in sorted(rows.items()):
        jars, missing = [], []
        for status, ver, frag, path in lines:
            sha1 = hashes.get(path) if status == "ok" else None
            version = found.get(sha1)
            entry = next((f for f in version["files"] if f["hashes"]["sha1"] == sha1), None) if version else None
            other = (archived(path) or cursed(path, sha1, numbers) or released(path, releases)) if sha1 and not entry else None
            if other:
                jars.append({"line": [ver, frag], **other})
                continue
            if not entry:
                why = "not on Modrinth or MCArchive, and neither jars/curseforge.txt nor jars/github-releases.txt names it" if sha1 else "not on the machine that wrote this"
                missing.append({"line": [ver, frag], "file": os.path.basename(path) if sha1 else "", "why": why})
                continue
            # some files are listed with two slashes in front of data/
            jars.append({"line": [ver, frag], "file": os.path.basename(path), "project": version["project_id"], "version": version["id"],
                         "size": entry["size"], "sha1": sha1, "sha512": entry["hashes"]["sha512"], "url": entry["url"].replace("com//data/", "com/data/", 1)})
        path = os.path.join(folder, suite + ".json")
        if len(jars) * 2 < len(lines) or not jars or missing and folder == CLIENT:
            if os.path.isfile(path):
                os.remove(path)
            continue
        written.append(suite)
        # one line per jar, so a changed pin is one line of a diff
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write('{"suite": %s,\n "jars": [\n  %s\n ],\n "missing": [%s]}\n' % (json.dumps(suite), ",\n  ".join(map(json.dumps, jars)),
                                                                              "".join("\n  " + json.dumps(m) + ("," if m is not missing[-1] else "\n ") for m in missing)))
    return written


def problems(suite):
    """What is wrong with a suite's manifest, offline."""
    if not NAME.match(suite) or suite not in known():
        return ["%s: no manifest" % suite]
    doc, out = manifest(suite), []
    have = sorted(e["line"] for e in doc["jars"] + doc["missing"])
    if have != sorted(suite_lines(suite)):
        out.append("%s: the suite file changed since its jars were pinned (suite_jars.py pin)" % suite)
    return out + bad_entries(suite, doc)


def other_mod(fragment, file):
    """Whether `fragment` stands in the file name only inside a longer word: "Botania" in aiotbotania-1.14.4.jar is an add-on, not the mod."""
    frag, name = fragment.lower(), file.lower()
    return frag in name and frag[:1].isalpha() and not re.search(r"(?<![a-z])" + re.escape(frag), name)


def bad_entries(suite, doc):
    out, names = [], {}
    for e in doc["jars"]:
        if other_mod(e["line"][1], e["file"]):
            out.append("%s: '%s' took another mod's file, %s (name the file more exactly)" % (suite, e["line"][1], e["file"]))
        if not FILE.match(e["file"]) or not VERSION.match(e["line"][0]):
            out.append("%s: bad file or version: %s" % (suite, e["file"]))
        if "generator" in e:  # a test mod of the repository's own, built where it is used (download)
            if not (GENERATOR.match(e["generator"]) and os.path.isfile(os.path.join(HERE, e["generator"])) and e["sha512"] == e["generator"]):
                out.append("%s: bad generator: %s" % (suite, e["file"]))
        elif not (known_source(e) and re.match(r"^[0-9a-f]{128}$", e["sha512"]) and 0 < e["size"] <= MAX_BYTES):
            out.append("%s: bad source, hash or size: %s" % (suite, e["file"]))
        if names.setdefault((e["line"][0], e["file"].lower()), e["sha512"]) != e["sha512"]:
            out.append("%s: two different files named %s" % (suite, e["file"]))
    return out


def default_suites():
    with open(DEFAULT, encoding="utf-8") as f:
        return [l.split("#")[0].strip() for l in f if l.split("#")[0].strip()]


def why_left_out(name, reason):
    """One entry of left_out=: it goes into a workflow output and a log line, so what the input could smuggle in is replaced."""
    return re.sub(r"[^\w .,;:+()\[\]'/-]", "?", "%s: %s" % (name[:80], reason))[:300].replace("::", ":")


def chosen(text):
    """(the suites named in the input that can run, none twice; an entry for each that cannot). One wrong name must not cost the others their run."""
    words = [w for w in re.split(r"[\s,]+", text.strip()) if w] or ["default"]
    groups = {"default": default_suites(), "owed": [s for s in known() if s.startswith("owed-")]}
    out, left, have = [], {}, known()
    for w in words:
        for suite in groups.get(w, [w]):
            if suite in out or suite in left:
                continue
            if not NAME.match(suite) or not os.path.isfile(os.path.join(SUITES, suite + ".txt")):
                left[suite] = "unknown suite"
            elif suite not in have:
                left[suite] = "no manifest, its jars have no public source or are not pinned"
            else:
                bad = problems(suite)
                if bad:
                    left[suite] = "; ".join(b[len(suite) + 2:] if b.startswith(suite + ": ") else b for b in bad)
                else:
                    out.append(suite)
    if len(out) > MAX_SUITES:
        raise ValueError("%d suites, at most %d in one run" % (len(out), MAX_SUITES))
    return out, [why_left_out(n, r) for n, r in left.items()]


def print_plan(matrix, count, left):
    """The three outputs of a workflow's plan job; what is left out also in its log."""
    print("matrix=" + json.dumps(matrix))
    print("count=%d" % count)
    print("left_out=" + " | ".join(left))
    for l in left:
        print("left out: " + l, file=sys.stderr)


def fetch(suite, dest):
    """Downloads into <dest>/<version>/<file>; [(version, path)] in the order of the suite. A file that does not match raises."""
    bad = problems(suite)
    if bad:
        raise ValueError("; ".join(bad))
    return download(manifest(suite), dest)


def download(doc, dest):
    out = []
    for e in doc["jars"]:
        folder = os.path.join(dest, e["line"][0])
        path = os.path.join(folder, e["file"])
        os.makedirs(folder, exist_ok=True)
        if "generator" in e:
            subprocess.run([sys.executable, "-I", os.path.join(HERE, e["generator"]), folder], check=True)
        elif not (os.path.isfile(path) and digest(path, "sha512") == e["sha512"]):
            part = path + ".part"
            h, size = hashlib.sha512(), 0
            with request(e["url"]) as r, open(part, "wb") as f:
                for block in iter(lambda: r.read(1 << 20), b""):
                    size += len(block)
                    if size > e["size"]:
                        break
                    h.update(block)
                    f.write(block)
            if size != e["size"] or h.hexdigest() != e["sha512"] or "sha256" in e and digest(part, "sha256") != e["sha256"]:
                os.remove(part)
                raise ValueError("%s: not the pinned file (size or SHA-512 differs)" % e["file"])
            os.replace(part, path)
            time.sleep(0.2)
        out.append((e["line"][0], path))
    return out


def main(argv):
    command = argv[1] if len(argv) > 1 else ""
    if command in ("pin", "pin-client") and len(argv) == 3:
        with open(argv[2], encoding="utf-8", errors="replace") as f:
            print("%d manifests written" % len(pin(f.read(), CLIENT if command == "pin-client" else JARS)))
        return 0
    if command == "check":
        bad = [p for s in (argv[2:] or known()) for p in problems(s)]
        bad += ["default.txt: %s" % s for s in default_suites() if s not in known()] if not argv[2:] else []
        print("\n".join(bad) or "ok")
        return 1 if bad else 0
    if command == "table":
        for s in known():
            doc = manifest(s)
            print("%-22s %3d of %3d%s" % (s, len(doc["jars"]), len(doc["jars"]) + len(doc["missing"]),
                                          "" if not doc["missing"] else "   missing: " + ", ".join(m["file"] or m["line"][1] for m in doc["missing"])))
        return 0
    if command == "matrix":
        try:
            names, left = chosen(os.environ.get("SUITES", ""))
            print_plan({"suite": names}, len(names), left)
            if left:
                print("known: " + " ".join(known()), file=sys.stderr)
            return 0
        except ValueError as e:
            print(e, file=sys.stderr)
            return 2
    if command == "fetch" and len(argv) == 4:
        for ver, path in fetch(argv[2], argv[3]):
            print(ver, os.path.basename(path))
        return 0
    sys.stderr.write(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
