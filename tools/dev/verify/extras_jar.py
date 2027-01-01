#!/usr/bin/env python3
"""extras_jar.py <scenario> ...   builds the Legacy Connector Extras jar the scenarios' `extras:` headers name, against the core of this checkout, and writes
EXTRAS_JAR=<path> to $GITHUB_ENV (client.py, prepare). Does nothing for scenarios without that header. The jar stays on the runner.

  extras: <40 digit commit of maxgamer134/Legacy-Connector-Extras> [-<feature key> ...]      -key: that feature is off in the config"""
import glob
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import ci_build  # noqa: E402
import client  # noqa: E402

REPOSITORY = "https://github.com/maxgamer134/Legacy-Connector-Extras.git"


def one(pattern):
    found = [p for p in glob.glob(pattern) if "sources" not in p]
    if len(found) != 1:
        raise SystemExit("%s: %d files, not one" % (pattern, len(found)))
    return os.path.abspath(found[0])


def main(names):
    commits = set()
    for name in names:
        with open(os.path.join(HERE, "scenarios", name + ".txt"), encoding="utf-8") as f:
            extras = client.parse_scenario(name, f.read()).extras
        if extras:
            commits.add(extras[0])
    if not commits:
        return 0
    if len(commits) != 1:
        raise SystemExit("one job, one Extras commit: %s" % " ".join(sorted(commits)))
    commit, folder = commits.pop(), os.path.join(client.ROOT, "test-mods-ci", "extras-source")
    os.makedirs(folder)
    for args in (["init", "-q"], ["fetch", "-q", "--depth", "1", REPOSITORY, commit], ["checkout", "-q", "--detach", commit]):
        subprocess.run(["git"] + args, cwd=folder, check=True)
    code = ci_build.build(["apiJar", ":loader:jar"])
    if code:
        return code
    subprocess.run(["bash", "./gradlew", "--console=plain", "jar", "-PlegacyApiJar=" + one(os.path.join(client.ROOT, "build", "dist", "legacyconnector-api-*.jar")),
                    "-PlegacyLoaderJar=" + one(os.path.join(client.ROOT, "loader", "build", "libs", "legacyconnector-loader-*.jar"))], cwd=folder, check=True)
    jar = one(os.path.join(folder, "build", "libs", "legacyconnector-extras-*.jar"))
    print("Extras %s: %s" % (commit, os.path.basename(jar)), flush=True)
    with open(os.environ["GITHUB_ENV"], "a", encoding="utf-8") as f:
        f.write("EXTRAS_JAR=%s\n" % jar)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
