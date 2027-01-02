"""Second pass of the link probe for the mods rated "needs another version of another mod" (gap_mod, gapOrigin "mismatch").

The probe set holds the newest build of every mod, and a mod may be built against an older or a different build (another fork, a GitHub release).
Such a mod is probed again in a small group: itself, the other build instead of the newest, and the jars of the set that its classes name. The
other build comes from probe-builds.tsv (pins: URL and SHA-256), else from Modrinth (a few older builds of the same project that declare the
missing members), and a set that holds two copies of one package is tried without the copy that lacks the member. The better result counts and
says which build it was; without one the row says "needs <mod> in another version; none found". Never two jars with the same classes in one group.

The jars are only for the offline link probe: never commit or redistribute them; none of their code is run.
"""
import hashlib, io, json, os, pathlib, shutil, time, urllib.parse, zipfile

import gap_origin
import resolve_probe_deps as deps

BUILDS = pathlib.Path(__file__).resolve().parent / "probe-builds.tsv"
MAX_GROUPS = 4         # probe runs of one version: each is minutes of the CI job
MAX_PER_MOD = 2        # other builds tried for one mod
MAX_DOWNLOADS = 6      # older builds of one project looked into
BUNDLED = 3            # a class three or more jars carry is a bundled library, not "the same mod twice"
BETTER = {"links": 0, "stubs": 1, "soft": 2}


def count(rec):
    return rec.get("unresolved") or len(rec.get("missing") or [])


def mismatches(rec):
    return (rec.get("gapOrigin") or {}).get("mismatch") or []


def better(new, old, kind):
    """The result with the other build counts: it links, or fewer references are left, none of them missing mod and fewer another version's."""
    if new.get("result") not in ("links", "unresolved"):
        return False
    if kind(new) in BETTER:
        return True
    return count(new) < count(old) and len(mismatches(new)) < len(mismatches(old)) and not (new.get("gapOrigin") or {}).get("absent")


def score(rec, kind):
    return (BETTER.get(kind(rec), 3), count(rec))


def provider_of(index, jar, symbols):
    """(the other jar of the set the missing symbols are about, the copies of it that lack a member another copy declares, its symbols)."""
    named, lacking = {}, set()
    for sym in symbols:
        cls, member = index.class_of(sym)
        holders = index.owners.get(cls, set()) - {jar}
        if not holders:
            if cls in index.owners:
                continue   # the jar's own class
            root = deps.package_of(sym)
            prefix = (gap_origin.mod_key(root) or root).replace(".", "/") + "/"
            holders = {j for j, own in index.own.items() if j != jar and any(c.startswith(prefix) for c in own)}
        if member and not member.startswith("<") and len(holders) > 1:
            declare = {h for h in holders if (info := index.header(h, cls)) and member in info[2]}
            if declare:
                lacking |= holders - declare
                holders = declare
        for h in holders:
            named.setdefault(h, []).append(sym)
    if not named:
        return None, set(), []
    main = min(named, key=lambda h: (-len(named[h]), h))
    return main, lacking, named[main]


def shares(a, b, classes, carriers):
    """Whether two jars hold the same class names (bundled libraries aside): such two must not be in one group."""
    return any(len(carriers.get(c, ())) < BUNDLED for c in classes[a] & classes[b])


class Set:
    """The probe set with the builds added to it: which jar names which class."""

    def __init__(self, jars):
        self.paths = {}
        self.classes = {}
        self.refs = {}
        self.needs = {}
        self.carriers = {}
        for j in jars:
            self.add(pathlib.Path(j), carries=True)

    def add(self, path, carries=False):
        name = path.name
        if name in self.paths:
            return name
        own, required, declared = set(), set(), set()
        try:
            with zipfile.ZipFile(path) as z:
                declared, required = gap_origin._mandatory(z)
                for n in z.namelist():
                    if n.endswith(".class") and not n.startswith("META-INF/"):
                        own.add(n[:-6])
        except (OSError, zipfile.BadZipFile):
            pass
        self.paths[name], self.classes[name] = path, own
        self.needs[name] = (declared, required)
        if carries:
            for c in own:
                self.carriers.setdefault(c, set()).add(name)
        return name

    def references(self, name):
        """The classes of other jars this jar's classes name (read when first asked for: few jars of a set are)."""
        if name not in self.refs:
            refs = set()
            try:
                with zipfile.ZipFile(self.paths[name]) as z:
                    for n in z.namelist():
                        if n.endswith(".class") and not n.startswith("META-INF/"):
                            refs |= {c for c, _ in deps.class_references(z.read(n))}
            except (OSError, zipfile.BadZipFile):
                pass
            self.refs[name] = refs - self.classes[name]
        return self.refs[name]

    def closure(self, roots, removes=()):
        """The roots and every jar of the set they name, directly or through another: no removed jar, no second holder of a chosen class."""
        chosen, todo = [], list(roots)
        declared_by = {}
        for n, (declared, _) in sorted(self.needs.items()):
            for i in declared:
                declared_by.setdefault(i, n)
        holders = self.carriers
        provided = set()
        while todo:
            name = todo.pop(0)
            if name in chosen or name in removes or (name not in roots and any(shares(name, o, self.classes, self.carriers) for o in chosen + list(roots))):
                continue
            chosen.append(name)
            provided |= self.classes[name]
            wanted = [declared_by[i] for i in sorted(self.needs[name][1]) if i in declared_by]
            for c in sorted(self.references(name)):
                if c in holders and c not in provided:
                    usable = sorted(h for h in holders[c] if h not in removes and not any(shares(h, o, self.classes, self.carriers) for o in roots if o != h))
                    if usable and not holders[c] & set(chosen):
                        wanted.append(usable[0])
            todo += [w for w in wanted if w not in chosen]
        return chosen


