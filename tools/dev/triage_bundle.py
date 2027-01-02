#!/usr/bin/env python
"""Ranked suspects from a Legacy Connector bug report bundle or report file.

Usage: python tools/dev/triage_bundle.py <legacyconnector-bundle-*.zip | legacyconnector-degraded.txt | legacyconnector-report.txt> [--top N] [--stubs-only]

Reads the runtime diagnostics ledgers (logs/legacyconnector-degraded.txt, the "Degraded behaviour" summary: swallowed failures, stub and
miss census, world generation audit, render audit, GL/shader notes) and prints, per legacy mod, a score and the entries that made it, plus the
"Runtime problems" counts of legacyconnector-report.txt and the probe files of the bundle. Plain text out; no file is written.

With --stubs-only, show recorded runtime stub and default-return hits by owner, ordered by visible hit count. --top limits owners.
Files that count per stage of the session (loading, opening a world, playing) are ordered by the hits while playing first, and each line says
how many there were in each stage. Older files have one count per member and are shown as before.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import re
import sys
import zipfile

# heading (Degraded.Category label) -> (short name, weight per distinct entry, weight per 1000 occurrences, is a defect indicator)
HEADINGS = [
    ("exception swallowed by the layer", "swallowed failure", 10, 1),
    ("legacy call failed", "legacy call failed", 8, 1),
    ("call reached a stub or default return", "stub hit", 3, 0.5),
    ("reflection lookup by name that found nothing", "reflection miss", 2, 0.1),
    ("legacy class lookup by name of an absent class", "class miss", 3, 0.1),
    ("lookup of an absent block, item, entity, sound, fluid or ore name", "name miss", 1, 0.05),
    ("legacy event with subscribers that the layer never posted", "event never posted", 2, 0),
    ("old event with subscribers that did not come in this session", "event not seen", 0, 0),
    ("legacy network packet dropped", "packet dropped", 6, 1),
    ("world generation: block writes", "generation writes", 0, 0),
    ("world generation: tile entities", "generation tile entities", 0, 0),
    ("world generation: entities", "generation entities", 0, 0),
    ("world generation: generators and structures", "generators", 0, 0),
    ("entity spawn attempts", "spawn audit", 0, 0),
    ("renderer drew nothing", "render audit", 0, 0),
    ("renderer drew with a missing texture", "render texture", 8, 1),
    ("baked model with no quads", "model without quads", 8, 1),
    ("legacy shader program problem", "shader", 6, 1),
    ("GL call not emulated", "GL not emulated", 1, 0.05),
    ("member missing in 1.21.1", "soft link", 2, 0.2),
    ("mixin not applied", "mixin not applied", 5, 0),
    ("asset generation cap hit", "asset cap", 4, 0),
    ("asset fell back to a default", "asset fallback", 4, 0),
    ("block render type without a handler", "render type", 4, 0),
]

BAD_WRITE = re.compile(r"dropped|refused|lost|NEVER RAN|rejected|drew nothing")
# outcomes that are by design (the deep pass takes the ores, a structure keeps its own blocks): counted, not suspicious
BY_DESIGN = re.compile(r"ore split|into a modern structure")


def read_text(path):
    out = {}
    if path.lower().endswith(".zip"):
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                try:
                    out[n] = z.read(n).decode("utf-8", "replace")
                except KeyError:
                    pass
    else:
        with open(path, encoding="utf-8", errors="replace") as f:
            out[path.replace("\\", "/").split("/")[-1]] = f.read()
    return out


def parse_degraded(text):
    """owner -> list of (heading, key line, count, message, stack lines)."""
    owners = {}
    owner = None
    heading = None
    entry = None
    for raw in text.splitlines():
        if re.match(r"^  \S", raw):
            owner = raw.strip()
            heading = None
            owners.setdefault(owner, [])
        elif re.match(r"^    \S", raw) and owner:
            heading = re.sub(r": \d+ distinct, \d+ time\(s\)$", "", raw.strip())
        elif re.match(r"^      \S", raw) and owner and heading:
            m = re.match(r"^(.*) x(\d+)(?:: (.*))?$", raw.strip())
            if m:
                entry = [heading, m.group(1), int(m.group(2)), m.group(3) or "", []]
                owners[owner].append(entry)
            else:
                entry = None
        elif raw.startswith("          ") and entry is not None:
            entry[4].append(raw.strip())
    return owners


def classify(heading):
    for prefix, name, w_distinct, w_count in HEADINGS:
        if heading.startswith(prefix):
            return name, w_distinct, w_count
    return heading, 1, 0


def score(entries):
    total = 0.0
    per = []
    for heading, key, count, msg, stack in entries:
        name, w_d, w_c = classify(heading)
        s = w_d + w_c * count / 1000.0
        if name in ("generation writes", "generation tile entities", "generation entities", "generators", "render audit") and BAD_WRITE.search(key) and not BY_DESIGN.search(key):
            s = 5 + min(count, 10000) / 500.0
        elif name in ("generation writes", "generation tile entities", "generation entities", "generators", "render audit", "spawn audit"):
            s = 0
        if s > 0:
            total += s
            per.append((s, name, key, count, msg, stack))
    per.sort(key=lambda p: -p[0])
    return total, per


# the counts per stage at the end of an entry; for a member past the limit of its mod only the calls while playing are known
STAGES = re.compile(r"\[playing (\d+), (?:opening a world (\d+), loading (\d+)|other calls not kept)\]$")


def stages(message):
    """(playing, opening a world, loading) of an entry; the last two None when they were not kept; None for a file without stages."""
    m = STAGES.search(message)
    return tuple(None if n is None else int(n) for n in m.groups()) if m else None


def print_stub_hits(owners, top, from_summary):
    ranked = []
    for owner, entries in owners.items():
        hits = sorted(((key, count, stages(message)) for heading, key, count, message, _ in entries
                       if count > 0 and classify(heading)[0] == "stub hit"),
                      key=lambda hit: (-(hit[2] or (0,))[0], -hit[1], hit[0]))
        if hits:
            ranked.append((sum(hit[1] for hit in hits), owner, hits, sum(hit[2][0] for hit in hits if hit[2])))
    ranked.sort(key=lambda group: (-group[3], -group[0], group[1]))
    staged = any(hit[2] for group in ranked for hit in group[2])

    print("RECORDED RUNTIME STUB HITS (synthesized APIs or legacy default returns)")
    if from_summary:
        print("Report summary may omit entries; totals and ranking use only the visible rows.")
    if not ranked:
        print("No stub hits listed in the input. This does not establish that no stubs were called.")
        return
    if staged:
        print("Ordered by the hits while a world was played. A hit does not prove a visible fault.")
    for total, owner, hits, playing in ranked[:top]:
        print(f"  {owner}: {total} listed hit(s)" + (f", {playing} while playing" if staged else ""))
        for key, count, when in hits:
            if when is None:
                more = ""
            elif when[1] is None:
                more = f"  ({when[0]} while playing; other calls not kept)"
            else:
                more = "  (%d while playing, %d opening a world, %d loading)" % when
            print(f"    {key} x{count}{more}")


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    top = 12
    if "--top" in argv:
        top = int(argv[argv.index("--top") + 1])
    stubs_only = "--stubs-only" in argv[2:]
    files = read_text(argv[1])
    degraded = next((t for n, t in files.items() if "degraded" in n), "")
    report = next((t for n, t in files.items() if n.endswith("legacyconnector-report.txt")), "")
    probes = {n: t for n, t in files.items() if "legacyconnector-probe-" in n}
    if argv[1].lower().endswith("legacyconnector-report.txt"):
        report = next(iter(files.values()))
    if (argv[1].lower().endswith(".txt") and (not stubs_only or not report)
            and "Degraded behaviour" in next(iter(files.values()))):
        degraded = next(iter(files.values()))

    from_summary = False
    if not degraded and report:
        i = report.find("Runtime diagnostics ledgers")
        j = report.find("\nRuntime problems", i + 1) if i >= 0 else -1
        if i >= 0:
            degraded = report[i:j if j > 0 else len(report)]
            from_summary = True
    owners = parse_degraded(degraded)
    if stubs_only:
        print_stub_hits(owners, top, from_summary)
        return 0
    ranked = []
    for owner, entries in owners.items():
        total, per = score(entries)
        ranked.append((total, owner, per))
    ranked.sort(key=lambda r: -r[0])

    print("SUSPECTS (per legacy mod or subsystem; score = weighted failures, stubs, dropped writes, empty renders)")
    print("-" * 100)
    if not ranked:
        print("no ledger entries found (is legacyconnector-degraded.txt in the bundle?)")
    for total, owner, per in ranked[:top]:
        if total <= 0:
            continue
        print("%7.1f  %s" % (total, owner))
        for s, name, key, count, msg, stack in per[:5]:
            print("          [%s] %s x%d%s" % (name, key[:150], count, (": " + msg[:100]) if msg else ""))
            if name == "swallowed failure" and stack:
                for line in stack[:4]:
                    print("              " + line[:150])
    if report:
        m = re.search(r"Runtime problems.*?(?=\n\S|\Z)", report, re.S)
        if m:
            print("\nRUNTIME PROBLEMS (content: missing textures, models, names; first lines)")
            for line in m.group(0).splitlines()[:15]:
                print("  " + line[:160])
    gameplay = next((t for n, t in files.items() if n.endswith("legacyconnector-gameplay.txt")), "")
    if gameplay:
        print("\nGAMEPLAY GAPS (mod code the game should have run)")
        for line in [x for x in gameplay.splitlines() if x.strip() and not x.startswith("    ")][:40]:
            print("  " + line[:200])
    if probes:
        print("\nPROBES in the bundle: " + ", ".join(sorted(probes)))
        for n, t in sorted(probes.items())[:2]:
            print("--- " + n)
            for line in t.splitlines()[:14]:
                print("  " + line[:160])
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
