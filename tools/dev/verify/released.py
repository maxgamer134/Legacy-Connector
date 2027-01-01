#!/usr/bin/env python3
"""released.py: puts the classes and files of the public jar of release 0.6.3 in the place of the ones this checkout compiled, so that the client
started next plays the release itself. Called by quick-shots.sh right before java starts (after the last Gradle call, which would undo it).
Says how many files were other ones, and ends with an error when the jar is not the released one or a part of the layer was not found."""
import hashlib
import io
import os
import shutil
import sys
import urllib.request
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
URL = "https://github.com/KyleBeep/Legacy-Connector/releases/download/v0.6.3/legacyconnector-0.6.3.jar"
SHA256 = "3d3969c7594f55b76dfdffd63605ee7d974845176fb3374ac4bc92b26e424ee6"
RUNTIME = "META-INF/legacyconnector/runtime/"


def say(line):
    """Also into a file that goes up with the worlds of the run."""
    print(line)
    os.makedirs(os.path.join(ROOT, "build", "ci-worlds"), exist_ok=True)
    with open(os.path.join(ROOT, "build", "ci-worlds", "released.txt"), "a", encoding="utf-8") as f:
        f.write(line + "\n")


def folder(files, classes, resources, what):
    """Every released class is written; of the other files those the folder has (the rest is the jar's own packing)."""
    other = []
    for name, data in files.items():
        place = os.path.join(classes if name.endswith(".class") else resources, *name.split("/"))
        there = open(place, "rb").read() if os.path.isfile(place) else None
        if there == data or there is None and not name.endswith(".class"):
            continue
        other.append(name + ("" if there is not None else " (new)"))
        os.makedirs(os.path.dirname(place), exist_ok=True)
        with open(place, "wb") as f:
            f.write(data)
    more = []
    for at, _, names in os.walk(classes):
        for n in names:
            name = os.path.relpath(os.path.join(at, n), classes).replace(os.sep, "/")
            if n.endswith(".class") and name not in files:
                more.append(name)
    say("released: %s: %d files of the release, %d were other ones %s, %d classes of the checkout are not in the release (left alone) %s" % (what, len(files), len(other), other[:20], len(more), more[:20]))


def packed(files, path):
    """The same for the loader's own jar."""
    out, other = io.BytesIO(), []
    with zipfile.ZipFile(path) as old, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as new:
        for entry in old.infolist():
            data = old.read(entry)
            if entry.filename in files and entry.filename != "META-INF/MANIFEST.MF" and files[entry.filename] != data:
                other.append(entry.filename)
                data = files[entry.filename]
            new.writestr(entry, data)
    with open(path, "wb") as f:
        f.write(out.getvalue())
    say("released: %s: %d were other ones %s" % (os.path.basename(path), len(other), other[:20]))


def main():
    jar = os.path.join(ROOT, "build", "released.jar")
    if not os.path.isfile(jar):
        with urllib.request.urlopen(urllib.request.Request(URL, headers={"User-Agent": "mod-suite-fetch/1.0"}), timeout=300) as r, open(jar + ".part", "wb") as f:
            shutil.copyfileobj(r, f)
        os.replace(jar + ".part", jar)
    with open(jar, "rb") as f:
        if hashlib.sha256(f.read()).hexdigest() != SHA256:
            sys.exit("released: this is not the released jar")
    runtime, loader = {}, {}
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if name.endswith("/") or name == "META-INF/MANIFEST.MF":
                continue
            if name.startswith(RUNTIME):
                if name != RUNTIME + "META-INF/MANIFEST.MF":
                    runtime[name[len(RUNTIME):]] = z.read(name)
            elif not name.startswith("META-INF/legacyconnector/"):
                loader[name] = z.read(name)
    build = os.path.join(ROOT, "build")
    places = [(runtime, os.path.join(build, "classes", "java", "widened"), os.path.join(build, "resources", "main"), "runtime"),
              (loader, os.path.join(ROOT, "loader", "build", "classes", "java", "main"), os.path.join(ROOT, "loader", "build", "resources", "main"), "loader")]
    for files, classes, resources, what in places:
        if not os.path.isdir(classes) or not any(n.endswith(".class") for n in files):
            sys.exit("released: no %s found" % what)
        folder(files, classes, resources, what)
    libs = os.path.join(ROOT, "loader", "build", "libs")
    for n in sorted(os.listdir(libs)) if os.path.isdir(libs) else []:
        if n.endswith(".jar") and "sources" not in n:
            packed(loader, os.path.join(libs, n))


if __name__ == "__main__":
    main()
