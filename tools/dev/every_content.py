#!/usr/bin/env python3
"""One test client per mod, each going through everything its mod adds (screenshot scenario "every", EveryContentTest).

usage: every_content.py --jars <folder> [--jars <folder>]... --out <folder> [--native <jar or folder>]... [--library <jar or folder>]... [--extra mod=id,id]...
                        [--only <name part>,...] [--plan] [--report] [--again]

--jars     folders (searched with their sub folders) holding the pack's Forge 1.7.10 and 1.12.2 jars; NeoForge jars in them are ignored
--native   NeoForge jars every client gets (a recipe viewer, the libraries the layer bridges to)
--library  NeoForge jars only the clients of mods that require them get (by the mod ids in their neoforge.mods.toml)
--extra    ids of further mods of the pack one mod is tested with (an optional mod its content hangs on)
--out      results, one folder per mod: shots/, latest.log, crash-reports/, run.log and result.json
--plan     prints each mod with the jars its client would get, starts nothing
--report   prints the table of the results in --out, starts nothing
--again    runs mods that already have a result once more

Each client gets the mod, the mods it requires (read from its @Mod annotation, recursively, found among --jars and --library) and --native, nothing else.
Start the script several times at once with the same --out for clients side by side: every copy takes the next mod nobody has taken. The clients
are started by tools/dev/pack-shots.sh (one build of the checkout, then plain java), whose settings (PERFMODS, NOPERF, HEAP...) apply.
"""
import argparse, json, os, re, shutil, struct, subprocess, sys, time, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LOADERS = {"forge", "fml", "minecraft", "mcp", "minecraftforge"}


def mod_annotations(data):
    """(annotation type, {element: string value}) of a class file's class annotations; only string elements are read."""
    n, at, pool, i = struct.unpack(">H", data[8:10])[0], 10, {}, 1
    while i < n:
        tag = data[at]
        if tag == 1:
            size = struct.unpack(">H", data[at + 1:at + 3])[0]
            pool[i] = data[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        else:
            at += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3}[tag]
            if tag in (5, 6):
                i += 1
        i += 1

    def u2():
        nonlocal at
        at += 2
        return struct.unpack(">H", data[at - 2:at])[0]

    def attributes():
        nonlocal at
        out = []
        for _ in range(u2()):
            name = pool.get(u2())
            size = struct.unpack(">I", data[at:at + 4])[0]
            out.append((name, at + 4))
            at += 4 + size
        return out

    def value():
        nonlocal at
        tag = chr(data[at])
        at += 1
        if tag == "e":
            u2(), u2()
        elif tag == "@":
            annotation()
        elif tag == "[":
            for _ in range(u2()):
                value()
        else:
            got = u2()
            return pool.get(got) if tag == "s" else None

    def annotation():
        kind = pool.get(u2())
        found = {}
        for _ in range(u2()):
            key = pool.get(u2())
            found[key] = value()
        return kind, found

    at += 6
    interfaces = u2()
    at += 2 * interfaces
    for _ in range(2):  # fields, methods
        for _ in range(u2()):
            at += 6
            attributes()
    out = []
    for name, start in attributes():
        if name == "RuntimeVisibleAnnotations":
            at = start
            out += [annotation() for _ in range(u2())]
    return out


def required(text):
    """Ids a dependencies string requires ("required-after:Baubles@[1.0,);after:NEI" -> {baubles})."""
    out = set()
    for part in (text or "").split(";"):
        m = re.match(r"\s*required[a-z-]*\s*:\s*([^@\s]+)", part)
        if m and m.group(1).lower() not in LOADERS:
            out.add(m.group(1).lower())
    return out


def read_jar(path):
    """{path, version, ids, needs}, or None for a jar that is no Forge 1.7.10 or 1.12.2 mod."""
    ids, needs, old, new = [], set(), 0, 0
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        if "META-INF/neoforge.mods.toml" in names or "META-INF/mods.toml" in names:
            return None
        for name in names:
            if not name.endswith(".class"):
                continue
            data = z.read(name)
            old += b"cpw/mods/fml/" in data
            new += b"net/minecraftforge/fml/" in data
            if b"fml/common/Mod;" not in data:
                continue
            for kind, found in mod_annotations(data):
                if kind and kind.endswith("fml/common/Mod;") and found.get("modid"):
                    ids.append(found["modid"])
                    needs |= required(found.get("dependencies"))
    if not old and not new:
        return None
    ids = sorted({i.lower() for i in ids})
    return {"path": path, "version": "1.12.2" if new > old else "1.7.10", "ids": ids, "needs": needs - set(ids)}


