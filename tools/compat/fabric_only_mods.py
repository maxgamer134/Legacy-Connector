#!/usr/bin/env python3
"""Which Fabric mods of an old Minecraft version a Fabric lane would add: the ones no other build covers (Modrinth, by downloads).

usage: fabric_only_mods.py <mc-version> --work <cache-dir> [--depth 3000] [--host 1.21.1] [--json out.json] [--markdown N]
       fabric_only_mods.py <mc-version> --work <cache-dir> --download <dir> [--top 60]

A project counts ("only here") when its files for <mc-version> run on Fabric (or Quilt) alone, no Forge or NeoForge file exists for that version,
and it has no Fabric, Quilt or NeoForge build for the host version. A build for the host's sister release (1.21 for 1.21.1) is reported apart
("sister build"): Connector may load it, the file just does not list 1.21.1. "forge elsewhere" marks a project with a Forge or NeoForge build for ANOTHER
version (the Forge lanes may reach it there).

Downloads: `all` is the project's total over all versions (what the ranking uses), `here` the sum over the files that list <mc-version>.
"same name elsewhere" (`twin`) is another project of the same name with a build for the host: usually the original a Fabric port was made from.
Every answer of the API is kept in <cache-dir>, so a second run asks nothing. Jars are only for offline scans: gitignored folder, never commit.
Not seen: mods that are only on CurseForge or GitHub, and forks or successors under another project name.
"""
import argparse, collections, hashlib, json, pathlib, re, sys, time, urllib.parse, urllib.request

[_s.reconfigure(encoding="utf-8", errors="replace") for _s in (sys.stdout, sys.stderr) if hasattr(_s, "reconfigure")]
API = "https://api.modrinth.com/v2"
UA = {"User-Agent": "mod-availability-scan"}
FABRIC, FORGE = {"fabric", "quilt"}, {"forge", "neoforge"}
SISTERS = {"1.21.1": ["1.21"]}
LANES = ["1.20.1", "1.19.2", "1.18.2", "1.16.5"]
MAX_DEPTH = 3


def get(url):
    for attempt in range(5):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
                return r.read()
        except Exception as e:
            if attempt == 4 or getattr(e, "code", 0) == 404:
                raise
            time.sleep(5 * (attempt + 1))


class Cache:
    def __init__(self, folder):
        self.folder = pathlib.Path(folder)
        self.folder.mkdir(parents=True, exist_ok=True)

    def file(self, path):
        return self.folder / (hashlib.sha1(path.encode()).hexdigest() + ".json")

    def json(self, path):
        f = self.file(path)
        if not f.exists():
            part = f.with_suffix(".part")   # a run cut off while writing leaves no half answer
            part.write_bytes(get(API + path))
            part.replace(f)
            time.sleep(0.2)
        return json.loads(f.read_text(encoding="utf-8"))


def search(cache, mc, depth):
    facets = json.dumps([[f"versions:{mc}"], ["categories:fabric"], ["project_type:mod"]])
    hits, total, seen = [], 0, set()
    for offset in range(0, depth, 100):
        page = cache.json("/search?" + urllib.parse.urlencode({"facets": facets, "index": "downloads", "limit": 100, "offset": offset}))
        total = page["total_hits"]
        if not page["hits"]:
            break
        for h in page["hits"]:
            if h["project_id"] not in seen:
                seen.add(h["project_id"])
                hits.append(h)
    return hits[:depth], total


def versions(cache, project, games=None):
    """The project's versions, without changelogs; with `games` only those for one of these game versions (a small answer)."""
    path = f"/project/{project}/version?include_changelog=false"
    if games and not cache.file(path).exists():
        path += "&" + urllib.parse.urlencode({"game_versions": json.dumps(games)})
    return cache.json(path)


def kind(hit):
    cats = set(hit["categories"])
    if "library" in cats:
        return "library"
    if "optimization" in cats:
        return "performance"
    if hit.get("server_side") == "unsupported":
        return "client"
    return "content"


