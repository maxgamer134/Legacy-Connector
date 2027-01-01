#!/usr/bin/env python3
"""Checks that a distributable jar carries every name table of tools/release/name-tables.txt, each with content.

usage: check_tables.py <jar> [<Gradle log of its build>]
       check_tables.py <jar> --released <the jar released under the same tag>   for a tag from before this list: every table the released jar carries
Names every missing table, and from the log why it is missing. Exit code: 0 all there, 1 a table is missing, 2 the jar cannot be read.
nightly.yml, release.yml and publish.yml run it before they publish; tools/dev/packaged-smoke.sh runs it too.
"""
import os
import re
import sys
import zipfile

LIST = os.path.join(os.path.dirname(os.path.abspath(__file__)), "name-tables.txt")


def tables(path=LIST):
    with open(path, encoding="utf-8") as f:
        return [line.strip() for line in f if line.strip() and not line.startswith("#")]


def missing(jar, wanted):
    with zipfile.ZipFile(jar) as z:
        sizes = {i.filename: i.file_size for i in z.infolist()}
    return [(t, "is empty" if t in sizes else "is not in the jar") for t in wanted if not sizes.get(t)]


def released(jar):
    """the tables a released jar carries, each with content"""
    with zipfile.ZipFile(jar) as z:
        return sorted(i.filename for i in z.infolist() if i.filename.startswith("legacyconnector/mappings/") and i.file_size)


def reasons(log):
    """{Minecraft version: why}, from the warnings of a build that was allowed to go on without tables (-PallowMissingTables)"""
    with open(log, encoding="utf-8", errors="replace") as f:
        text = f.read()
    return dict(re.findall(r"WARNING: the Minecraft (\S+) name table is NOT in this build \((.*?)\)(?=\n\S|\n\n|\Z)", text, re.S))


def main(argv):
    again = len(argv) == 4 and argv[2] == "--released"
    if len(argv) not in (2, 3) and not again:
        print(__doc__, file=sys.stderr)
        return 2
    wanted = tables()
    if again:
        try:
            wanted = released(argv[3])
        except (OSError, zipfile.BadZipFile) as e:
            print("%s cannot be read: %s" % (argv[3], e), file=sys.stderr)
            return 2
        if not wanted:
            print("%s carries no name table: nothing to compare with" % argv[3], file=sys.stderr)
            return 2
    try:
        lost = missing(argv[1], wanted)
    except (OSError, zipfile.BadZipFile) as e:
        print("%s cannot be read: %s" % (argv[1], e), file=sys.stderr)
        return 2
    if not lost:
        print("name tables: all %d are in %s" % (len(wanted), os.path.basename(argv[1])))
        return 0
    why = reasons(argv[2]) if len(argv) == 3 and os.path.isfile(argv[2]) else {}
    print("%d of %d name tables are missing in %s:" % (len(lost), len(wanted), os.path.basename(argv[1])), file=sys.stderr)
    for table, state in lost:
        version = table.split("/")[2]
        print("  Minecraft %s: %s %s%s" % (version, table, state, ("; " + why[version]) if version in why else ""), file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
