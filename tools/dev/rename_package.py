"""Renames one part of the project's package names (org.OLD.legacyconnector -> org.NEW.legacyconnector) in every tracked file and folder.

  python tools/dev/rename_package.py OLD NEW            the working copy (must be committed); then look at it and commit
  python tools/dev/rename_package.py OLD NEW --check    only says what is left of OLD (exit code 1 when something is)

For a branch or fork from before a rename (RENAME = the commit on master that did it): `git merge RENAME^`, run this there and commit,
`git merge -s ours RENAME`, then merge master as usual. Merging master directly, or only running this first, conflicts wherever a line with the name
has a change beside it, because git compares both sides with the old names. OLD and NEW are plain words; every spelling (org.OLD, org/OLD, org\\OLD, org$OLD) is covered, .gz lists too.
"""
import concurrent.futures
import gzip
import os
import re
import subprocess
import sys


def tracked(root):
    out = subprocess.run(["git", "ls-files", "-z"], cwd=root, check=True, capture_output=True).stdout
    return [p for p in out.decode("utf-8").split("\0") if p]


def rewrite(data, old, new):
    """The file's content with the new name; compiled classes are left alone (their strings carry a length)."""
    if data[:4] == b"\xca\xfe\xba\xbe":
        return data
    if data[:2] == b"\x1f\x8b":
        text = gzip.decompress(data)
        return gzip.compress(text.replace(old, new), 9, mtime=0) if old in text else data
    return data.replace(old, new)


def holds(data, old):
    return old in (gzip.decompress(data) if data[:2] == b"\x1f\x8b" else data)


def main(argv):
    check = "--check" in argv
    names = [a for a in argv if a != "--check"]
    if len(names) != 2 or not all(re.fullmatch(r"[a-z][a-z0-9_]*", n) for n in names):
        print(__doc__)
        return 2
    old, new = (n.encode() for n in names)
    root = subprocess.run(["git", "rev-parse", "--show-toplevel"], check=True, capture_output=True, text=True).stdout.strip()
    files = tracked(root)

    def one(path):
        full = os.path.join(root, path)
        if os.path.islink(full) or not os.path.isfile(full):
            return None
        with open(full, "rb") as f:
            data = f.read()
        if check:
            return path if holds(data, old) or names[0] in path.lower() else None
        changed = rewrite(data, old, new)
        if changed != data:
            with open(full, "wb") as f:
                f.write(changed)
        return path if holds(changed, old) else None

    if not check and subprocess.run(["git", "status", "--porcelain", "--untracked-files=no"], cwd=root, capture_output=True).stdout.strip():
        print("commit your changes first")
        return 2
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        left = [p for p in pool.map(one, files) if p]
    if not check:
        folders = sorted({m.group(1) for p in files for m in [re.match(r"((?:.*/)?%s)/" % names[0], p)] if m})
        for folder in folders:
            target = folder[: -len(names[0])] + names[1]
            subprocess.run(["git", "mv", folder, target], cwd=root, check=True)
        subprocess.run(["git", "add", "-u"], cwd=root, check=True)
        print("%d folders moved" % len(folders))
    for p in left[:50]:
        print("left:", p)
    return 1 if left else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