def compatible(group, item, probe_set):
    if item["jar"] in group["removes"] or group["rated"] & item["removes"]:
        return False
    return not any(a != b and shares(a, b, probe_set.classes, probe_set.carriers) for a in group["jars"] for b in item["jars"])


def batch(items, probe_set):
    """The items in as few groups as possible with no two jars of the same classes in one group."""
    groups = []
    for item in items:
        group = next((g for g in groups if compatible(g, item, probe_set)), None)
        if group is None:
            groups.append(group := {"items": [], "jars": set(), "rated": set(), "removes": set()})
        group["items"].append(item)
        group["jars"] |= set(item["jars"])
        group["rated"].add(item["jar"])
        group["removes"] |= item["removes"]
    return groups


def pinned(mc, symbols, provider_path, store, table=BUILDS):
    """The pins of probe-builds.tsv for the packages of the symbols, downloaded and checked."""
    rows = deps.load_table(mc, table)
    row = deps.table_row(rows, sorted({deps.package_of(s) for s in symbols}))
    if not row or not row[0].startswith("https://"):
        return []
    url, sha256 = row
    path = store / urllib.parse.unquote(url.split("?")[0].rsplit("/", 1)[-1])
    try:
        data = path.read_bytes() if path.exists() else deps.get(url)
    except Exception as e:
        print(f"  {url}: {e}", flush=True)
        return []
    if hashlib.sha256(data).hexdigest() != sha256:
        print(f"  {path.name}: not the file probe-builds.tsv names (SHA-256)", flush=True)
        return []
    if provider_path and hashlib.sha256(provider_path.read_bytes()).hexdigest() == sha256:
        return []   # the set holds that build already
    path.write_bytes(data)
    return [path]


def modrinth_builds(mc, loaders, provider_path, symbols, store, get=None):
    """Up to MAX_PER_MOD other builds of the provider's Modrinth project that declare more of the missing members (or, when the newest declares
    them all and only a signature differs, two older ones). None: the project is not known."""
    get = get or deps.get
    have = provider_path.read_bytes()
    sha1 = hashlib.sha1(have).hexdigest()
    try:
        project = json.loads(get(f"{deps.API}/version_file/{sha1}?algorithm=sha1"))["project_id"]
        q = urllib.parse.urlencode({"game_versions": json.dumps([mc]), "loaders": json.dumps(loaders)})
        versions = json.loads(get(f"{deps.API}/project/{project}/version?{q}"))
    except Exception:
        return None
    now = deps.holds_members(have, symbols)
    complete = now >= len(symbols)
    others = []
    for v in versions:
        f = next((x for x in v["files"] if x.get("primary")), v["files"][0])
        if f["hashes"]["sha1"] != sha1:
            others.append((v, f))
    if complete:
        others = [others[i] for i in (0, 2) if i < len(others)]
    found = []
    for rank, (v, f) in enumerate(others[:MAX_DOWNLOADS]):
        try:
            data = get(f["url"])
        except Exception as e:
            print(f"  {f['filename']}: {e}", flush=True)
            continue
        if hashlib.sha1(data).hexdigest() != f["hashes"]["sha1"]:
            continue
        n = deps.holds_members(data, symbols)
        if complete or n > now:
            path = store / f["filename"].replace("/", "_").replace("\\", "_")
            path.write_bytes(data)
            found.append((-n, rank, path))
        time.sleep(0.2)
    return [p for _, _, p in sorted(found)[:MAX_PER_MOD]]


def label(record_of, jar):
    return gap_origin.mod_name(record_of[jar]) if jar in record_of else jar


