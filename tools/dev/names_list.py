"""Shared helpers for the name mapping lists (loader/src/main/resources/legacyconnector/names, docs/wiki/Name-Mappings.md)."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
NAMES = ROOT / "loader" / "src" / "main" / "resources" / "legacyconnector" / "names"
COMPAT = NAMES / "compat"
KINDS = ("dimension", "biome", "block-item", "effect", "enchantment")
NAME_RE = re.compile(r"[a-z0-9/._-]+")


def sort_key(row):
    mod, key = row[0], row[1]
    try:
        return (mod, 0, int(key), "")
    except ValueError:
        return (mod, 1, 0, key)


def read(path):
    """(header lines, rows) of one list; rows are [mod, key, name]."""
    header, rows = [], []
    if not path.exists():
        return header, rows
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        if line.startswith("#"):
            header.append(line)
            continue
        rows.append(line.split("\t"))
    return header, rows


def write(path, header, rows):
    rows = sorted(rows, key=sort_key)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("".join(h + "\n" for h in header) + "".join("\t".join(r[:3]) + "\n" for r in rows), encoding="utf-8", newline="\n")


def compat_files():
    """The mod-specific lists named in compat/index.txt."""
    index = COMPAT / "index.txt"
    if not index.exists():
        return []
    return [COMPAT / l.strip() for l in index.read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")]


def list_files(kind):
    return [NAMES / f"{kind}.tsv"] + [f for f in compat_files() if f.name.endswith(f"-{kind}.tsv")]


def normalize(text):
    """A display name as a resource path: 'Candy Plains' -> candy_plains."""
    s = re.sub(r"[^a-z0-9/._-]+", "_", text.strip().lower())
    return re.sub(r"_+", "_", s).strip("_")
