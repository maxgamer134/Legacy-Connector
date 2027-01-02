#!/usr/bin/env python3
"""One broken Fabric mod ends the start for all of them (Sinytra Connector stops the game). For a test of many mods that hides the others, so the harness
takes out the jars the failed start names and starts again (verify.sh for the server suites, client.py for the client scenarios). Each jar taken out counts
as a failed mod with its reason. Only the test's own mods folder is touched.

Some errors name no mod at all: a mixin's code in the game's own class (a static initializer without a field it sets). The layer finds the mod by the mixins
of the jars it translated and notes it in .legacyconnector/fabric-failed.tsv (loader class FailedStarts); that note is read when the log names nobody.

usage: fabric_drop.py <mods/fabric-... folder> <folder for the jars taken out> <record.json> <log or crash report> [...]
Exit 0 when at least one jar was taken out (start again), 1 when the failure names none of them.
"""
import glob
import json
import os
import re
import shutil
import sys
import zipfile

STAMPED = re.compile(r"^\[[^\]]{4,40}\] \[")
MAX_STARTS = 8  # starts of one set of mods, the first included
BUDGET = 35 * 60  # seconds after which no other start begins
# what names the file, and what names the mod id; the text after the hit gives the reason
BY_FILE = [r"Encountered error while transforming jar file \S*?[\\/]([^\\/\s]+\.jar)", r"\[Connector\]\S* Error transforming file (?:\xa7.)?([^\s\xa7]+\.jar)",
           r"Mod file (?:[^\w\s]+[0-9a-fr])?(\S+?\.jar)\S{0,4} has failing mixins"]
BY_ID = [r"due to errors, provided by '([^']+)'",
         r"MixinPreProcessorException: Attach error for \S+ from mod ([\w-]+)",
         r"(?:Mixin apply (?:for mod \S+ )?failed|Critical injection failure|InvalidMixinException|InvalidInjectionException|MixinTransformerError)[^\n]*? from mod ([\w-]+)",
         r"(?m)^\W*Mod '[^'\n]*' \(([\w-]+)\) \S+ requires", r"(?m)^\W*Mod (?:\xa7.)?([\w-]+)(?:\xa7.)? requires "]
# a frame of a mod's own module, or of a mixin handler of the mod that was merged into the game (handler$dkp000$mymod$register)
FRAME = re.compile(r"(?m)^\s+at TRANSFORMER/([\w-]+)@[^\n(]*?(?:\w+\$[a-z]{3}\w{3}\$([\w-]+?)\$[\w$]+)?\(")


NOT_FATAL = ("loaded too early, modded registry-based materials",)


def mods(folder):
    """{jar file name: the ids in it, its own first, those of its nested jars after it}"""
    out = {}
    for path in sorted(glob.glob(os.path.join(glob.escape(folder), "*.jar"))):
        ids = []
        try:
            with zipfile.ZipFile(path) as z:
                read_ids(z, ids, 0)
        except (OSError, zipfile.BadZipFile):
            pass
        out[os.path.basename(path)] = ids
    return out


def read_ids(z, ids, depth):
    names = z.namelist()
    if "fabric.mod.json" in names:
        try:
            ident = json.loads(z.read("fabric.mod.json").decode("utf-8-sig"), strict=False).get("id")
            if isinstance(ident, str):
                ids.append(ident.replace("-", "_"))
        except (ValueError, AttributeError, RuntimeError):
            pass
    for n in names if depth < 3 else ():
        if n.endswith(".jar") and z.getinfo(n).file_size < 64 << 20:
            try:
                with z.open(n) as f, zipfile.ZipFile(f) as inner:
                    read_ids(inner, ids, depth + 1)
            except (OSError, zipfile.BadZipFile, RuntimeError):
                pass


def reason(text, at):
    """(one line, the lines worth reading) of the trace that starts in the line of `at`."""
    start = text.rfind("\n", 0, at) + 1
    lines = text[start:start + 60000].splitlines()
    end = next((i for i, l in enumerate(lines) if i and STAMPED.match(l)), len(lines))
    trace = lines[1:end]
    causes = [l.strip() for l in trace if l.startswith("Caused by: ")]
    task = next((m.group(1) for l in trace for m in [re.search(r"Failed to execute task (\S+?)(?:\.class)?$", l)] if m), None)
    words = causes[-1][len("Caused by: "):] if causes else re.sub(r"^(?:\[[^\]]*\] ?)+:? ?", "", lines[0]).strip()
    if "has failing mixins" in lines[0]:
        words = "failing mixins: " + "; ".join(l.strip(" -") for l in trace[:12] if "#" in l)
    if lines[0].strip() == "Stacktrace:":
        # a crash report's trace: the exception is named at its head, under the description
        named = re.findall(r"^Description: .*(?:\r?\n)+(\S.*)$", text[:start], re.M)
        words = named[-1].strip() if named else words
    shown = [l for l in trace if not re.match(r"\s+at (?:java\.base|MC-BOOTSTRAP/cpw|MC-BOOTSTRAP/fml_loader|jdk\.)", l)][:30]
    shown += [l for l in trace if l.startswith("Caused by: ") and l not in shown]
    return re.sub(r"\xa7.", "", (task + ": " if task else "") + words)[:300], [l[:1500 if "Exception" in l or "Error" in l else 300] for l in lines[:1] + shown]