def plan(records, mc, jar_files, index, kind, store, loaders, online=True, table=BUILDS):
    """[(record, provider name, [candidate {adds, removes, how}])] of the records that need another build, and the probe set."""
    if not any(r.get("mc") == mc and kind(r) == "gap_mod" for r in records):
        return [], None
    probe_set = Set(jar_files)
    record_of = {index.jar_of(r["jar"]): r for r in records if r.get("jar")}
    out = []
    for rec in records:
        if rec.get("mc") != mc or rec.get("engine") or not rec.get("mods") or kind(rec) != "gap_mod":
            continue
        jar = index.jar_of(rec["jar"])
        if jar not in probe_set.paths:
            continue
        provider, lacking, symbols = provider_of(index, jar, mismatches(rec))
        if provider is None or provider not in probe_set.paths:
            continue
        candidates = []
        if lacking:
            candidates.append({"adds": [], "removes": set(lacking), "how": None})
        path = probe_set.paths[provider]
        found = pinned(mc, symbols, path, store, table) if online else []
        if online and len(found) < MAX_PER_MOD and not lacking:
            more = modrinth_builds(mc, loaders, path, symbols, store)
            if more is None and not found:
                continue   # nothing was looked into: the row stays as it is
            found += [p for p in more or [] if p.name not in {f.name for f in found}]
        for p in found[:MAX_PER_MOD]:
            if p.name == path.name and p.read_bytes() == path.read_bytes():
                continue
            name = probe_set.add(p)
            replaced = {j for j in probe_set.paths if j != name and j != jar and shares(j, name, probe_set.classes, probe_set.carriers)} | {provider}
            candidates.append({"adds": [name], "removes": replaced, "how": name})
        if online or candidates:
            out.append((rec, label(record_of, provider), candidates))
    return out, probe_set


def probe_again(records, mc, jar_files, index, kind, run_group, store, loaders, online=True, table=BUILDS, deadline=None):
    """Replaces in records the results another build improves, and marks the rest. run_group(paths, rated jar names) -> records of the rated."""
    wanted, probe_set = plan(records, mc, jar_files, index, kind, store, loaders, online, table)
    best, tried, runs = {}, set(), 0
    for round_no in range(MAX_PER_MOD + 1):
        items = []
        for rec, _, candidates in wanted:
            jar = index.jar_of(rec["jar"])
            if round_no >= len(candidates) or jar in best and kind(best[jar][0]) in BETTER:
                continue
            c = candidates[round_no]
            jars = probe_set.closure([jar, *c["adds"]], c["removes"])
            items.append({"jar": jar, "jars": jars, "removes": c["removes"], "how": c["how"], "rec": rec})
        for group in batch(items, probe_set):
            if runs >= MAX_GROUPS or deadline and time.time() > deadline:
                break
            runs += 1
            rated = sorted(group["rated"])
            print(f"other builds, group {runs}: {', '.join(rated)} with {', '.join(sorted(i['how'] for i in group['items'] if i['how'])) or 'one copy of each package'}", flush=True)
            results = {r["jar"]: r for r in run_group([probe_set.paths[j] for j in sorted(group["jars"])], rated)}
            for item in group["items"]:
                jar, new = item["jar"], results.get(item["jar"])
                if new:
                    tried.add(jar)
                old = best[jar][0] if jar in best else item["rec"]
                if new and better(new, old, kind) and score(new, kind) < score(old, kind):
                    best[jar] = (new, item["how"], item["removes"])
    for rec, needs, candidates in wanted:
        jar = index.jar_of(rec["jar"])
        if jar in best:
            new, how, removes = best[jar]
            build = {"needs": needs, "file": how or "", "without": sorted(removes) if not how else []}
            if how:
                build["sha256"] = hashlib.sha256(probe_set.paths[how].read_bytes()).hexdigest()
            i = next(i for i, r in enumerate(records) if r is rec)
            records[i] = {**new, "mc": rec["mc"], "otherBuild": build}
        elif not candidates or jar in tried:   # looked for and none found, or tried and none helped; not when the run was cut short
            rec["otherBuild"] = {"needs": needs, "file": None}
            rec["reason"] = f"needs {needs} in another version; none found"
    print(f"other builds: {len(wanted)} mod(s) need another version of another mod, {len(best)} better with another build, {runs} group(s) probed", flush=True)
    return records


def group_dir(paths, scratch):
    """A folder that holds just these jars, for the gap tasks (they read a folder)."""
    folder = pathlib.Path(scratch)
    for p in paths:
        try:
            os.link(p, folder / p.name)
        except OSError:
            shutil.copyfile(p, folder / p.name)
    return folder


def note(rec):
    """The sentence of a record's note about the other build."""
    b = rec.get("otherBuild")
    if not b:
        return ""
    if b.get("file") is None:
        return f" It needs {b['needs']} in another version; none found."
    if not b["file"]:
        return f" Checked without {', '.join(b['without'][:3])}, which holds another copy of the same classes of {b['needs']}."
    return f" Checked with {b['file']} (SHA-256 {b['sha256'][:16]}) instead of the newest {b['needs']}."