def judge(cache, hit, mc, host):
    """None when another build covers the mod, else its row."""
    # the search's own fields decide the plain cases without a request: a Fabric project that lists the host version and never was anything but
    # a Fabric mod has a Fabric build for it
    loaders = set(hit["categories"]) & (FABRIC | FORGE)
    if host in hit["versions"] and loaders and not loaders & {"forge"} and "datapack" not in hit["categories"]:
        return None
    vs = versions(cache, hit["project_id"], [mc, host])
    on = lambda game, wanted: [v for v in vs if game in v["game_versions"] and set(v["loaders"]) & wanted]
    if on(mc, FORGE) or not on(mc, FABRIC) or on(host, FABRIC | {"neoforge"}):
        return None
    vs = versions(cache, hit["project_id"])
    here = on(mc, FABRIC)
    newer = lambda g: tuple(int(x) for x in re.findall(r"\d+", g)) if re.fullmatch(r"\d+(\.\d+)+", g) else ()
    later = sorted({g for v in vs if set(v["loaders"]) & (FABRIC | FORGE) for g in v["game_versions"] if newer(g) > newer(host)}, key=newer)
    # the newest version of the lanes one could build that has a build, and for which loader: a mod counted here for 1.16.5 with a Fabric 1.20.1 build
    # needs the 1.20.1 lane only
    lane = next((f"{g} {k}" for g in LANES for k, w in (("fabric", FABRIC), ("forge", FORGE)) if on(g, w)), mc + " fabric")
    return dict(slug=hit["slug"], id=hit["project_id"], title=hit["title"], kind=kind(hit), all=hit["downloads"], here=sum(v["downloads"] for v in here),
                lane=lane, sister=bool([1 for s in SISTERS.get(host, []) if on(s, FABRIC | {"neoforge"})]), later=later[-1] if later else "",
                forge_elsewhere=sorted({g for v in vs if set(v["loaders"]) & FORGE for g in v["game_versions"]}, key=newer),
                updated=max(v["date_published"] for v in here)[:10], license=hit.get("license", ""))


PORT_WORDS = {"fabric", "refabricated", "fabricated", "refabric", "neoforge", "neoforged", "forge", "reforged", "port", "ported", "unofficial", "legacy",
              "continued", "edition", "updated", "quilt", "for", "the", "mod", "remastered", "renewed", "reborn"}


def plain(title):
    title = re.sub(r"[(\[].*?[)\]]", " ", title.lower().replace("'", "").replace("\u2019", ""))
    return " ".join(w for w in re.findall(r"[a-z0-9]+", title) if w not in PORT_WORDS)


def twin(cache, row, host):
    """Another project of the same name (port words such as "Fabric" or "Refabricated" left out) with a Fabric or NeoForge build for the host: the
    original of a Fabric port, a fork or a successor. Found by name only, so it can miss a renamed one and never says that the content is equal."""
    name = plain(row["title"])
    if not name:
        return ""
    facets = json.dumps([[f"versions:{host}"], ["categories:fabric", "categories:neoforge"], ["project_type:mod"]])
    page = cache.json("/search?" + urllib.parse.urlencode({"query": name, "facets": facets, "limit": 20}))
    same = [h for h in page["hits"] if h["project_id"] != row["id"] and plain(h["title"]) == name]
    return max(same, key=lambda h: h["downloads"])["slug"] if same else ""


