#!/usr/bin/env python3
"""own_tests.py <plan.json>: compiles, runs the named test classes, then each control (a patch that takes the repair away), and says what happened.

plan: {"main": [patterns], "loader": [patterns], "controls": [{"name", "patch", "main": [...], "loader": [...]}]}; patterns as for Gradle's --tests.
Exit code 0 only when the build compiles, every pattern ran at least one test (a test that skipped itself did not run), none failed, and every control
compiled and is RED. Written to build/own-tests: report.txt, report.json and Gradle's output."""
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = os.path.join("build", "own-tests")
RESULTS = {"main": "build/test-results/test", "loader": "loader/build/test-results/test"}
TASKS = {"main": ":test", "loader": ":loader:test"}
COMPILE = ["compileJava", "compileTestJava", ":loader:compileTestJava", "generateShimIndex", "checkShimMembers"]
LIMITS = os.path.join("tools", "dev", "gh-tests", "limits.gradle")
report = []


def say(text=""):
    report.append(text)
    print(text, flush=True)


def gradle(args, log):
    """The exit code; the output goes to a file, the workflow's log gets the summary only."""
    with open(os.path.join(OUT, log), "w", encoding="utf-8") as f:
        return subprocess.run(["bash", "./gradlew", "--console=plain", "--continue", "-I", LIMITS] + args, stdout=f, stderr=subprocess.STDOUT).returncode


