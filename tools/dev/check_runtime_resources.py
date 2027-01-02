#!/usr/bin/env python3
"""Fails when the runtime reads a resource that the SHIPPED runtime jar does not hold.

The shipped runtime is extracted from the bundle and runs in its own class loader; the loader jar's resources (forward tables, legacy name tables, generated
mapping tables) are invisible to it. A table the runtime reads by name must be a resource of the runtime itself (src/main/resources, or copied there by
processResources in build.gradle). A development classpath sees both, so such a defect only shows in a released jar (issue 659: the access rows).

Checks (1) every string literal "legacyconnector/....<tsv|txt|csv|json|png|properties>" in the runtime sources (shim excluded) and (2) a list of the tables whose names
are built at run time. Run after processResources (the check task does): files are looked up in build/resources/main and src/main/resources.

--before-build (quick_check.py): build/resources/main may be older than the sources, so a file also counts when processResources will bring it with a
folder it copies whole: a from(...projectDirectory.dir('X')) { into 'Y' } of build.gradle with nothing but the into. A file a task makes counts when
processResources takes that task's folder whole, from(...buildDirectory.dir('X')), and the build file of X's project declares the file in it: X.map { it.file('...') }.
Without --before-build (the gate) only what was really copied counts.
"""
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
RESOURCE_DIRS = [os.path.join(ROOT, 'build', 'resources', 'main'), os.path.join(ROOT, 'src', 'main', 'resources')]
# literal paths produced inside translated mod jars or optional by design
IGNORE = {
    'META-INF/legacyconnector/custom-stats.txt', 'META-INF/legacyconnector/map-decorations.txt', 'META-INF/legacyconnector/milk-fluid.txt',
    'META-INF/legacyconnector/legacy-mods.json', 'META-INF/legacyconnector/gap-hooks.tsv',
    'META-INF/legacyconnector/mixin-dropped.txt', 'META-INF/legacyconnector/original-files.tsv', 'META-INF/legacyconnector/provenance.json',
    'legacyconnector/native_items.png', 'META-INF/legacyconnector/loot-serializer-hooks.txt',
}
# names built at run time: SrgNames / NotchNames (1.7.10, 1.12.2, 1.6.4 .. 1.4.7), Vanilla1122, BlockBridge, Frames1192, LegacyGson
DYNAMIC = (
    ['legacyconnector/legacy/%s/notch.txt' % v for v in ('1.4.7', '1.5.2', '1.6.4')]
    + ['legacyconnector/mappings/%s/%s.csv' % (v, f) for v in ('1.4.7', '1.5.2', '1.6.4', '1.7.10', '1.12.2') for f in ('fields', 'methods')]
    + ['legacyconnector/mappings/1.7.10/fallback-fields.csv', 'legacyconnector/mappings/1.7.10/fallback-methods.csv']
    + ['legacyconnector/legacy/%s/fields.txt' % v for v in ('1.4.7', '1.5.2', '1.6.4')]
    + ['legacyconnector/forward-names/%s/%s' % (v, f) for v in ('1.4.7', '1.5.2', '1.6.4')
       for f in ('class-renames.tsv', 'member-heuristic.tsv', 'member-renames.tsv', 'member-manual.tsv')]
)
# tables read by a literal path the regex below also finds; listed so a rename of the pattern cannot silently drop them
FORCED = ['legacyconnector/legacy/1.12.2/fields.txt', 'legacyconnector/legacy/1.7.10/hierarchy.txt',
          'legacyconnector/mappings/1.19.2/srg-mojang.tsv', 'legacyconnector/mappings/1.20.1/srg-mojang.tsv',
          'legacyconnector/access-rows/1.16.5/mc-fields.tsv', 'legacyconnector/access-rows/1.16.5/mc-calls.tsv']


def exists(path):
    return any(os.path.isfile(os.path.join(d, path)) for d in RESOURCE_DIRS)


