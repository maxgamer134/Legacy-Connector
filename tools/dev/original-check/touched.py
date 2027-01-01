"""The old game's classes a change touches, for the comparison with the original on a pull request (docs/wiki/Development.md, "Original against ours").
usage: py -3 -I tools/dev/original-check/touched.py <version> <commit before>   prints one class name a line (1.12.2, 1.7.10: of classes-<version>-forge.txt),
nothing when the change touches none. Shim classes: changed themselves, or naming a bridge class that changed. 1.16.5 and 1.20.1: the classes of the
changed table rows, and of the rows that lead to a changed helper class."""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
TABLES = "loader/src/main/resources/legacyconnector/forward/"
JAVA = "src/main/java/"
# the stages a class of the version passes (LegacyVersion.forwardTableIds and ForwardStage)
STAGES = {"1.20.1": ["1.20.1"], "1.16.5": ["1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.19.4", "1.20.1"]}
GAME = re.compile(r"(?:net/minecraft|com/mojang)/[\w/$]+")


def git(*args):
    return subprocess.run(["git", "-c", "core.quotepath=false", *args], cwd=ROOT, check=True, capture_output=True, encoding="utf-8", errors="replace").stdout


def rows(text):
    """The game class a table row is about: the first one it names."""
    for line in text:
        found = None if line.startswith("#") else GAME.search(line)
        if found:
            yield found.group().replace("/", ".")


def shim(version, files):
    package = "legacyconnector/v" + version.replace(".", "_") + "/"
    listed = [line.split("#")[0].strip() for line in (ROOT / f"tools/dev/original-check/classes-{version}-forge.txt").read_text("utf-8").splitlines()]
    helpers = {Path(f).stem for f in files if f.startswith(JAVA + "org/")}
    names = re.compile(r"\b(?:" + "|".join(map(re.escape, sorted(helpers))) + r")\b") if helpers else None
    for name in filter(None, listed):
        file = JAVA + package + name.split("$")[0].replace(".", "/") + ".java"
        if file in files or names and (ROOT / file).is_file() and names.search((ROOT / file).read_text("utf-8")):
            yield name


def modern(version, files, before):
    helpers = {Path(f).stem for f in files if f.startswith(JAVA)}
    for stage in STAGES[version]:
        folder = TABLES + stage + "/"
        if any(f.startswith(folder) and f.endswith(".tsv") for f in files):
            changed = git("diff", "-U0", "--no-color", before, "HEAD", "--", folder + "*.tsv").splitlines()
            yield from rows(line[1:] for line in changed if line[:1] in "+-" and line[:3] not in ("+++", "---"))
        if helpers:
            for table in sorted((ROOT / folder).glob("*.tsv")):
                for line in table.read_text("utf-8").splitlines():
                    if any(re.split(r"[/$]", cell)[-1] in helpers or cell.split("/")[-1].split("$")[0] in helpers for cell in line.split("\t")[1:]):
                        yield from rows([line])


def main(version, before):
    files = set(git("diff", "--name-only", before, "HEAD").splitlines())
    found = modern(version, files, before) if version in STAGES else shim(version, files)
    for name in sorted(set(found)):
        print(name)


if __name__ == "__main__":
    sys.stdout.reconfigure(newline="\n")
    main(*sys.argv[1:])
