#!/usr/bin/env python3
"""Runs the unit tests of the Python tools (tools/**/test_*.py), several at a time; part of ./gradlew check.

  python tools/dev/test_tools.py [part of a name ...]     prints one line, or the output of every file that failed (exit code 1)

A file counts as a test when it imports unittest or lies in EXTRA (test_b173_one.py is a tool that happens to be named like one).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os, pathlib, re, subprocess, sys, time
from concurrent.futures import ThreadPoolExecutor

ROOT = pathlib.Path(__file__).resolve().parents[2]
EXTRA = {"test_site_data.py"}


def is_test(p):
    return p.name in EXTRA or re.search(r"^\s*import .*\bunittest\b", p.read_text(encoding="utf-8"), re.M)


def run(p):
    started = time.time()
    try:
        r = subprocess.run([sys.executable, p.name], cwd=p.parent, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=300)
        code, out = r.returncode, r.stdout + r.stderr
    except subprocess.TimeoutExpired:
        code, out = 1, "still running after 300 s"
    ran = re.search(r"^Ran (\d+) test", out, re.M)
    return p, code, out, int(ran.group(1)) if ran else 1, time.time() - started


def main():
    files = sorted(p for p in (ROOT / "tools").rglob("test_*.py") if is_test(p) and (not sys.argv[1:] or any(a in p.name for a in sys.argv[1:])))
    started = time.time()
    with ThreadPoolExecutor(min(8, os.cpu_count() or 2)) as pool:
        results = list(pool.map(run, files))
    failed = [r for r in results if r[1]]
    for p, _, out, _, _ in failed: print(f"--- {p.relative_to(ROOT).as_posix()}\n" + "\n".join(out.splitlines()[-40:]))
    slow = max(results, key=lambda r: r[4], default=None)
    print(f"test_tools: {len(failed)} of {len(files)} files failed, {sum(r[3] for r in results)} tests, {time.time() - started:.0f} s" + (f" (slowest {slow[0].name}, {slow[4]:.0f} s)" if slow else ""))
    return 1 if failed or not files else 0


if __name__ == "__main__": sys.exit(main())
