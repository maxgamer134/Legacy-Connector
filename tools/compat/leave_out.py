#!/usr/bin/env python3
"""Mods left out of the site data at the maintainer's request.

leave-out.sha256 beside this file holds one SHA-256 per line: of a mod id or a mod name, lower case with everything but letters and
digits removed. Only the hashes are stored. A text names such a mod when one of its words, or a run of up to six words of two or more
characters, hashes to a line of the list, so "<name> 1.2.3", "<id>-1.2.3.jar" and "<name>: Extra" are all found.

usage: leave_out.py --add "<mod id or name>" [...]   add to the list (add the mod id, the name, and the names of its add-ons)
       leave_out.py --clean [docs/data]              remove the listed mods from every data file of that folder, counts included

Every script that writes a site data file passes the data through clean() first, so a probe, a report or a corpus run never brings
a listed mod back."""
import functools, hashlib, json, pathlib, re, sys

HERE = pathlib.Path(__file__).resolve().parent
LIST = HERE / "leave-out.sha256"
WORD = re.compile(r"[A-Za-z0-9]+(?:&[A-Za-z0-9]+)*")
LONGEST = 6
NAME_KEYS = ("name", "mod", "id", "reported_as", "jar", "file", "link", "example")


def norm(text):
    return re.sub(r"[^a-z0-9]", "", str(text).lower())


@functools.lru_cache(maxsize=None)
def digest(text):
    return hashlib.sha256(norm(text).encode("utf-8")).hexdigest()


def load(path=None):
    path = pathlib.Path(path or LIST)
    if not path.exists():
        return frozenset()
    return frozenset(s.strip() for s in path.read_text(encoding="utf-8").splitlines() if s.strip() and not s.startswith("#"))


def spans(text, listed=None):
    """(start, end) of each place of the text that names a listed mod, longest first at each word."""
    listed = load() if listed is None else listed
    if not listed:
        return []
    words = [(m.start(), m.end(), norm(m.group())) for m in WORD.finditer(str(text))]
    found, i = [], 0
    while i < len(words):
        end = None
        for n in range(min(LONGEST, len(words) - i), 0, -1):
            part = words[i:i + n]
            if n > 1 and any(len(w[2]) < 2 for w in part):
                continue
            if digest("".join(w[2] for w in part)) in listed:
                end = i + n
                break
        if end:
            found.append((words[i][0], words[end - 1][1]))
            i = end
        else:
            i += 1
    return found


def is_out(*texts, listed=None):
    listed = load() if listed is None else listed
    return any(t and spans(t, listed) for t in texts)


def scrub(text, listed=None):
    """The text with every listed name replaced by "a mod"."""
    for start, end in reversed(spans(text, listed)):
        text = text[:start] + "a mod" + text[end:]
    return text


def _entry_out(e, listed):
    if isinstance(e, str):
        return is_out(e, listed=listed)
    if isinstance(e, dict):
        return any(isinstance(e.get(k), str) and is_out(e[k], listed=listed) for k in NAME_KEYS)
    # a probe row: [name, version, kind, detail, ...]; other rows start with the name too
    return isinstance(e, list) and bool(e) and isinstance(e[0], str) and is_out(e[0], listed=listed)


def _walk(value, listed):
    if isinstance(value, str):
        return scrub(value, listed)
    if isinstance(value, list):
        return [_walk(v, listed) for v in value if not _entry_out(v, listed)]
    if isinstance(value, dict):
        return {k: _walk(v, listed) for k, v in value.items() if not is_out(k, listed=listed)}
    return value


def _run(run, listed):
    """One run of probe.json: the counts follow the rows that leave it."""
    rows = run.get("mods") or []
    gone = [r for r in rows if _entry_out(r, listed)]
    if gone:
        counts, assets = run.get("counts", {}), run.get("assets", {})
        for r in gone:
            if counts.get(r[2], 0) > 0:
                counts[r[2]] -= 1
            if assets.get("checked", 0) > 0:
                assets["checked"] -= 1
            if len(r) > 5:
                for refs, mods, n in (("layerRefs", "modsWithLayerProblems", r[4]), ("ownRefs", "modsWithOwnProblems", r[5])):
                    if n and refs in assets:
                        assets[refs] -= n
                        assets[mods] -= 1
    stubs = run.get("stubCounts")
    if stubs:
        out = [k for k in stubs if is_out(k, listed=listed)]
        for k in out:
            run["stubMembers"] = run.get("stubMembers", 0) - stubs.pop(k)
    if run.get("stubTop"):
        run["stubTop"] = [row for row in run["stubTop"] if not is_out(row[0], listed=listed)]
    return _walk(run, listed)


def clean(data, listed=None):
    """The data of mods.json, probe.json, reports.json, resources.json or probe-wanted.json without the listed mods."""
    listed = load() if listed is None else listed
    if not listed:
        return data
    if isinstance(data, dict) and isinstance(data.get("runs"), list):
        return {**data, "runs": [_run(r, listed) for r in data["runs"]]}
    return _walk(data, listed)


def clean_worklist(text, listed=None):
    """An audit-worklist TSV: the names leave the example columns and the mod count; a row of such a mod alone leaves."""
    listed = load() if listed is None else listed
    out = []
    for line in text.split("\n"):
        cells = line.split("\t")
        if len(cells) == 6 and is_out(line, listed=listed):
            names = cells[4].split(", ")
            kept = [n for n in names if not is_out(n, listed=listed)]
            count = int(cells[2]) - (len(names) - len(kept)) if cells[2].isdigit() else None
            if count is not None and count <= 0:
                continue
            cells[2] = cells[2] if count is None else str(count)
            cells[4] = ", ".join(kept)
            cells[5] = ", ".join(s for s in cells[5].split(", ") if not is_out(s, listed=listed))
            line = "\t".join(cells)
        out.append(line)
    return "\n".join(out)


def clean_folder(folder, listed=None):
    """Cleans the data files of a folder in place, each in the layout its writer uses; returns the names of the changed files."""
    listed = load() if listed is None else listed
    changed = []
    for path in sorted(pathlib.Path(folder).iterdir()):
        if path.name in ("mods.json", "probe.json", "reports.json", "resources.json", "probe-wanted.json"):
            data = json.loads(path.read_text(encoding="utf-8"))
            new = clean(json.loads(json.dumps(data)), listed)
            if new == data:
                continue
            layout = {"separators": (",", ":")} if path.name == "resources.json" else {"indent": 1}
            path.write_text(json.dumps(new, ensure_ascii=False, **layout) + "\n", encoding="utf-8", newline="\n")
        elif path.name.startswith("audit-worklist-") and path.suffix == ".tsv":
            text = path.read_text(encoding="utf-8")
            new = clean_worklist(text, listed)
            if new == text:
                continue
            path.write_text(new, encoding="utf-8", newline="\n")
        else:
            continue
        changed.append(path.name)
    return changed


def main(args):
    if args[:1] == ["--add"] and len(args) > 1:
        have = load()
        lines = LIST.read_text(encoding="utf-8") if LIST.exists() else "# SHA-256 of mod ids and names left out of the site data at the maintainer's request (tools/compat/leave_out.py).\n"
        for name in args[1:]:
            if norm(name) and digest(name) not in have:
                lines += digest(name) + "\n"
        LIST.write_text(lines, encoding="utf-8", newline="\n")
    elif args[:1] == ["--clean"]:
        folder = args[1] if len(args) > 1 else HERE.parents[1] / "docs" / "data"
        print("changed:", ", ".join(clean_folder(folder)) or "nothing")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
