#!/usr/bin/env python3
"""Fetch mod jars from CurseForge for testing, without an API key.

The file list comes from cfwidget (api.cfwidget.com, a public mirror of a project's CurseForge files), and the jar itself from
CurseForge's own CDN (mediafilez.forgecdn.net/files/<id / 1000>/<id % 1000>/<file name>, the address the site's download button
leads to). Jars are test inputs only: put them in a gitignored folder (test-mods-*, or a folder on another drive), never commit or
redistribute them.

  fetch_curseforge.py <slug> [<slug> ...] --mc 1.6.4 [--out DIR] [--loader Forge] [--all] [--file-id N] [--list]

<slug> is the project's CurseForge slug (curseforge.com/minecraft/mc-mods/<slug>), or slug@fileId for one exact file. Without
--all, the newest file for that Minecraft version (and loader, when the file names one) is fetched. --list prints the matching
files and fetches nothing. A downloaded jar is checked to be a readable zip (and its size against the listing, when the listing has
one) before it replaces anything; a jar already present with the same name and size is kept.
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request
import zipfile

UA = "legacyconnector-test-fetch/1.0"
LIST = "https://api.cfwidget.com/minecraft/mc-mods/{slug}"
CDNS = ("https://mediafilez.forgecdn.net/files/{a}/{b}/{name}", "https://edge.forgecdn.net/files/{a}/{b}/{name}")


def get(url, tries=3, timeout=120):
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            last = e
            if e.code == 404:
                break
            if e.code == 202:  # cfwidget is still building the listing: ask again shortly
                time.sleep(5)
                continue
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            last = e
        time.sleep(2 * (i + 1))
    raise RuntimeError(f"{url}: {last}")


def files_of(slug):
    data = json.loads(get(LIST.format(slug=slug)))
    if "files" not in data:
        raise RuntimeError(f"{slug}: no file list ({data.get('error') or 'unknown project'})")
    return data.get("title", slug), data["files"]


def matches(f, mc, loader):
    versions = f.get("versions") or []
    if mc and mc not in versions:
        return False
    loaders = {"Forge", "NeoForge", "Fabric", "Quilt", "LiteLoader", "Rift"}
    named = loaders.intersection(versions)
    return not named or loader in named


def cdn_urls(f):
    fid, name = int(f["id"]), f["name"]
    return [u.format(a=fid // 1000, b=fid % 1000, name=urllib.request.quote(name)) for u in CDNS]


def download(f, out):
    target = os.path.join(out, f["name"])
    size = f.get("filesize")
    if os.path.isfile(target) and (not size or os.path.getsize(target) == int(size)):
        return target, "kept"
    tmp = target + ".part"
    err = None
    for url in cdn_urls(f):
        try:
            data = get(url)
        except RuntimeError as e:
            err = e
            continue
        if size and len(data) != int(size):
            err = RuntimeError(f"{url}: {len(data)} bytes, listing says {size}")
            continue
        with open(tmp, "wb") as fh:
            fh.write(data)
        try:
            with zipfile.ZipFile(tmp) as z:
                if z.testzip() is not None:
                    raise zipfile.BadZipFile("corrupt entry")
        except zipfile.BadZipFile as e:
            os.remove(tmp)
            err = RuntimeError(f"{url}: not a readable jar ({e})")
            continue
        os.replace(tmp, target)
        return target, "fetched"
    raise RuntimeError(f"{f['name']}: {err}")


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("slugs", nargs="+")
    ap.add_argument("--mc", help="Minecraft version the file must list (e.g. 1.6.4)")
    ap.add_argument("--loader", default="Forge")
    ap.add_argument("--out", default=".")
    ap.add_argument("--all", action="store_true", help="every matching file, not only the newest")
    ap.add_argument("--list", action="store_true", help="print the matching files, fetch nothing")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    failed = 0
    for arg in a.slugs:
        slug, _, want = arg.partition("@")
        try:
            title, files = files_of(slug)
        except RuntimeError as e:
            print(f"FAIL {slug}: {e}")
            failed += 1
            continue
        if want:
            chosen = [f for f in files if str(f["id"]) == want]
        else:
            chosen = sorted((f for f in files if matches(f, a.mc, a.loader)), key=lambda f: int(f["id"]), reverse=True)
            if not a.all:
                chosen = chosen[:1]
        if not chosen:
            print(f"NONE {slug} ({title}): no file for {a.mc or 'any version'} / {a.loader}")
            failed += 1
            continue
        for f in chosen:
            if a.list:
                print(f"{slug}\t{f['id']}\t{f['name']}\t{','.join(f.get('versions') or [])}")
                continue
            try:
                path, how = download(f, a.out)
                print(f"{how.upper()} {slug}: {path}")
            except RuntimeError as e:
                print(f"FAIL {slug}: {e}")
                failed += 1
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
