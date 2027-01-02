#!/usr/bin/env python3
"""Downloads the most downloaded Forge mods of one Minecraft version from Modrinth, as input for tools/compat/probe.py.

usage: fetch_probe_mods.py <mc-version> <dest-dir> [--slug name ...] [--limit 200] [--no-deps] [--content] [--client-extra N]

--content keeps content mods only: no performance/optimization or library mods, and nothing client-only (a realistic corpus for
the layer, whose job is content mods); --client-extra N then adds the N most downloaded client-side mods (UI/utility), minus optimization.

For "1.20.1 Fabric" (any Fabric version) the mods are those the lane is for, by tools/compat/fabric_only_mods.py: Fabric files only for that version, no
build for 1.21.1, not client-only and not performance mods, most downloaded files first; --depth is how many projects it looks at. What is installed for
1.21.1 beside the set (Fabric API, Kotlin, Cardinal Components) is not downloaded.

Uses Modrinth's public API (search by downloads, newest Forge file of each project, SHA-1 checked). By default every
required dependency a download declares is fetched too (recursively, up to 3 levels; the version the mod pins, else the newest
Forge file for the Minecraft version): a mod that needs a library or parent mod would otherwise be reported as missing it,
which is a failure of the corpus, not of the mod. The jars are only for the offline link probe: keep them in a gitignored or
temporary folder, never commit or redistribute them. Jars already in the folder are skipped, so a re-run only fetches new ones.
Projects listed in tools/compat/probe-exclude.txt are left out of the ranking download (not of --slug).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, hashlib, json, pathlib, sys, tempfile, time, urllib.parse, urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import fabric_only_mods, fabric_probe  # noqa: E402

API = "https://api.modrinth.com/v2"
UA = {"User-Agent": "KyleBeep/legacy-connector-linkprobe"}
MAX_DEPTH = 3
EXCLUDE_FILE = pathlib.Path(__file__).with_name("probe-exclude.txt")


def excluded_slugs():
    """Project slugs the ranking download leaves out (tools/compat/probe-exclude.txt); --slug still fetches them."""
    if not EXCLUDE_FILE.exists():
        return set()
    lines = (line.split("#", 1)[0].strip().lower() for line in EXCLUDE_FILE.read_text(encoding="utf-8").splitlines())
    return {line for line in lines if line}


def get(url):
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
                return r.read()
        except Exception as e:
            if attempt == 3:
                raise
            # Modrinth allows 300 requests a minute and says when the next one may follow
            wait = int(e.headers.get("X-Ratelimit-Reset") or 20) if getattr(e, "code", None) == 429 else 2 * (attempt + 1)
            time.sleep(wait + 1)


def newest_version(project_id, mc, loader="forge"):
    if loader == "both":   # one build per project: the NeoForge one where there is one, else the Forge one (1.20.2 to 1.20.6 have both)
        return newest_version(project_id, mc, "neoforge") or newest_version(project_id, mc, "forge")
    q = urllib.parse.urlencode({"game_versions": json.dumps([mc]), "loaders": json.dumps([loader])})
    versions = json.loads(get(f"{API}/project/{project_id}/version?{q}"))
    return versions[0] if versions else None


def for_version(version, mc):
    """Whether a Modrinth version lists the Minecraft version among its game versions. A dependency pinned by version id is fetched as
    pinned, which may be a build for another Minecraft version; the version number in a FILE NAME is no evidence (a mod's own version
    often looks like a game version: a 1.19.2 build named alexsmobs-1.21.1.jar)."""
    return mc in (version.get("game_versions") or [])


def without_builds(hits, releases):
    """The search hits whose project has no build for any of the releases (a search hit lists every game version of its project)."""
    return [h for h in hits if not set(releases) & set(h.get("versions") or [])]


def lane_mods(rows, limit, skip=(), twin=lambda row: ""):
    """The rows of fabric_only_mods.judge the Fabric probe downloads: content mods and libraries without a build for 1.21 or 1.21.1, by the downloads of
    their files for the version. twin(row): the project of the same name that has one (the original of a Fabric port): such a mod is left out too."""
    rows = [r for r in rows if r["kind"] in ("content", "library") and not r["sister"] and r["slug"].lower() not in skip and r["id"] not in fabric_probe.REPLACED_PROJECTS]
    found = []
    for r in sorted(rows, key=lambda r: -r["here"]):
        if len(found) == limit:
            break
        if not twin(r):
            found.append(r)
    return found


def fetch_fabric(a):
    mc = fabric_probe.game(a.mc)
    with tempfile.TemporaryDirectory(prefix="fabric-fetch-") as work:
        cache = fabric_only_mods.Cache(work)

        def twin(row):
            try:
                return fabric_only_mods.twin(cache, row, "1.21.1")
            except Exception as e:
                print(f"{row['slug']}: {e}", file=sys.stderr)
                return ""
        hits, total = fabric_only_mods.search(cache, mc, a.depth)
        rows, failed = [], 0
        for h in hits:
            try:
                rows.append(fabric_only_mods.judge(cache, h, mc, "1.21.1"))
            except Exception as e:
                print(f"{h['slug']}: {e}", file=sys.stderr)
                failed += 1
        found = lane_mods([r for r in rows if r], a.limit, excluded_slugs(), twin)
        print(f"{a.mc}: {len(found)} mod(s) and libraries without another build among the first {len(hits)} of {total} projects" + (f", {failed} not answered" if failed else ""), flush=True)
        fabric_only_mods.download(cache, found, mc, a.dest, fabric_probe.REPLACED_PROJECTS)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("mc")
    ap.add_argument("dest")
    ap.add_argument("--limit", type=int, default=200)
    ap.add_argument("--no-deps", action="store_true", help="do not download required dependencies")
    ap.add_argument("--content", action="store_true", help="content mods only: exclude optimization and library categories and client-only mods")
    ap.add_argument("--client-extra", type=int, default=0, help="with --content: also fetch this many client-side mods (never optimization)")
    ap.add_argument("--slug", nargs="+", help="fetch these Modrinth projects (slugs) instead of the most downloaded ones")
    ap.add_argument("--loader", default="forge", choices=["forge", "neoforge", "both"])
    ap.add_argument("--without", nargs="+", default=[], metavar="MC", help="only projects without a build for any of these releases (1.21.1 1.20.1)")
    ap.add_argument("--depth", type=int, default=3000, help="Fabric versions: how many projects, by downloads, are looked at for mods without another build")
    a = ap.parse_args()
    if fabric_probe.is_fabric(a.mc):
        if a.slug or a.no_deps or a.content or a.client_extra:
            ap.error("--slug, --no-deps, --content and --client-extra are for Forge versions")
        return fetch_fabric(a)
    dest = pathlib.Path(a.dest)
    dest.mkdir(parents=True, exist_ok=True)
    stats = {"got": 0, "skipped": 0, "failed": 0, "deps": 0}
    seen_projects = set()

    def fetch(version, is_dep):
        files = version["files"]
        f = next((x for x in files if x.get("primary")), files[0])
        target = dest / f["filename"]
        if target.exists():
            stats["skipped"] += 1
            return
        data = get(f["url"])
        if hashlib.sha1(data).hexdigest() != f["hashes"]["sha1"]:
            print("hash mismatch, skipped:", f["filename"], file=sys.stderr)
            stats["failed"] += 1
            return
        target.write_bytes(data)
        stats["deps" if is_dep else "got"] += 1
        time.sleep(0.2)

    def fetch_deps(version, depth):
        if a.no_deps or depth >= MAX_DEPTH:
            return
        for dep in version.get("dependencies", []):
            if dep.get("dependency_type") != "required" or not dep.get("project_id") or dep["project_id"] in seen_projects:
                continue
            seen_projects.add(dep["project_id"])
            try:
                if dep.get("version_id"):
                    v = json.loads(get(f"{API}/version/{dep['version_id']}"))
                    if not for_version(v, a.mc):   # pinned to a build of another game version: the newest one for this version instead
                        v = newest_version(dep["project_id"], a.mc, a.loader)
                else:
                    v = newest_version(dep["project_id"], a.mc, a.loader)
                if not v:
                    continue
                fetch(v, True)
                fetch_deps(v, depth + 1)
            except Exception as e:
                print(f"dependency {dep['project_id']}: {e}", file=sys.stderr)
                stats["failed"] += 1

    loaders = ["forge", "neoforge"] if a.loader == "both" else [a.loader]
    base = [[f"versions:{a.mc}"], [f"categories:{x}" for x in loaders], ["project_type:mod"]]

    def search(extra, limit):
        facets = json.dumps(base + extra)
        found, offset = [], 0
        while len(found) < limit:
            q = urllib.parse.urlencode({"facets": facets, "index": "downloads", "limit": 100 if a.without else min(100, limit - len(found)), "offset": offset})
            page = json.loads(get(f"{API}/search?{q}"))["hits"]
            if not page:
                break
            offset += len(page)
            found += without_builds(page, a.without)[:limit - len(found)]
        return found

    if a.slug:
        # named projects (a mod to reproduce an issue with): project slugs, not the download ranking
        hits = []
        for s in a.slug:
            try:
                p = json.loads(get(f"{API}/project/{s}")); p["project_id"] = p["id"]; hits.append(p)
            except Exception as e:
                print(f"{s}: {e}", file=sys.stderr)
                stats["failed"] += 1
    elif a.content:
        # "!=" facets: not optimization/library, and the mod does something on a server (content, not client-only UI)
        hits = search([["categories!=optimization"], ["categories!=library"], ["server_side!=unsupported"]], a.limit)
        if a.client_extra:
            hits += search([["categories!=optimization"], ["categories!=library"], ["server_side=unsupported"], ["client_side=required"]], a.client_extra)
    else:
        hits = search([], a.limit)
    if not a.slug:
        skip = excluded_slugs()
        hits = [h for h in hits if h["slug"].lower() not in skip]
    for h in hits:
        try:
            seen_projects.add(h["project_id"])
            v = newest_version(h["project_id"], a.mc, a.loader)
            if not v or not for_version(v, a.mc):
                continue
            fetch(v, False)
            fetch_deps(v, 0)
        except Exception as e:
            print(f"{h['slug']}: {e}", file=sys.stderr)
            stats["failed"] += 1
    print(f"{a.mc}: {stats['got']} downloaded, {stats['deps']} dependencies downloaded, {stats['skipped']} already present, "
          f"{stats['failed']} failed ({len(hits)} projects)")


if __name__ == "__main__":
    main()