def download(cache, rows, mc, dest, skip=()):
    """The newest file for the version of every row and of what it requires; skip: projects not to fetch (installed natively beside the set)."""
    dest = pathlib.Path(dest)
    dest.mkdir(parents=True, exist_ok=True)
    done, count = set(skip), collections.Counter()

    def fetch(project, depth):
        if project in done:
            return
        done.add(project)
        here = [v for v in versions(cache, project) if mc in v["game_versions"] and set(v["loaders"]) & FABRIC]
        if not here:
            count["no file"] += 1
            return
        v = max(here, key=lambda v: v["date_published"])
        f = next((x for x in v["files"] if x.get("primary")), v["files"][0])
        name = re.sub(r"[^\w.+\-]", "_", f["filename"])
        target = dest / name
        if name.endswith(".jar") and not target.exists():
            data = get(f["url"])
            if hashlib.sha1(data).hexdigest() != f["hashes"]["sha1"]:
                print("hash mismatch, skipped:", name, file=sys.stderr)
                count["failed"] += 1
                return
            target.write_bytes(data)
            time.sleep(0.3)
        count["mod" if depth == 0 else "dependency"] += 1
        if depth < MAX_DEPTH:
            for d in v.get("dependencies", []):
                if d.get("dependency_type") == "required" and d.get("project_id"):
                    try:
                        fetch(d["project_id"], depth + 1)
                    except Exception as e:
                        print(f"dependency {d['project_id']}: {e}", file=sys.stderr)
                        count["failed"] += 1

    for r in rows:
        try:
            fetch(r["id"], 0)
        except Exception as e:   # one project's answer must not cost the rest of the set
            print(f"{r['slug']}: {e}", file=sys.stderr)
            count["failed"] += 1
    print(dict(count))
    return count


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("mc")
    ap.add_argument("--work", required=True)
    ap.add_argument("--depth", type=int, default=3000)
    ap.add_argument("--host", default="1.21.1")
    ap.add_argument("--json")
    ap.add_argument("--markdown", type=int, default=0, help="print a table of the first N content mods")
    ap.add_argument("--download")
    ap.add_argument("--top", type=int, default=60)
    a = ap.parse_args()
    cache = Cache(a.work)
    hits, total = search(cache, a.mc, a.depth)
    rows = []
    for rank, h in enumerate(hits, 1):
        r = judge(cache, h, a.mc, a.host)
        if r:
            rows.append(dict(r, rank=rank, twin=twin(cache, r, a.host)))
    every, gone = sum(h["downloads"] for h in hits), sum(r["all"] for r in rows)
    print(f"{a.mc}: {total} Fabric projects on Modrinth, looked at the first {len(hits)} by downloads (the last one has {hits[-1]['downloads']:,}); "
          f"{len(rows)} are only here, {gone:,} of {every:,} downloads ({100 * gone / every:.2f} %)")
    for limit in (100, 500, 1000, 2000, 3000, 5000, 10000):
        if limit <= len(hits):
            sub = [r for r in rows if r["rank"] <= limit]
            print(f"  first {limit}: {len(sub)}  " + ", ".join(f"{k} {n}" for k, n in collections.Counter(r["kind"] for r in sub).most_common())
                  + f"; without a 1.21 build {sum(not r['sister'] for r in sub)}")
    for k in ("content", "library", "client", "performance"):
        s = [r for r in rows if r["kind"] == k]
        print(f"  {k}: {len(s)} projects, {sum(r['all'] for r in s):,} downloads in all, {sum(r['here'] for r in s):,} of {a.mc} files; "
              f"with 100,000+ in all {sum(r['all'] >= 100000 for r in s)}, 10,000+ {sum(r['all'] >= 10000 for r in s)}; sister build {sum(r['sister'] for r in s)}, "
              f"Forge build elsewhere {sum(bool(r['forge_elsewhere']) for r in s)}, same name elsewhere {sum(bool(r['twin']) for r in s)}, newer than {a.host} {sum(bool(r['later']) for r in s)}")
    print("  best reached through: " + ", ".join(f"{k} {n}" for k, n in collections.Counter(r["lane"] for r in rows if r["kind"] in ("content", "library")).most_common())
          + " (content mods and libraries)")
    if a.json:
        pathlib.Path(a.json).write_text(json.dumps(rows, indent=1, ensure_ascii=False), encoding="utf-8")
    if a.markdown:
        print("| Rank | Mod | Downloads (all versions) | of " + a.mc + " files | Last file | Notes |\n|---:|---|---:|---:|---|---|")
        for r in [r for r in rows if r["kind"] == "content" and not r["sister"]][:a.markdown]:
            notes = ([f"later build for {r['later']}"] if r["later"] else []) + (["Forge build for " + r["forge_elsewhere"][-1]] if r["forge_elsewhere"] else [])
            if r["twin"]:
                notes.append(f"`{r['twin']}` has a {a.host} build")
            print(f"| {r['rank']} | [{r['title'].replace('|', '/')}](https://modrinth.com/mod/{r['slug']}) | {r['all']:,} | {r['here']:,} | {r['updated']} | {'; '.join(notes)} |")
    if a.download:
        wanted = [r for r in rows if r["kind"] in ("content", "library") and not r["sister"] and not r["twin"]]
        wanted.sort(key=lambda r: -r["here"])
        download(cache, wanted[:a.top], a.mc, a.download)


if __name__ == "__main__":
    main()