def entry(text, at):
    """Where the log entry begins that the trace line at `at` belongs to: its stamped line, that of an uncaught exception, or in a text without stamps (a
    crash report) the line that names the error."""
    end, named = text.rfind("\n", 0, at), None
    while end > 0:
        start = text.rfind("\n", 0, end) + 1
        line = text[start:end]
        if STAMPED.match(line) or line.startswith("Exception in thread"):
            return start
        if named is None and line and not re.match(r"\s|Caused by: ", line):
            named = start
        end = start - 1
    return named or 0


def noted(folder):
    """{jar file name: reason} of the layer's own note about the start that just ended; folder: <game>/mods/fabric-..."""
    out = {}
    for line in read(os.path.join(folder, "..", "..", ".legacyconnector", "fabric-failed.tsv")).splitlines():
        parts = line.split("\t", 3)
        if len(parts) == 4:
            out[parts[0].split("|", 1)[0]] = parts[3]
    return out


def culprits(texts, jars, notes=None):
    """{jar file name: (reason, trace lines)} of the mods a failed start blames. Every mod the loader names; when it names none, those of the layer's note
    (noted), and without one the mod in the last trace, the crash report before the log."""
    owner = {}
    for name, ids in jars.items():
        for i, ident in enumerate(ids):
            if i == 0 or ident not in owner:
                owner[ident] = name

    def file_of(name):
        # Connector names a nested jar <outer>$<inner>.jar
        name = name.split("$", 1)[0]
        name = name if name.endswith(".jar") else name + ".jar"
        return name if name in jars else None

    out = {}
    for text in texts:
        for rxs, find in ((BY_FILE, file_of), (BY_ID, lambda i: owner.get(i.replace("-", "_")))):
            for rx in rxs:
                for hit in re.finditer(rx, text):
                    name = find(hit.group(1))
                    if name and name not in out:
                        out[name] = reason(text, hit.start())
    if not out:
        out = {name: (why, []) for name, why in sorted((notes or {}).items()) if name in jars}
    if not out:
        # the crash report is given after the log and knows best. In a log an error the game went on from (NeoForge's "Sheets loaded too early") may stand
        # before the one that ended it, so the last trace with a mod in it counts, one of an uncaught or fatal error before all others
        for text in reversed(texts):
            entries = {}
            for hit in FRAME.finditer(text):
                name = owner.get((hit.group(2) or hit.group(1)).replace("-", "_"))
                if name:
                    at = entry(text, hit.start())
                    end = text.find("\n", at)
                    # NeoForge only logs this one and goes on: the mod in it ended no start
                    if not any(n in text[at:len(text) if end < 0 else end] for n in NOT_FATAL):
                        entries.setdefault(at, name)
            if entries:
                fatal = [at for at in entries if text.startswith("Exception in thread", at) or "/FATAL]" in text[at:text.find("\n", at)]]
                at = max(fatal or entries)
                why, lines = reason(text, at)
                return {entries[at]: ("last trace with a mod in it: " + why, lines)}
    return out


def take_out(folder, aside, record, texts):
    """Moves the blamed jars out of the folder and notes them; {jar: reason}."""
    found = culprits(texts, mods(folder), noted(folder))
    if not found:
        return {}
    os.makedirs(aside, exist_ok=True)
    try:
        with open(record, encoding="utf-8") as f:
            known = json.load(f)
    except (OSError, ValueError):
        known = {}
    for name, (why, lines) in found.items():
        print("Fabric mod taken out: %s: %s" % (name, why))
        print("\n".join("    " + l for l in lines[1:]))
        shutil.move(os.path.join(folder, name), os.path.join(aside, name))
        known[name] = why
    with open(record, "w", encoding="utf-8") as f:
        json.dump(known, f, indent=1, sort_keys=True)
    return {n: why for n, (why, _) in found.items()}


def read(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return ""


def main(argv):
    if len(argv) < 5:
        sys.stderr.write(__doc__)
        return 2
    return 0 if take_out(argv[1], argv[2], argv[3], [read(p) for p in argv[4:]]) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
