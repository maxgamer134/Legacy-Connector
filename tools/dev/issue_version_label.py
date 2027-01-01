#!/usr/bin/env python3
"""Label issues with the legacy Minecraft version they are about (labels "1.7.10", "1.12.2", ..., "Beta 1.7.3").

usage: issue_version_label.py --issue N      one issue (the workflow .github/workflows/issue-version-label.yml)
       issue_version_label.py --all-open     every open issue (backfill)
       add --dry-run to print what would change

The version comes from the report form's field "Legacy Minecraft version of the mod"; without the form (bug reports,
hand-written issues) from a "(1.12.2)" in the title, then from a single version named in the title. 1.7.2 counts as 1.7.10
(its jars run on the 1.7.10 layer). An issue that names no version, or "Other", gets no label. Needs `gh` (GH_TOKEN, GH_REPO).
The issue text is data: it is only matched against the fixed version list below, never executed or passed to a shell.
"""
import json
import re
import subprocess
import sys

# newest first, as everywhere else
VERSIONS = ["1.20.1", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.14.4", "1.13.2", "1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9",
            "1.7.10", "1.6.4", "1.5.2", "1.4.7", "1.3.2", "1.2.5", "1.1", "1.0", "b1.7.3"]
# versions whose Fabric mods the layer translates for Sinytra Connector; each has a label of its own ("1.20.1 Fabric")
FABRIC = ["1.20.1", "1.19.2", "1.18.2", "1.16.5"]
COLOR = "0e8a16"   # green
# other spellings -> the version above
ALIASES = {"1.7.2": "1.7.10", "1.8": "1.8.9", "1.8.8": "1.8.9", "1.9": "1.9.4", "1.9.2": "1.9.4", "1.10": "1.10.2", "1.11": "1.11.2",
           "1.12": "1.12.2", "1.12.1": "1.12.2", "1.16.4": "1.16.5", "1.19": "1.19.2", "1.20": "1.20.1", "1.2.4": "1.2.5", "1.1.0": "1.1", "1.0.0": "1.0"}
FIELD = re.compile(r"^#{2,3}\s*Legacy Minecraft version of the mod\s*$\s*^(.+?)\s*$", re.M)
BETA = re.compile(r"\bbeta\s*1\.7\.3\b|\bb1\.7\.3\b", re.I)
FABRIC_WORD = re.compile(r"\bfabric\b", re.I)
FORGE_WORD = re.compile(r"\b(?:neo)?forge\b", re.I)
NUMBER = re.compile(r"(?<![\d.])1\.\d{1,2}(?:\.\d{1,2})?(?![\d.])")


def versions_in(text):
    """Every known version named in the text, in order of appearance."""
    found = []
    text = text or ""
    rest = text
    if BETA.search(text):
        found.append("b1.7.3")
        rest = BETA.sub(" ", text)
    for m in NUMBER.finditer(rest):
        v = ALIASES.get(m.group(0), m.group(0))
        if v in VERSIONS and v not in found:
            found.append(v)
    if FABRIC_WORD.search(text) and not FORGE_WORD.search(text):   # "Forge/Fabric" says nothing about the jar
        found = [v + " Fabric" if v in FABRIC else v for v in found]
    return found


def version_of(title, body):
    m = FIELD.search((body or "").replace("\r\n", "\n"))
    if m:
        got = versions_in(m.group(1))
        if got:
            # an older form had the range option "1.8 - 1.12.2", which meant the 1.12.2 layer: a range counts as its newest end
            return got[-1] if re.search(r"\d\s+-\s+1\.", m.group(1)) else got[0]
    # "[Compat] Some Mod 1.2 (1.12.2)": the version in the last parentheses of the title
    for inner in reversed(re.findall(r"\(([^()]*)\)", title or "")):
        got = versions_in(inner)
        if got:
            return got[0]
    got = versions_in(title)
    return got[0] if len(got) == 1 else None


def label_of(version):
    return "Beta 1.7.3" if version == "b1.7.3" else version


VERSION_LABELS = {label_of(v) for v in VERSIONS} | {v + " Fabric" for v in FABRIC}


def gh(*args):
    return subprocess.run(["gh", *args], check=True, capture_output=True, text=True, encoding="utf-8").stdout


def apply(issue, existing, dry):
    """Returns a line describing the change, or None when nothing changes."""
    version = version_of(issue.get("title"), issue.get("body"))
    have = [l["name"] for l in issue.get("labels", []) if l["name"] in VERSION_LABELS]
    want = [label_of(version)] if version else []
    add = [l for l in want if l not in have]
    remove = [l for l in have if l not in want] if want else []   # no version found: leave a hand-set label alone
    if not add and not remove:
        return None
    if not dry:
        for l in add:
            if l not in existing:
                gh("label", "create", l, "--color", COLOR, "--description", "Legacy Minecraft version the issue is about", "--force")
                existing.add(l)
        args = ["issue", "edit", str(issue["number"])]
        for l in add:
            args += ["--add-label", l]
        for l in remove:
            args += ["--remove-label", l]
        gh(*args)
    return "#%d %s%s" % (issue["number"], " ".join("+" + l for l in add), "".join(" -" + l for l in remove))


def main(argv):
    dry = "--dry-run" in argv
    existing = {l["name"] for l in json.loads(gh("label", "list", "--limit", "300", "--json", "name"))}
    if "--all-open" in argv:
        issues = json.loads(gh("issue", "list", "--state", "open", "--limit", "1000", "--json", "number,title,body,labels"))
    elif "--issue" in argv:
        n = argv[argv.index("--issue") + 1]
        if not n.isdigit():
            sys.exit("issue number expected")
        issues = [json.loads(gh("issue", "view", n, "--json", "number,title,body,labels"))]
    else:
        sys.exit(__doc__)
    changed = 0
    for issue in sorted(issues, key=lambda i: i["number"]):
        line = apply(issue, existing, dry)
        if line:
            changed += 1
            print(line)
    print("%d of %d issue(s) %s" % (changed, len(issues), "would change" if dry else "changed"))


if __name__ == "__main__":
    main(sys.argv[1:])
