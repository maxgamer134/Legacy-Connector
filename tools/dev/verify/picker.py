#!/usr/bin/env python3
"""Jar picker of tools/dev/verify.sh: turns the lines of suite files into jar paths, aware of the Minecraft version of each line.

A suite line is `<ver> <fragment> [comment]` (`lib <fragment>` picks a native library from the library folder). The fragment is matched
case-insensitively against file names (`[` and `]` in a fragment match any single character, like the old glob). Each jar has an inferred
Minecraft version: from a version token in its file name (`1.12.2`, `1.7.10`, `b1.7.3`, ...), else from the folder it lies in (`test-mods-164`,
`1.12.2 test mods`, `run-subtest/mods/1.6.4`, ...), else a Minecraft version the layer does not host named in the file name of a jar in an
unlabelled folder (`1.21.1`, `mc1.17`: such a jar is never picked for a legacy line), else none (an unlabelled folder such as test-mods-issues).

Pick for a line with version V: jars labelled V win (search-folder order), then unlabelled jars; jars labelled with ANOTHER version are never
picked (a 1.4.7 Thermal Expansion for a 1.12.2 line). Among the jars of one tier, those whose name STARTS with the fragment (a leading tag or Minecraft
version aside) win over those that only hold it inside; the latter stay the fallback and are named in the note.

Status per line:
  ok       a jar was picked (a note lists other candidates when the pick was not unique: look at it)
  missing  no jar of that version matches (note lists jars of other versions that matched)
  setup    the pick is ambiguous in a way the picker cannot resolve: a line without a version (lib) matches jars of more than one Minecraft
           version, or several differently named unlabelled jars compete for a versioned line, or a pinned jar is absent while another
           version of it is there

A fragment that ends in .jar, .zip or .litemod pins the exact file name (case-insensitive): only a file of that name is picked, so a
different build of the same mod in some search folder can never stand in for the one the baseline was recorded with. When the pinned
file is absent but a file with the same name stem (the name before its first version number) is there, the line is "setup" and the note
names what was found: jar drift fails loudly instead of reading as a regression or a skip.

usage: picker.py resolve --search <dir> [<dir> ...] [--lib <dir>] [--big <dir>] -- <suite.txt> [<suite.txt> ...]
prints TSV lines `suite<TAB>status<TAB>ver<TAB>fragment<TAB>path<TAB>note`.
"""
import os, re, sys, zipfile

