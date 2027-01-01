#!/usr/bin/env python3
"""Audit a folder of Minecraft 1.1 or 1.0.0 mod archives the way tools/compat/scan_125.py audits 1.2.5 ones (ModLoader `mod_*` mods vs jar mods that
replace game classes, API distributions, client/server side).

    python -I tools/compat/scan_early.py <archive-dir> --mc 1.1|1.0.0 [--json out.json] [--md out.md]

Reuses scan_125's class parser and unit analysis; only the name tables differ: the target version's table is
`loader/src/main/resources/legacyconnector/detect/notch-<mc>.txt.gz` (tools/gen_notch_early.py), and the "other version" column compares against 1.2.5's table
(a mod of the neighbouring version fits that one better). In the output `share125` is the share of the obfuscated member references that resolve in the TARGET
version, `share147` the share that resolves in 1.2.5.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]
import argparse, collections, gzip, importlib.util, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("scan_125", os.path.join(HERE, "scan_125.py"))
S = importlib.util.module_from_spec(spec)
spec.loader.exec_module(S)


class EarlyTables(S.Tables):
    def __init__(self, mc):
        self.classes = {'c': set(), 's': set()}
        self.members = {'c': set(), 's': set()}
        self.loose = {'c': set(), 's': set()}
        self._load(os.path.join(S.RES, 'detect', 'notch-%s.txt.gz' % mc), self.classes, self.members, self.loose)
        c2, m2, l2 = {'c': set(), 's': set()}, {'c': set(), 's': set()}, {'c': set(), 's': set()}
        self._load(os.path.join(S.RES, 'detect', 'notch-1.2.5.txt.gz'), c2, m2, l2)
        # "m147" slot = the neighbour (1.2.5) fit: a jar for 1.2.x resolves better there
        self.m147 = set(k for sd in ('c', 's') for k in m2[sd])
        self.vanilla_names = self.classes['c'] | self.classes['s']

    @staticmethod
    def _load(path, classes, members, loose):
        for line in gzip.open(path, 'rt', encoding='utf-8'):
            p = line.rstrip('\n').split('\t')
            if p[1] == 'C': classes[p[0]].add(p[2])
            elif len(p) >= 5:
                members[p[0]].add('%s.%s %s' % (p[2], p[3], p[4]))
                loose[p[0]].add('%s %s' % (p[3], p[4]))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('folder'); ap.add_argument('--mc', required=True, choices=['1.1', '1.0.0'])
    ap.add_argument('--json'); ap.add_argument('--md')
    a = ap.parse_args()
    tables = EarlyTables(a.mc)
    units, errors = [], []
    files = sorted(f for f in os.listdir(a.folder) if os.path.isfile(os.path.join(a.folder, f)))
    for f in files:
        if f.lower().endswith(('.zip', '.jar')):
            with open(os.path.join(a.folder, f), 'rb') as fh: S.collect(fh.read(), f, units, errors)
    rows = [S.analyze(tables, u) for u in units]
    s = S.summary(files, rows, errors)
    s['detected_as_target'] = s.pop('detected_as_1.2.5')
    if a.json:
        json.dump({'summary': s, 'units': rows, 'errors': errors}, open(a.json, 'w', encoding='utf-8'), indent=1)
    if a.md:
        open(a.md, 'w', encoding='utf-8', newline='\n').write(S.markdown(files, rows, errors).replace('1.2.5', a.mc))
    print(json.dumps(s, indent=1))


if __name__ == '__main__':
    main()
