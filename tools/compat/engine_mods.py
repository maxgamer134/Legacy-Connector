"""Engine and performance mods the layer never hosts, read from the loader's own table so the compatibility site and the game agree.

Source of truth: loader/src/main/resources/legacyconnector/engine-mods.tsv (LibraryBridges loads the same file to skip those jars).
Columns: id, Minecraft versions, display names ("|"-separated), modern replacement, reason.  Nothing here is a second hand-written list.
The same for backport-mods.tsv (BackportMods): mods whose features Minecraft 1.21.1 has itself, left out by default.  Those match by mod id AND mod version
(only compared versions are left out), so never by display name alone.  Both are "not needed" on the site (status "engine").
"""
import pathlib
import re

TABLE = pathlib.Path(__file__).resolve().parents[2] / "loader" / "src" / "main" / "resources" / "legacyconnector" / "engine-mods.tsv"
BACKPORTS = TABLE.with_name("backport-mods.tsv")


def norm(s):
    return re.sub(r"[^a-z0-9]+", "", (s or "").lower())


def load(path=TABLE):
    """[{id, versions: set, names: [..], replacement, reason}] in file order."""
    rows = []
    for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        c = line.split("\t")
        if len(c) < 5:
            continue
        rows.append({"id": c[0].strip().lower(), "versions": set(c[1].strip().split(",")),
                     "names": [n for n in c[2].split("|") if n.strip()], "replacement": c[3].strip(), "reason": c[4].strip()})
    return rows


def load_backports(path=BACKPORTS):
    """The back-port rows in the form of load(), with "checked": the lower-case mod versions the loader leaves out."""
    rows = []
    for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        c = line.split("\t")
        rows.append({"id": c[0].strip().lower(), "versions": set(c[1].strip().split(",")), "names": [n for n in c[2].split("|") if n.strip()],
                     "checked": set(c[3].strip().lower().split(",")), "replacement": "", "reason": "Minecraft 1.21.1 has its features (" + c[4].strip() + ")",
                     "own": c[5].strip() if len(c) > 5 else ""})
    return rows


def load_all():
    return load() + load_backports()


_index = {}
_loaded = []


def _table():
    if not _loaded:
        _loaded.append(load_all())
    return _loaded[0]


def _by(mc, rows):
    key = (mc, id(rows))
    if key not in _index:
        ids, names = {}, {}
        for r in rows:
            if mc in r["versions"]:
                ids[norm(r["id"])] = r
                ids[r["id"]] = r
                if "checked" in r:
                    continue   # a name says nothing about the version
                names[norm(r["id"])] = r
                for n in r["names"]:
                    names[norm(n)] = r
        _index[key] = (ids, names)
    return _index[key]


def find(mc, mod_ids=(), mod_names=(), rows=None, mod_versions=()):
    """The table row for a mod of Minecraft version `mc`, matched by mod id (the loader's rule) or, for site data that only has display names, by a listed name; else None.
    A jar counts only when ALL its mods match (as LibraryBridges.obsoleteReason): the first mod's row is returned."""
    rows = rows if rows is not None else _table()
    ids, names = _by(mc, rows)
    hits = []
    for n, i in enumerate(mod_ids):
        r = ids.get((i or "").lower()) or ids.get(norm(i))
        if r and "checked" in r and (n >= len(mod_versions) or (mod_versions[n] or "").strip().lower() not in r["checked"]):
            r = None   # another version of a back-port loads
        hits.append(r)
    if mod_ids and all(hits):
        return hits[0]
    if not mod_ids:
        for n in mod_names:
            r = names.get(norm(n))
            if r:
                return r
    return None


def describe(row):
    """One sentence for a site entry's notes."""
    if "checked" in row:
        own = " Its own content that goes with it: " + row["own"] + "." if row.get("own") else ""
        return "Not needed: " + row["reason"] + "." + own + " Not loaded by default; mods.loadBackports loads it."
    text = "Engine mod: not needed. " + row["reason"][0].upper() + row["reason"][1:].rstrip(".") + "."
    if row["replacement"]:
        text += " Modern replacement: " + row["replacement"] + "."
    return text