VERSIONS = ["1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.7.10", "1.7.2", "1.6.4", "1.5.2", "1.4.7", "1.3.2", "1.2.5", "1.1", "1.0", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.15.2", "1.14.4", "1.13.2", "b1.7.3"]
# the releases read as 1.2.5, 1.3.2, 1.4.7, 1.5.2 or 1.6.4 (loader NeighbourNames): only their folder names them, as "1.5.1" is a common version of a mod
NEIGHBOURS = ("1.2.1", "1.2.2", "1.2.3", "1.2.4", "1.3.1", "1.4", "1.4.1", "1.4.2", "1.4.3", "1.4.4", "1.4.5", "1.4.6", "1.5", "1.5.1", "1.6.1", "1.6.2", "1.6.3")
NAME_TOKEN = re.compile(r"(?<![\d.])(1\.(?:12\.2|11\.2|7\.10|6\.4|5\.2|4\.7|2\.5|20\.1|19\.2|18\.2|16\.5|15\.2|14\.4)|b1\.7\.3)(?![\d])")
# a Minecraft version the layer does not host (1.21.1 native libraries, 1.17.1 jars, ...) in the name of a jar of an unlabelled folder:
# the jar is labelled with it, so a loose fragment of a legacy line never picks it (three-part versions 1.13.x to 1.29.x, or mc1.21 / mc.1.21.1)
OTHER_TOKEN = re.compile(r"(?<!\d)(?<!\d\.)(1\.(?:1[3-9]|2\d)\.\d+)(?![\d])|mc[.-]?(1\.(?:1[3-9]|2\d))(?![\d.])", re.I)
# folder component (lower case) -> version
FOLDER = {
    "test-mods-1122": "1.12.2", "1.12.2 test mods": "1.12.2", "1.12.2": "1.12.2", "1.12.2-content": "1.12.2", "test-mods-1122-fetched": "1.12.2", "mods-1122": "1.12.2",
    "test-mods-164": "1.6.4", "1.6.4": "1.6.4", "test-mods-152": "1.5.2", "1.5.2": "1.5.2", "test-mods-147": "1.4.7", "1.4.7": "1.4.7",
    "test-mods-1112": "1.11.2", "1.11.2": "1.11.2", "test-mods-194": "1.9.4", "1.9.4": "1.9.4", "test-mods-189": "1.8.9", "1.8.9": "1.8.9", "test-mods-1102": "1.10.2", "1.10.2": "1.10.2", "1.3.2": "1.3.2", "1.2.5": "1.2.5", "1.1": "1.1", "1.0": "1.0", "test-mods-172": "1.7.2", "1.7.2": "1.7.2", "test-mods-1201": "1.20.1", "test-mods-1201-corpus": "1.20.1", "test-mods-1201-a": "1.20.1", "test-mods-1201-terramity": "1.20.1", "1.20.1": "1.20.1",
    "test-mods-1165": "1.16.5", "1.16.5": "1.16.5", "test-mods-1152": "1.15.2", "1.15.2": "1.15.2", "test-mods-1144": "1.14.4", "1.14.4": "1.14.4", "test-mods-1132": "1.13.2", "1.13.2": "1.13.2", "test-mods-b173": "b1.7.3", "b1.7.3": "b1.7.3", "test-mods-1710-extra": "1.7.10", "1.7.10": "1.7.10", "mods-1710": "1.7.10",
}


ATM9 = None

# a version-like word of a file name (1.12, 1.5.2, 4.2.3.5), the first one is usually the Minecraft version ("<mod>-<mc>-<modversion>")
VERSION_WORD = re.compile(r"(?<![\d.])\d+\.\d+(?:\.\d+)*(?![\d])")
_MCMOD = {}


def short_version(text):
    """A hosted Minecraft version named in full or by its major.minor when that names only one (1.12 -> 1.12.2; 1.7 names two: None)."""
    text = (text or "").strip()
    if text in VERSIONS:
        return text
    hits = [v for v in VERSIONS if not v.startswith("b") and v.rsplit(".", 1)[0] == text]
    return hits[0] if len(hits) == 1 else None


def mc_line(version):
    """The Minecraft line of a version: major.minor (1.7.2 and 1.7.10 are one line), b1.7.3 itself."""
    return version if version.startswith("b") else version.rsplit(".", 1)[0] if version.count(".") > 1 else version


def mcmod_version(path):
    """The Minecraft version a jar's own mcmod.info declares (`mcversion`), or None (no such file, a placeholder, unreadable)."""
    if path in _MCMOD:
        return _MCMOD[path]
    found = None
    try:
        import json
        with zipfile.ZipFile(path) as z:
            if "mcmod.info" in z.namelist():
                text = z.read("mcmod.info").decode("utf-8", "replace")
                try:
                    data = json.loads(text, strict=False)
                    mods = data.get("modList", []) if isinstance(data, dict) else data
                    names = {short_version(str(m.get("mcversion", ""))) for m in mods if isinstance(m, dict)} - {None}
                except ValueError:
                    names = {short_version(v) for v in re.findall(r'"mcversion"\s*:\s*"([^"]*)"', text)} - {None}
                found = names.pop() if len(names) == 1 else None
    except (OSError, ValueError, RuntimeError, KeyError, zipfile.BadZipFile):
        found = None
    _MCMOD[path] = found
    return found


def infer(path, atm9=None):
    atm9 = atm9 or ATM9
    name = os.path.basename(path)
    folder = None
    for comp in reversed(re.split(r"[\\/]", path)[:-1]):
        if comp in NEIGHBOURS:
            return comp
        if comp.lower() in FOLDER:
            folder = FOLDER[comp.lower()]
            break
    m = NAME_TOKEN.search(name)
    if m:
        # a mod's own version can read as a Minecraft version (Baubles-1.12-1.5.2, twilightforest-1.20.1 for 1.6.4). A version folder that
        # agrees with the token settles it. Else the jar's mcmod.info decides when it names another Minecraft line than the token (1.12
        # against 1.5.2); within one line (1.7.2 against 1.7.10) the name wins, since mcmod.info files are often left from an older
        # build. Then a version folder whose major.minor the name also carries (1.12), then a Minecraft major.minor written before the
        # token: the usual "<mod>-<mc>-<modversion>" order
        if folder == m.group(1):
            return folder
        declared = mcmod_version(path) if os.path.isfile(path) else None
        if declared and mc_line(declared) != mc_line(m.group(1)):
            return declared
        if folder and folder != m.group(1) and re.search(r"(?<![\d.])" + re.escape(folder.rsplit(".", 1)[0]) + r"(?![\d])", name):
            return folder
        first = VERSION_WORD.search(name)
        if first and first.start() < m.start() and m.group(1) != "b1.7.3":
            earlier = short_version(first.group(0))
            if earlier and earlier != m.group(1):
                return earlier
        return m.group(1)
    if atm9 and os.path.normpath(path).lower().startswith(os.path.normpath(atm9).lower()):
        return "1.20.1"
    if folder is None:
        m = OTHER_TOKEN.search(name)
        if m:
            return m.group(1) or m.group(2)
    return folder


def matcher(frag):
    rx = "".join("." if ch in "[]" else (".*" if ch == "*" else re.escape(ch)) for ch in frag)
    return re.compile(rx, re.I)


def listing(root):
    out = []
    for d, _, files in os.walk(root):
        for f in files:
            if f.lower().endswith((".jar", ".zip", ".litemod")):
                out.append(os.path.join(d, f).replace("\\", "/"))
    return sorted(out, key=str.lower)


# tags a file name may carry before the mod's name: "[1.7.10] ", "(Forge) ", "1.12.2-", "mc1.12-"
NAME_PREFIX = re.compile(r"^(?:\[[^\]]*\]|\([^)]*\)|(?:mc)?\d+(?:\.\d+)+|[\s_+-])+", re.I)


def starts_name(rx, path):
    """Whether the fragment matches at the start of the file name (a leading tag or Minecraft version aside)."""
    base = os.path.basename(path)
    return bool(rx.match(base) or rx.match(NAME_PREFIX.sub("", base)))


def prefer_start(rx, cands):
    """(preferred, passed over): the candidates that match at the start of their name when there are such, else all of them. A fragment
    otherwise matches anywhere: "Baubles-1.12" picked ActuallyBaubles-1.12-1.1.jar."""
    start = [c for c in cands if starts_name(rx, c[0])]
    if not start:
        return cands, []
    return start, [c for c in cands if not starts_name(rx, c[0])]


def inside_note(passed):
    return ("passed over (the fragment matches inside the name only): " + "; ".join(p for p, _ in passed[:3])) if passed else ""


PINNED = (".jar", ".zip", ".litemod")
# the name stem of a jar: everything before the first version number ("CodeChickenCore-1.7.10-1.0.7.48-universal.jar" -> "codechickencore")
STEM = re.compile(r"^(.*?)[-_ +]*(?:v|mc|r)?\d", re.I)


def stem(name):
    m = STEM.match(name)
    return (m.group(1) if m else os.path.splitext(name)[0]).lower().rstrip("-_ +")


def pick(ver, frag, roots, lib_root=None):
    """roots: ordered list of (path, files). Returns (status, path, note)."""
    pinned = frag.lower().endswith(PINNED) and "[" not in frag and "*" not in frag
    rx = matcher(frag)
    cands = []
    near = []
    for r, files in (roots if ver != "lib" else [(lib_root, listing(lib_root) if lib_root and os.path.isdir(lib_root) else [])]):
        for p in files:
            base = os.path.basename(p)
            if pinned:
                if base.lower() == frag.lower():
                    cands.append((p, infer(p)))
                elif stem(base) and stem(base) == stem(frag) and base.lower().endswith(os.path.splitext(frag)[1].lower()) \
                        and infer(p) in (None, ver if ver in VERSIONS or ver in NEIGHBOURS else infer(p)):
                    near.append(p)
            elif rx.search(base):
                cands.append((p, infer(p)))
    if not cands:
        if near:
            return "setup", near[0], "pinned %s is absent; other builds of it are there (put the pinned file in a search folder, or re-pin and re-record): %s" % (
                frag, "; ".join(os.path.basename(p) for p in near[:4]))
        return "missing", "", ""
    real = ver in VERSIONS or ver in NEIGHBOURS

    def notes(*parts):
        return "; ".join(x for x in parts if x)

    if not real:
        versions = {v for _, v in cands if v}
        if len(versions) > 1:
            return "setup", cands[0][0], "fragment matches jars of %d Minecraft versions (%s) and the line gives none: %s" % (
                len(versions), ", ".join(sorted(versions)), "; ".join(p for p, _ in cands[:4]))
        cands, passed = prefer_start(rx, cands)
        names = {os.path.basename(p).lower() for p, _ in cands}
        return "ok", cands[0][0], notes(("also matches " + "; ".join(p for p, _ in cands[1:4])) if len(names) > 1 else "", inside_note(passed))
    exact = [c for c in cands if c[1] == ver]
    other = [c for c in cands if c[1] and c[1] != ver]
    unknown = [c for c in cands if not c[1]]
    if exact:
        exact, passed = prefer_start(rx, exact)
        names = {os.path.basename(p).lower() for p, _ in exact}
        note = ("also matches " + "; ".join(p for p, _ in exact[1:4])) if len(names) > 1 else ""
        return "ok", exact[0][0], notes(note, inside_note(passed))
    if unknown:
        unknown, passed = prefer_start(rx, unknown)
        names = {os.path.basename(p).lower() for p, _ in unknown}
        if len(names) > 1:
            return "setup", unknown[0][0], "%d differently named jars of no known Minecraft version match (first wins, may be wrong): %s" % (
                len(names), "; ".join(p for p, _ in unknown[:4]))
        note = ""
        if other:
            note = "unlabelled pick; jars of other versions also match and were ignored: " + "; ".join(p for p, _ in other[:3])
        return "ok", unknown[0][0], notes(note, inside_note(passed))
    if pinned and other:
        # the full file name is the jar the author means; its own version can read as a Minecraft one (Botania-1.13.7-GTNH-pre.jar for 1.7.10)
        return "ok", other[0][0], "taken by its full file name; the version in it reads as Minecraft %s" % other[0][1]
    return "missing", "", "only jars of other Minecraft versions match: " + "; ".join("%s (%s)" % (p, v) for p, v in other[:4])


def parse_suite(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    for line in lines:
        # the fragment is the rest of the line: jar names may hold spaces ("Botania r1.10-363.jar" read as "Botania" matched another jar)
        p = line.strip().split(None, 1)
        if len(p) < 2 or p[0].startswith("#"):
            continue
        yield p[0], p[1]


def main(argv):
    if len(argv) < 2 or argv[1] != "resolve":
        sys.stderr.write(__doc__)
        return 2
    search, lib, big, atm9, suites = [], None, None, None, []
    mode = None
    for a in argv[2:]:
        if a in ("--search", "--lib", "--big", "--atm9", "--"):
            mode = a
            continue
        if mode == "--search":
            search.append(a)
        elif mode == "--lib":
            lib = a
        elif mode == "--big":
            big = a
        elif mode == "--atm9":
            atm9 = a
        else:
            suites.append(a)
    global ATM9
    ATM9 = atm9
    ordered = [d for d in search + ([big] if big else []) + ([atm9] if atm9 else []) if os.path.isdir(d)]
    roots = [(d, listing(d)) for d in ordered]
    for s in suites:
        name = os.path.splitext(os.path.basename(s))[0]
        for ver, frag in parse_suite(s):
            status, path, note = pick(ver, frag, roots, lib)
            print("\t".join([name, status, ver, frag, path, note.replace("\t", " ")]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