def errors(log):
    with open(os.path.join(OUT, log), encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    take = {i + k for i, l in enumerate(lines) if re.search(r"error:|FAILED|went wrong|No tests found|Timeout has been exceeded", l) for k in range(9)}
    return [lines[i][:240] for i in sorted(take) if i < len(lines)][:80]


def matches(pattern, classname, method):
    """Gradle's rule: * stands for anything; a pattern that starts with a capital letter is held against the simple class name."""
    rule = re.compile(".*".join(re.escape(p) for p in pattern.split("*")) + r"\Z")
    names = [classname.rsplit(".", 1)[-1]] if pattern[:1].isupper() else [classname]
    names += [n.split("$")[0] for n in names if "$" in n]
    method = re.split(r"[(\[]", method)[0]
    return any(rule.match(n) or rule.match(n + "." + method) for n in names)


def read(kind):
    """[(class, method, 'passed' | 'failed' | 'skipped', message)] of the last run."""
    out = []
    for path in sorted(glob.glob(os.path.join(RESULTS[kind], "*.xml"))):
        suite = ET.parse(path).getroot()
        for case in suite.iter("testcase"):
            bad = case.find("failure") if case.find("failure") is not None else case.find("error")
            state = "failed" if bad is not None else "skipped" if case.find("skipped") is not None else "passed"
            text = "" if bad is None else bad.get("message") or bad.text or ""
            out.append((suite.get("name"), case.get("name"), state, text))
    return out


def counts(cases):
    table = {}
    for name, _, state, _ in cases:
        table.setdefault(name, dict(passed=0, failed=0, skipped=0))[state] += 1
    return table


def idle(patterns, cases):
    """The patterns that ran no test."""
    return [p for p in patterns if not any(state != "skipped" and matches(p, name, method) for name, method, state, _ in cases)]


def run(names, title, log):
    """(exit code of Gradle, all cases, {kind: patterns that ran nothing})"""
    args, cases, empty, started = [], [], {}, time.time()
    for kind in ("main", "loader"):
        for path in glob.glob(os.path.join(RESULTS[kind], "*.xml")):
            os.remove(path)
        if names.get(kind):
            args.append(TASKS[kind])
            for p in names[kind]:
                args += ["--tests", p]
    code = gradle(args, log)
    for kind in ("main", "loader"):
        if names.get(kind):
            found = read(kind)
            for name in {c[0] for c in found if c[2] == "failed"}:  # the whole stack trace and output
                path = os.path.join(RESULTS[kind], "TEST-%s.xml" % name)
                if os.path.isfile(path):
                    shutil.copyfile(path, os.path.join(OUT, "%s-%s.xml" % (log[:-4], name)))
            cases += found
            empty[kind] = idle(names[kind], found)
    table = counts(cases)
    total = [sum(c[k] for c in table.values()) for k in ("passed", "failed", "skipped")]
    say("%s: %d classes, %d tests: %d passed, %d failed, %d skipped (Gradle exit %d, %d s)" % ((title, len(table), sum(total)) + tuple(total) + (code, time.time() - started)))
    return code, cases, {k: v for k, v in empty.items() if v}


def failed(cases):
    for name, method, state, text in cases:
        if state == "failed":
            say("failed test: %s.%s" % (name.rsplit(".", 1)[-1], method))
            for line in [l for l in text.splitlines() if l.strip()][:6]:
                say("    " + ascii(line)[1:-1][:300])


def compiles(title, log):
    started = time.time()
    code = gradle(COMPILE, log)
    say("%s: compile %s (%d s)" % (title, "ok" if code == 0 else "FAILED", time.time() - started))
    if code:
        for l in errors(log):
            say("    " + l)
    return code == 0


def own(plan):
    if not compiles("branch", "compile.txt"):
        return False
    code, cases, empty = run(plan, "branch", "tests.txt")
    for name, c in sorted(counts(cases).items()):
        say("  %s passed=%d failed=%d skipped=%d" % (name, c["passed"], c["failed"], c["skipped"]))
    failed(cases)
    for kind, patterns in empty.items():
        for p in patterns:
            say("failed test: %s (%s) ran no test" % (p, kind))
    if code and not any(c[2] == "failed" for c in cases):
        for l in errors("tests.txt"):
            say("    " + l)
    return code == 0 and not empty and not any(c[2] == "failed" for c in cases)


def control(c, number):
    """True when the repair's absence is seen: it compiles and a named test fails. Anything else proves nothing."""
    title = "control %s" % c["name"]
    patch = ["git", "apply", "--whitespace=nowarn", c["patch"]]
    if subprocess.run(patch).returncode:
        say("%s: PROVES NOTHING, its patch does not apply" % title)
        return False
    try:
        if not compiles(title, "control%d-compile.txt" % number):
            say("%s: PROVES NOTHING, it does not compile" % title)
            return False
        code, cases, empty = run(c, title, "control%d-tests.txt" % number)
    finally:
        subprocess.run(patch[:2] + ["-R"] + patch[2:], check=True)
    red = sorted({name for name, _, state, _ in cases if state == "failed"})
    for name, method, state, text in cases:
        if state == "failed":
            lines = [ascii(l)[1:-1][:300] for l in text.splitlines() if l.strip()] or [""]
            say("  red as expected: %s.%s: %s" % (name.rsplit(".", 1)[-1], method, lines[0]))
            for line in lines[1:8] + (["..."] + lines[-3:] if len(lines) > 11 else lines[8:]):
                say("      " + line)
    for name in sorted(set(counts(cases)) - set(red)):
        say("  stayed green: " + name)
    for kind, patterns in empty.items():
        for p in patterns:
            say("  %s (%s) ran no test" % (p, kind))
    if not red:
        say("failed test: %s: nothing failed without the repair%s" % (title, "" if code == 0 else ", but Gradle ended with %d" % code))
        for l in errors("control%d-tests.txt" % number) if code else ():
            say("    " + l)
    return bool(red) and not empty


def main(path):
    os.makedirs(OUT, exist_ok=True)
    with open(path, encoding="utf-8") as f:
        plan = json.load(f)
    good = own(plan)
    verdicts = []
    for number, c in enumerate(plan["controls"], 1):
        if not good:
            say("control %s: not run, the branch itself is not green" % c["name"])
        else:
            verdicts.append(control(c, number))
    good = good and all(verdicts)
    say("own tests: " + ("ok" if good else "FAILED"))
    with open(os.path.join(OUT, "report.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(report) + "\n")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write("```\n" + "\n".join(report)[:60000] + "\n```\n")
    return 0 if good else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
