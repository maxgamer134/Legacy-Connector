#!/usr/bin/env python3
"""ci_build.py <gradle task> [option ...]: the Gradle build of a workflow, before any game starts (suites.yml, client-scenario.yml).

A repository that turns the runner away (429, 5xx) or does not answer is asked again after a pause, at most TRIES times. Every other failure
(a compile error, a missing artifact, a failed task or test) stands at once. Only the build goes through here, never a suite or a scenario."""
import os
import re
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
PAUSES = (60, 180, 300)
TRIES = len(PAUSES) + 1
# Gradle's words for a download that failed on the way, and the wrapper's (java.net) for Gradle itself
AWAY = re.compile(r"(?:Received status code|Server returned HTTP response code:) (?:429|5\d\d)\b"
                  r"|(?:Could not (?:GET|HEAD) '|java\.net\.|javax\.net\.ssl\.)[^\n]*(?:\n[^\n]*){0,3}?"
                  r"(?:[Tt]imed out|Connection (?:reset|refused)|UnknownHostException|terminated the handshake)")
# a build that got as far as compiling or testing and failed there is a real failure, whatever else it printed
REAL = re.compile(r"Compilation failed|There were failing tests|Compilation error")


def turned_away(output):
    return bool(AWAY.search(output)) and not REAL.search(output)


def gradle(args):
    """(exit code, output) of one Gradle run; the output is shown while it runs."""
    p = subprocess.Popen(["./gradlew", *args, "--console=plain"], cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                         text=True, encoding="utf-8", errors="replace")
    lines = []
    for line in p.stdout:
        print(line, end="", flush=True)
        lines.append(line)
    return p.wait(), "".join(lines)


def build(args, run=gradle, sleep=time.sleep):
    for n in range(1, TRIES + 1):
        code, output = run(args)
        if code == 0 or n == TRIES or not turned_away(output):
            return code
        print("ci_build: a repository did not deliver (try %d of %d); again in %d s" % (n, TRIES, PAUSES[n - 1]), flush=True)
        sleep(PAUSES[n - 1])


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    sys.exit(build(sys.argv[1:]))