def jars_in(given):
    return [Path(given)] if Path(given).is_file() else sorted(Path(given).glob("*.jar"))


def libraries(given):
    """{mod id: jar} of the NeoForge jars in --library."""
    out = {}
    for jar in (j for g in given for j in jars_in(g)):
        with zipfile.ZipFile(jar) as z:
            if "META-INF/neoforge.mods.toml" in z.namelist():
                text = z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace").split("[[dependencies")[0]
                for i in re.findall(r'modId\s*=\s*"([^"]+)"', text):
                    out.setdefault(i.lower(), jar)
    return out


def collect(folders):
    mods, seen = [], set()
    for folder in folders:
        for jar in sorted(Path(folder).rglob("*.jar")):
            if jar.name.lower() in seen:
                continue
            seen.add(jar.name.lower())
            mod = read_jar(jar)
            if mod:
                mod["name"] = re.sub(r"[^A-Za-z0-9.-]+", "_", jar.stem).strip("_")
                mods.append(mod)
    return mods


def with_requirements(mod, mods, extra):
    """The jars of the mod's client and the ids nothing in the pack has (bridged by the layer, given by --native, or missing)."""
    jars, missing, todo = [mod], set(), sorted(mod["needs"] | extra)
    done = set()
    while todo:
        wanted = todo.pop(0)
        if wanted in done or any(wanted in j["ids"] for j in jars if j["version"] == mod["version"]):
            continue
        done.add(wanted)
        found = [m for m in mods if wanted in m["ids"]]
        found.sort(key=lambda m: m["version"] != mod["version"])  # the build for the mod's own version first
        if not found:
            missing.add(wanted)
            continue
        if found[0] not in jars:
            jars.append(found[0])
            todo += sorted(found[0]["needs"])
    return jars, missing


def failed_mods(text):
    """The ids the layer's own summary names as not loaded."""
    m = re.findall(r"legacy mod\(s\) failed to load and are disabled: (.+?)\.(?: ===| See |$)", text, re.M)
    return sorted({i.lower() for line in m for i in re.findall(r"([^\s,(]+) \([^)]*\)", line)})


def undeclared(text, jars, mods):
    """The pack's jars that hold a class the client did not find: a library a mod needs without declaring it. Asked only when a mod or its coremod failed,
    since mods also look for classes of mods they merely support."""
    # a mixin whose target is absent ("Error loading class") is a mod's optional support for another one
    lines = "\n".join(l for l in text.splitlines() if "Error loading class" not in l)
    wanted = {c.replace(".", "/") + ".class" for c in re.findall(r"(?:NoClassDefFoundError|ClassNotFoundException): ([\w$./]+)", lines)}
    out = []
    for m in mods:
        if m not in jars and m["version"] == jars[0]["version"] and wanted:
            with zipfile.ZipFile(m["path"]) as z:
                if wanted & set(z.namelist()):
                    out.append(m)
    return out


def not_loaded(mod, text):
    return sorted({i.lower() for i in mod["ids"]} & set(failed_mods(text)))


def read_text(log):
    return log.read_text("utf-8", "replace") if log.is_file() else ""


def read_log(log):
    """What the scenario logged, as numbers for the table."""
    text = read_text(log)
    lines = text.splitlines()

    def number(pattern):
        m = re.findall(pattern, text)
        return int(m[-1]) if m else None

    machine = re.findall(r"MACHINE TEST summary: (\d+) machine\(s\), (\d+) produced[^,]*, (\d+) are[^,]*, (\d+) did not, (\d+) made[^,]*, (\d+) cat", text)
    return {
        "done": "EVERY DONE" in text,
        "stacks": number(r"EVERY SUMMARY stacks: (\d+)"), "stacks_shown": number(r"EVERY SUMMARY items: (\d+)"),
        "blocks": number(r"EVERY SUMMARY blocks: (\d+)"), "blocks_no_item": number(r"item stack\(s\), (\d+) that no item"),
        "armor_and_tools": number(r"EVERY SUMMARY stands: (\d+)"), "screens": number(r"EVERY SUMMARY screens: (\d+)"),
        "machines": [int(n) for n in machine[-1]] if machine else None, "uses": number(r"EVERY SUMMARY uses: (\d+)"),
        "item_problems": sum("EVERY ITEM PROBLEM" in l for l in lines), "block_problems": sum("EVERY BLOCK PROBLEM" in l for l in lines),
        "machines_not_proven": sorted(set(re.findall(r"MACHINE TEST: (?:FAIL|OTHER) (\S+)", text))),
        # blocks with a screen that no recipe viewer category names: their recipes, if any, are in no data the test can read
        "screens_without_recipes": sorted(set(re.findall(r"EVERY SCREEN (?!PROBLEM)(\S+)", text)) - set(re.findall(r"MACHINE TEST: [A-Z]+ (\S+:\S+)", text))),
        "screen_problems": sum("EVERY SCREEN PROBLEM" in l for l in lines),
        "errors": sum("/ERROR]" in l for l in lines), "last": next((l for l in reversed(lines) if "EVERY" in l or "MACHINE TEST" in l), "")[:300],
    }


def run(mod, jars, native, out):
    folder = out / mod["name"]
    pack = folder / "pack"
    shutil.rmtree(folder, ignore_errors=True)
    for m in jars:
        (pack / m["version"]).mkdir(parents=True, exist_ok=True)
        shutil.copy2(m["path"], pack / m["version"] / m["path"].name)
    for jar in native:
        shutil.copy2(jar, pack / jar.name)
    game = ROOT / ("run-pack-every-" + mod["name"])
    env = dict(os.environ, PACK=str(pack), NAME="every-" + mod["name"], SCENARIO="every", MODS=",".join(i for i in mod["ids"] if "|" not in i) or mod["name"])
    for key, value in {"HEAP": "4G", "WIDTH": "854", "HEIGHT": "480", "MAXRUN": "7200", "STALL": "900"}.items():
        env.setdefault(key, value)
    began = time.time()
    options, crashed_on = env.get("JVM_EXTRA", ""), []
    for part in range(6):
        with open(folder / "run.log", "a", encoding="utf-8") as log:
            for _ in range(40):
                code = subprocess.run(["bash", "tools/dev/pack-shots.sh"], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL).returncode
                if code != 3 or (game / "logs" / "latest.log").is_file():
                    break
                time.sleep(30)  # not enough free memory yet
        suffix = f"-{part}" if part else ""
        for name in ("shots", "crash-reports"):
            (folder / name).mkdir(exist_ok=True)
            for f in (game / name).glob("*.*"):
                shutil.move(str(f), str(folder / name / f.name))
        for name in ("latest.log", "stall-threads.txt"):
            if (game / "logs" / name).is_file():
                shutil.move(str(game / "logs" / name), str(folder / name.replace(".", suffix + ".")))
        shutil.rmtree(game, ignore_errors=True)
        # a crash while an item is used ends the client: the items after it get another one
        text = read_text(folder / f"latest{suffix}.log")
        last = re.findall(r"EVERY USE (\d+) (\S+)", text)
        shown = re.findall(r"EVERY ((?:unlisted|bare)_\d+)", text)
        if not last and shown:
            last = [("-1", shown[-1])]  # among the blocks no creative tab offers: what is left is to use the items
        if read_log(folder / f"latest{suffix}.log")["done"] or not last:
            break
        crashed_on.append(last[-1][1])
        env["JVM_EXTRA"] = f"{options} -Dlegacyconnector.shotUsesFrom={int(last[-1][0]) + 1}".strip()
    shutil.rmtree(pack, ignore_errors=True)
    failed = not_loaded(mod, read_text(folder / "latest.log"))
    result = {"name": mod["name"], "ids": mod["ids"], "version": mod["version"], "with": [m["name"] for m in jars[1:]], "exit": code, "stopped_while_using": crashed_on,
              "seconds": round(time.time() - began), "crashes": len(list((folder / "crash-reports").glob("*.txt"))),
              "shots": len(list((folder / "shots").glob("*.png"))), **read_log(folder / "latest.log")}
    if len(crashed_on) and part:
        result["done"] = read_log(folder / f"latest-{part}.log")["done"]
    result["not_loaded"] = failed
    if failed:
        result["done"] = False
    (folder / "result.json").write_text(json.dumps(result, indent=1), "utf-8")
    return result


def finished(result):
    """False without a result, and for a mod that did not load: the next run tries it again."""
    if not result.is_file():
        return False
    r = json.loads(result.read_text("utf-8"))
    return not (r["not_loaded"] if "not_loaded" in r else r["ids"] and not r["stacks"])


COLUMNS = ("version", "done", "exit", "crashes", "stacks_shown", "blocks", "armor_and_tools", "screens", "machines", "uses", "item_problems", "block_problems", "screen_problems", "errors",
           "shots", "seconds")


def report(out):
    results = [json.loads(p.read_text("utf-8")) for p in sorted(out.glob("*/result.json"))]
    print("\t".join(("mod",) + COLUMNS))
    for r in results:
        print("\t".join([r["name"][:44]] + ["/".join(map(str, r[c])) if isinstance(r.get(c), list) else str(r.get(c)) for c in COLUMNS]))
    print(f"{len(results)} mod(s), {sum(r['done'] for r in results)} went through everything, "
          + ", ".join(f"{sum(r.get(c) or 0 for r in results)} {c}" for c in ("stacks_shown", "blocks", "armor_and_tools", "screens", "uses", "item_problems", "block_problems", "screen_problems", "crashes")))
    for r in results:
        if r.get("not_loaded") or r["ids"] and not r["stacks"]:
            print(f"NOT LOADED OR EMPTY, nothing tested: {r['name']} {r.get('not_loaded', '')}")
    machines = [r["machines"] for r in results if r["machines"]]
    print("machine categories: %d tested, %d made their output, %d worked by a player, %d did not, %d made something else, %d only name a supply"
          % tuple(sum(m[i] for m in machines) for i in range(6)))


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--jars", action="append", default=[])
    p.add_argument("--native", action="append", default=[])
    p.add_argument("--library", action="append", default=[])
    p.add_argument("--extra", action="append", default=[])
    p.add_argument("--out", required=True)
    p.add_argument("--only", default="")
    for flag in ("--plan", "--report", "--again"):
        p.add_argument(flag, action="store_true")
    args = p.parse_args()
    out = Path(args.out).resolve()
    if args.report:
        return report(out)
    extra = {k.lower(): set(v.lower().split(",")) for k, v in (e.split("=", 1) for e in args.extra)}
    mods = collect(args.jars)
    only = [o.lower() for o in args.only.split(",") if o]
    chosen = [m for m in mods if not only or any(o in m["name"].lower() for o in only)]
    chosen.sort(key=lambda m: -m["path"].stat().st_size)  # the longest runs first
    claims = out / ".taken"
    library = libraries(args.library)
    native = [j for g in args.native for j in jars_in(g)]
    for mod in chosen:
        jars, missing = with_requirements(mod, mods, set().union(*(extra.get(i, set()) for i in mod["ids"])))
        if args.plan:
            print(f"{mod['version']} {mod['name']} [{', '.join(i for i in mod['ids'] if '|' not in i)}] + {[m['name'] for m in jars[1:]]}"
                  + (f" not in the pack: {sorted(missing)}" if missing - set(library) else "") + "".join(f" + {library[i].name}" for i in sorted(missing & set(library))))
            continue
        claims.mkdir(parents=True, exist_ok=True)
        if finished(out / mod["name"] / "result.json") and not args.again:
            continue
        try:
            (claims / mod["name"]).mkdir()
        except FileExistsError:
            continue  # another copy of this script runs it
        try:
            for _ in range(4):
                r = run(mod, jars, native + [library[i] for i in sorted(missing & set(library))], out)
                text = read_text(out / mod["name"] / "latest.log")
                more = undeclared(text, jars, mods) if r["not_loaded"] or re.search(r"coremod plugin .* failed", text) else []
                if not more:
                    break
                print(f"{mod['name']}: needs {[m['name'] for m in more]} without declaring it, again with it", flush=True)
                for m in more:
                    with_it, lacks = with_requirements(m, mods, set())
                    jars += [j for j in with_it if j not in jars]
                    missing |= lacks
            print(f"{r['name']}: {'NOT LOADED' if r['not_loaded'] else 'done' if r['done'] else 'NOT DONE'} exit {r['exit']} {r['seconds']} s, {r['stacks_shown']} of {r['stacks']} stacks, {r['blocks']} blocks, "
                  f"{r['screens']} screens, machines {r['machines']}, problems {r['item_problems']}+{r['block_problems']}+{r['screen_problems']}, crashes {r['crashes']}", flush=True)
        finally:
            (claims / mod["name"]).rmdir()
    if args.plan:
        print(len(chosen), "mod(s)")


if __name__ == "__main__":
    sys.exit(main())