def process_resources(gradle):
    """The processResources block of a build file, without comment lines."""
    code = re.sub(r"^\s*//.*$", '', gradle, flags=re.M)
    start = re.search(r"^tasks\.named\('processResources'\)\s*\{", code, re.M)
    if not start:
        return ''
    end = re.compile(r'^\}', re.M).search(code, start.end())
    return code[start.end():end.start() if end else len(code)]


def whole_folder_copies(gradle):
    """(source folder, target folder) of the folders processResources copies without a choice of files (include, exclude, filter, rename)."""
    block = process_resources(gradle)
    copy = re.compile(r"\bfrom\(\s*(?:project\('((?::[\w\-]+)+)'\)\.)?layout\.projectDirectory\.dir\('([^']+)'\)\s*\)\s*\{\s*into\s+'([^']+)'\s*\}")
    return [((project or '').strip(':').replace(':', '/') + '/' + folder if project else folder, target) for project, folder, target in copy.findall(block)]


def generated_folders(gradle):
    """(build file of the project, folder below its build directory) of the generated folders processResources copies whole."""
    copy = re.compile(r"\bfrom\(\s*(?:project\('((?::[\w\-]+)+)'\)\.)?layout\.buildDirectory\.dir\('([^']+)'\)\s*\)(?!\s*\{)")
    return [('/'.join((project or '').strip(':').split(':') + ['build.gradle']).lstrip('/'), folder) for project, folder in copy.findall(process_resources(gradle))]


def will_be_generated(path, folders):
    for build_file, folder in folders:
        with open(os.path.join(ROOT, build_file), encoding='utf-8') as f:
            code = re.sub(r"^\s*//.*$", '', f.read(), flags=re.M)
        # <folder>.map { it.file('<path>') }, the folder written out or as the variable that holds it
        source = r"layout\.buildDirectory\.dir\('%s'\)" % re.escape(folder)
        names = [source] + [re.escape(n) + r'\b' for n in re.findall(r'\bdef (\w+) = ' + source + r'\s*$', code, re.M)]
        if re.search(r"(?:%s)\.map \{ it\.file\('%s'\) \}" % ('|'.join(names), re.escape(path)), code):
            return True
    return False


def will_be_copied(path, copies):
    return any(path.startswith(target + '/') and os.path.isfile(os.path.join(ROOT, folder, path[len(target) + 1:])) for folder, target in copies)


def main(args=()):
    copies, generated = [], []
    if '--before-build' in args:
        with open(os.path.join(ROOT, 'build.gradle'), encoding='utf-8') as f:
            gradle = f.read()
        copies, generated = whole_folder_copies(gradle), generated_folders(gradle)
    refs = {}
    pat = re.compile(r'"/?((?:legacyconnector|META-INF/legacyconnector)/[A-Za-z0-9_.\-]+(?:/[A-Za-z0-9_.\-]+)*\.(?:tsv|txt|csv|json|png|properties|index))"')
    java = os.path.join(ROOT, 'src', 'main', 'java')
    for base, dirs, files in os.walk(java):
        rel = os.path.relpath(base, java).replace('\\', '/')
        if rel == 'legacyconnector' or rel.startswith('legacyconnector/'):
            dirs[:] = []  # the shim
            continue
        for f in files:
            if not f.endswith('.java'):
                continue
            with open(os.path.join(base, f), encoding='utf-8', errors='replace') as src:
                text = src.read()
            for m in pat.finditer(text):
                refs.setdefault(m.group(1), f)
    for p in DYNAMIC + FORCED:
        refs.setdefault(p, '(table list)')
    missing = sorted((p, f) for p, f in refs.items() if p not in IGNORE and not exists(p) and not will_be_copied(p, copies)
                     and not will_be_generated(p, generated))
    if missing:
        print('The runtime reads resources that the runtime jar does not hold (copy them in build.gradle processResources):')
        for p, f in missing:
            print('  %s  (%s)' % (p, f))
        return 1
    print('check_runtime_resources: ok (%d resources)' % len(refs))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
