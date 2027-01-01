#!/usr/bin/env python3
"""What the KubeJS scripts of public packs call, per Minecraft version, and how much of it the native KubeJS 2101 or the layer answers.

usage: kubejs_corpus.py fetch <dir>                 clone the kubejs/ scripts of tools/compat/kubejs-packs.tsv (sparse, scripts only)
       kubejs_corpus.py count <dir> [--mc 1.20.1] [--top 60] [--kind event|global|member] [--json out.json]
       kubejs_corpus.py answered <dir> --api <api.json> [--missing 40]

The scripts are other people's work: a local corpus for counting only. Keep the folder gitignored (build/ or test-mods-*), never commit or
redistribute it; the files are data, nothing in them is run. Run this tool with python -I.

A call is counted under one of these keys:
  on:<event>          a handler registration, on:recipes (onEvent / events.listen) or on:ServerEvents.recipes
  <event>#<member>    a member of the event object inside that handler, recipes#shaped, ServerEvents.tags#add
  <Global>.<member>   a member of a global the file does not declare itself, Item.of, Utils.server
  .<member>           a member of anything else (a player, a stack, a builder); JavaScript's own members are left out
'answered' reads the surface written by tools/compat/kubejs_api.py (names KubeJS 2101 answers, names the layer adds) and prints the share per
version, before (native alone) and after (with the layer).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, json, pathlib, re, subprocess, sys

PACKS = pathlib.Path(__file__).with_name("kubejs-packs.tsv")
FOLDERS = ("server_scripts", "client_scripts", "startup_scripts", "scripts")

TOKEN = re.compile(r"""
    (?P<ws>\s+|//[^\n]*|/\*.*?\*/)
  | (?P<str>"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`(?:\\.|[^`\\])*`)
  | (?P<num>\d[\w.]*)
  | (?P<id>[A-Za-z_$][\w$]*)
  | (?P<op>=>|\?\.|\.\.\.|[^\s\w$])
""", re.X | re.S)

JS_MEMBERS = set("""length push pop shift unshift slice splice concat join map filter forEach reduce reduceRight some every find findIndex indexOf lastIndexOf includes sort
reverse keys values entries flat flatMap fill split replace replaceAll toLowerCase toUpperCase trim startsWith endsWith substring substr charAt charCodeAt match
matchAll test exec toString toFixed padStart padEnd repeat hasOwnProperty call apply bind assign freeze from isArray prototype then parse stringify floor ceil round
random min max abs pow sqrt PI has get set add delete clear size name message stack next done value constructor search localeCompare""".split())
JS_GLOBALS = set("""Math JSON Object Array String Number Boolean Date RegExp Map Set WeakMap Symbol Promise Error TypeError parseInt parseFloat isNaN undefined NaN this
super arguments Reflect Proxy globalThis Infinity""".split())
KEYWORDS = set("""var let const function return if else for while do switch case break continue new delete typeof instanceof in of try catch finally throw void null true false
class extends default yield async await import export with debugger""".split())


def tokens(text):
    out, line, pos = [], 1, 0
    prev = None
    while pos < len(text):
        # a regular expression literal: a slash where a value may begin
        if text[pos] == "/" and text[pos:pos + 2] not in ("//", "/*") and (prev is None or prev[1] in "(,=:[!&|?{};+" or prev[1] in ("return", "=>")):
            m = re.compile(r"/(?:\\.|\[(?:\\.|[^\]\\\n])*\]|[^/\\\n\[])+/[a-z]*").match(text, pos)
            if m:
                prev = ("str", m[0], line)
                out.append(prev)
                pos = m.end()
                continue
        m = TOKEN.match(text, pos)
        if not m:
            pos += 1
            continue
        if m.lastgroup != "ws":
            prev = (m.lastgroup, m[0], line)
            out.append(prev)
        line += m[0].count("\n")
        pos = m.end()
    return out


def param(tok, i):
    """The first parameter's name of a function that begins at token i ('e =>', '(e) =>', 'function (e)'), with the index after it."""
    n = len(tok)
    if i >= n:
        return None
    if tok[i][1] == "function":
        i += 1
        if i < n and tok[i][0] == "id":
            i += 1
        return (tok[i + 1][1], i + 2) if i + 1 < n and tok[i][1] == "(" and tok[i + 1][0] == "id" else None
    if tok[i][0] == "id" and i + 1 < n and tok[i + 1][1] == "=>":
        return tok[i][1], i + 1
    if tok[i][1] == "(" and i + 3 < n and tok[i + 1][0] == "id" and tok[i + 2][1] in (")", ","):
        j = i + 2
        while j < n and tok[j][1] != ")":
            j += 1
        if j + 1 < n and tok[j + 1][1] == "=>":
            return tok[i + 1][1], j + 1
    return None


ADDON_EVENTS = ("ponder", "morejs", "lootjs", "gamephases", "ftbquests", "entityjs", "almostunified", "kjsextras", "gtceu")
ADDON_GROUPS = ("Ponder", "LootJS", "MoreJS")


def calls(text):
    """Yields (key, line) for one script. What a handler of an add-on's event and a call after event.recipes.<mod>.<type>(...) name belongs to
    the add-on: addon:<key>, recipe:<mod>.<type>#<call>."""
    tok = tokens(text)
    chain, skip = {}, set()  # token index -> its recipe type
    for i in range(1, len(tok) - 6):
        camel = re.match(r"([a-z0-9]+)([A-Z]\w*)$", tok[i + 2][1])
        if tok[i][1] == "recipes" and tok[i - 1][1] == "." and tok[i + 1][1] == "." and tok[i + 3][1] == "(" and camel:
            chain[i + 2] = name = camel.group(1) + "." + re.sub(r"(?<=.)([A-Z])", r"_\1", camel.group(2)).lower()
            j = i + 3
        elif tok[i][1] == "recipes" and i and tok[i - 1][1] == "." and tok[i + 1][1] == "." and tok[i + 3][1] == "." and tok[i + 5][1] == "(":
            name = tok[i + 2][1] + "." + tok[i + 4][1]
            skip.add(i + 2)
            chain[i + 4] = name
            j = i + 5
        else:
            continue
        if j:
            while j < len(tok) and tok[j][1] == "(":
                d = 0
                while j < len(tok):
                    d += {"(": 1, ")": -1}.get(tok[j][1], 0)
                    j += 1
                    if not d:
                        break
                if j + 2 < len(tok) and tok[j][1] == "." and tok[j + 2][1] == "(":
                    if tok[j + 1][1] != "id" and "#" not in chain.get(j + 1, ""):
                        chain[j + 1] = name + "#" + tok[j + 1][1]
                    j += 2
                else:
                    break
    for key, line, i, event in raw_calls(tok):
        if i in skip:
            continue
        if i in chain:
            yield "recipe:" + chain[i], line
        elif event and event.lower().startswith(ADDON_EVENTS) and not key.startswith("on:"):
            yield "addon:" + key, line
        else:
            yield key, line


def raw_calls(tok):
    n = len(tok)
    declared = set()
    for i, (k, v, _) in enumerate(tok):
        if v in ("let", "const", "var", "function", "class") and i + 1 < n and tok[i + 1][0] == "id":
            declared.add(tok[i + 1][1])
        if v in ("let", "const", "var") and i + 1 < n and tok[i + 1][1] in "{[":
            j = i + 2
            while j < n and tok[j][1] not in "}]":
                if tok[j][0] == "id":
                    declared.add(tok[j][1])
                j += 1
    # events in force: (parameter name, event, depth at which the handler's call closes)
    scopes, depth, i = [], 0, 0
    while i < n:
        kind, v, line = tok[i]
        if v in ("(", "{", "["):
            depth += 1
        elif v in (")", "}", "]"):
            depth -= 1
            while scopes and scopes[-1][2] > depth:
                scopes.pop()
        if kind == "id" and v not in KEYWORDS:
            before = tok[i - 1][1] if i else ""
            after = tok[i + 1][1] if i + 1 < n else ""
            if before in (".", "?."):
                owner = tok[i - 2] if i > 1 else ("", "", 0)
                first = owner[0] == "id" and (i < 3 or tok[i - 3][1] not in (".", "?."))
                scope = next((s for s in reversed(scopes) if s[0] == owner[1]), None) if first else None
                if scope:
                    yield scope[1] + "#" + v, line, i, scopes[0][1] if scopes else None
                elif first and owner[1] in ("event", "e") and owner[1] not in declared:
                    yield "?#" + v, line, i, scopes[0][1] if scopes else None
                elif first and owner[1][:1].isupper() and owner[1] not in declared and owner[1] not in JS_GLOBALS:
                    if not (owner[1].endswith("Events") or owner[1].endswith("events") or owner[1] in ADDON_GROUPS):
                        yield owner[1] + "." + v, line, i, scopes[0][1] if scopes else None
                elif first and owner[1] in LOWER_GLOBALS and owner[1] not in declared:
                    if (owner[1], v) != ("events", "listen"):
                        yield owner[1] + "." + v, line, i, scopes[0][1] if scopes else None
                elif v not in JS_MEMBERS and not (first and owner[1] in JS_GLOBALS):
                    yield "." + v, line, i, scopes[0][1] if scopes else None
            # registrations
            event = None
            if v == "onEvent" and after == "(" and before not in (".", "?.") or v == "listen" and after == "(" and i > 1 and tok[i - 2][1] == "events":
                j = i + 2
                names = []
                while j < n and (tok[j][0] == "str" or tok[j][1] in ("[", "]", ",")):
                    if tok[j][0] == "str":
                        names.append(tok[j][1][1:-1])
                    j += 1
                for name in names:
                    yield "on:" + name, line, i, scopes[0][1] if scopes else None
                event = names[0] if names else None
            elif after == "(" and before == "." and i > 1 and tok[i - 2][0] == "id" and (tok[i - 2][1].endswith("Events") or tok[i - 2][1] in ADDON_GROUPS):
                event = tok[i - 2][1] + "." + v
                yield "on:" + event, line, i, scopes[0][1] if scopes else None
                j = i + 2
                d = 0
                while j < n and param(tok, j) is None:  # an extra id before the handler
                    if tok[j][1] in "([{":
                        d += 1
                    elif tok[j][1] in ")]}":
                        d -= 1
                        if d < 0:
                            break
                    j += 1
            if event:
                p = param(tok, j) if j < n else None
                if p:
                    scopes.append((p[0], event, depth + 1))
            elif v == "onForgeEvent" and after == "(":
                yield "on:onForgeEvent", line, i, scopes[0][1] if scopes else None
        i += 1


LOWER_GLOBALS = {"utils", "text", "item", "block", "ingredient", "fluid", "uuid", "json", "nbt", "facing", "client", "server", "settings", "console", "events", "mod", "global"} - {
    "item", "block", "text", "server", "fluid", "mod", "global", "json", "nbt"}


def scripts(root, mc=None):
    for vdir in sorted(root.iterdir()):
        if not vdir.is_dir() or mc and vdir.name != mc:
            continue
        for pack in sorted(vdir.iterdir()):
            whole = pack.name.endswith(".js") or "kubejs_events" in pack.name  # a repository that is one script
            for f in sorted(pack.rglob("*.js")):
                rel = f.relative_to(pack)
                if ".git" in rel.parts or "probe" in rel.parts or "node_modules" in rel.parts:
                    continue
                if whole or any(p in FOLDERS for p in rel.parts[:-1]) and "kubejs" in [p.lower() for p in rel.parts] \
                        or re.search(r"(?:^|/)kubejs/(?:startup|client|data/[^/]+/kubejs)/", rel.as_posix()):  # 1.14 and 1.15
                    yield vdir.name, pack.name, f


def fetch(root):
    for line in PACKS.read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        version, repo = line.split("\t")
        out = root / version / repo.replace("/", "__")
        if out.exists():
            continue
        out.parent.mkdir(parents=True, exist_ok=True)
        git = ["git", "-c", "core.longpaths=true"]
        ok = subprocess.run(git + ["clone", "-q", "--filter=blob:none", "--no-checkout", "--depth", "1", "https://github.com/" + repo, str(out)]).returncode == 0
        if ok:
            subprocess.run(git + ["-C", str(out), "sparse-checkout", "set", "--no-cone", "*.js"], check=False)
            subprocess.run(git + ["-C", str(out), "checkout", "-q"], check=False)
        print(version, repo, len(list(out.rglob("*.js"))) if ok else "FAILED")


OWN = re.compile(r"(?:^|[{,\s])([A-Za-z_$][\w$]*)\s*:|\.([A-Za-z_$][\w$]*)\s*=(?!=)|(?:const|let|var|function|class)\s+([A-Za-z_$][\w$]*)")


def collect(root, mc=None):
    """version -> key -> [uses, packs, a place]; members and globals a pack's own scripts define are left out: no KubeJS has to answer them."""
    per, files, packs = {}, collections.Counter(), {}
    for version, pack, f in scripts(root, mc):
        packs.setdefault((version, pack), []).append((f, f.read_text(encoding="utf-8", errors="replace")))
    for (version, pack), read in packs.items():
        own = {n for _, text in read for m in OWN.findall(text) for n in m if n}
        for f, text in read:
            files[version] += 1
            for key, line in calls(text):
                if key[0] == "." and key[1:] in own or key[0].isupper() and "#" not in key and key.split(".")[0] in own:
                    continue
                e = per.setdefault(version, {}).setdefault(key, [0, set(), f"{pack}/{f.name}:{line}"])
                e[0] += 1
                e[1].add(pack)
    return per, files


def kind(key):
    return "event" if key.startswith("on:") or "#" in key else "member" if key.startswith(".") else "global"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("mode", choices=["fetch", "count", "answered"])
    ap.add_argument("dir", type=pathlib.Path)
    ap.add_argument("--mc")
    ap.add_argument("--top", type=int, default=60)
    ap.add_argument("--kind", choices=["event", "global", "member"])
    ap.add_argument("--json", type=pathlib.Path)
    ap.add_argument("--api", type=pathlib.Path)
    ap.add_argument("--missing", type=int, default=0)
    a = ap.parse_args()
    if a.mode == "fetch":
        fetch(a.dir)
        return
    per, files = collect(a.dir, a.mc)
    if a.json:
        a.json.write_text(json.dumps({v: {k: [e[0], len(e[1]), e[2]] for k, e in t.items()} for v, t in per.items()}, indent=0), encoding="utf-8")
    if a.mode == "count":
        for version, table in per.items():
            print(f"== {version}: {files[version]} files, {sum(e[0] for e in table.values())} calls, {len(table)} names")
            rows = [(len(e[1]), e[0], k, e[2]) for k, e in table.items() if not a.kind or kind(k) == a.kind]
            for packs, uses, key, place in sorted(rows, key=lambda r: (-r[0], -r[1]))[:a.top]:
                print(f"{packs:3} {uses:6}  {key:50} {place}")
        return
    sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # python -I leaves the script's own folder out
    import kubejs_api
    api = kubejs_api.Surface(json.loads(a.api.read_text(encoding="utf-8")))
    print(f"{'version':8} {'files':>6} {'calls':>8} {'native':>8} {'layer':>8}   calls of other mods' event groups (not counted)")
    for version, table in per.items():
        others = sum(e[0] for k, e in table.items() if api.addon(k))
        table = {k: e for k, e in table.items() if not api.addon(k)}
        total = sum(e[0] for e in table.values()) or 1
        native = sum(e[0] for k, e in table.items() if api.native(k))
        layer = sum(e[0] for k, e in table.items() if api.native(k) or api.layer(k))
        print(f"{version:8} {files[version]:6} {total:8} {100 * native / total:7.1f}% {100 * layer / total:7.1f}%   {others}")
        rows = [(len(e[1]), e[0], k, e[2]) for k, e in table.items() if not (api.native(k) or api.layer(k))]
        for packs, uses, key, place in sorted(rows, key=lambda r: (-r[0], -r[1]))[:a.missing]:
            print(f"    {packs:3} {uses:6}  {key:50} {place}")


if __name__ == "__main__":
    main()
