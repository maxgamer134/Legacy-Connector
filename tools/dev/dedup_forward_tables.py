#!/usr/bin/env python3
"""Remove rows of the in-place forward tables that a later stage of every chain repeats.

The in-place chain runs a suffix of 1.14.4 -> 1.15.2 -> 1.16.5 -> 1.17.1 -> 1.18.2 -> 1.19.2 -> 1.20.1 (ForwardStage.chainFrom), and every chain that holds a stage holds
every later one. Mc1201Tables.loadChain merges calls and fields with the EARLIEST stage winning a key, and appends every stage's bridges. So:

* a call or field row is redundant when the NEXT stage that has the same key has the same row: the merged table of every chain is unchanged without it;
* a bridge row is redundant when a later stage has the same row: every chain that loads it loads the later copy too.

Put a row in the newest stage whose source still has the shape: it then applies to that source and every older one.

--check lists the redundant rows and exits 1 if there are any; --apply removes them (with a comment block whose rows all go).
Only mc-calls.tsv, mc-fields.tsv and mc-bridges.tsv are handled; lib-*.tsv rows are never removed but count as the stage's rows.
"""
import argparse
import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'loader', 'src', 'main', 'resources', 'legacyconnector', 'forward')
STAGES = ['1.14.4', '1.15.2', 'fabric-1.16.5', '1.16.1', '1.16.5', '1.17.1', 'fabric-1.18.2', '1.18.2', 'fabric-1.19.2', '1.19.2', 'fabric-1.20.1', '1.20.1']  # the order of ForwardStage.ALL
PACKAGE = {'1.14.4': 'v1_14_4', '1.15.2': 'v1_15_2', '1.16.1': 'v1_16_1', '1.16.5': 'v1_16_5', '1.17.1': 'v1_17_1', '1.18.2': 'v1_18_2', '1.19.2': 'v1_19_2', '1.20.1': 'v1_20_1'}

# side entries (no stage leads into them): only their own jars pass them, so they make no earlier row redundant
SIDE = {'1.16.1'}


def helper_package(stage):
    if stage.startswith('fabric-'):
        return 'org/kylebeep/legacyconnector/fabric/v' + stage[7:].replace('.', '_') + '/'
    return 'org/kylebeep/legacyconnector/' + PACKAGE[stage] + '/migrate/'


def fabric_only(earlier, later):
    """Whether jars exist that pass the earlier stage and not the later one, because that is Fabric's."""
    return later.startswith('fabric-') and not earlier.startswith('fabric-')


def norm(kind, stage, f):
    """The parsed row as Mc1201Tables.load sees it (None: not a row of that table)."""
    if kind == 'calls':
        if len(f) < 5:
            return None
        helper = f[3] if '/' in f[3] or f[3].startswith('=') else helper_package(stage) + f[3]
        hdesc = f[5] if len(f) > 5 and f[5] != '-' else None
        return ('calls', f[0] + '.' + f[1] + f[2], (f[0], f[1], f[2], helper, f[4], hdesc))
    if kind == 'fields':
        if len(f) < 6:
            return None
        return ('fields', f[0] + '.' + f[1] + ':' + f[2], tuple(f[:6]))
    if kind == 'bridges':
        if len(f) < 8:
            return None
        return ('bridges', None, tuple(f[:8]))
    return None


FILES = {'calls': 'mc-calls.tsv', 'fields': 'mc-fields.tsv', 'bridges': 'mc-bridges.tsv'}


def read(stage, file):
    p = os.path.join(ROOT, stage, file)
    if not os.path.exists(p):
        return []
    with open(p, encoding='utf-8') as fh:
        return fh.read().split('\n')


def rows_of(stage, kind):
    """(file, line index, parsed) of the stage's rows, mc file then lib file, in load order."""
    out = []
    for file in (FILES[kind], 'lib-' + FILES[kind][3:]):
        for i, l in enumerate(read(stage, file)):
            if not l.strip() or l.startswith('#'):
                continue
            n = norm(kind, stage, l.strip().split('\t'))
            if n:
                out.append((file, i, n))
    return out


def redundant():
    """{(stage, file): set(line index)} of the rows to remove."""
    drop = {}
    for kind in ('calls', 'fields'):
        per = {}
        for s in STAGES:
            occ = {}
            for file, i, n in rows_of(s, kind):
                occ.setdefault(n[1], []).append((file, i, n[2]))
            per[s] = occ
        for si, s in enumerate(STAGES):
            for key, occ in per[s].items():
                if len(occ) != 1 or occ[0][0].startswith('lib-'):
                    continue
                # a Forge jar passes no Fabric stage: the same row there makes none of a Forge stage redundant, another row there has to stay beaten
                nxt = next((per[t][key] for t in STAGES[si + 1:] if t not in SIDE and key in per[t]
                            and not (fabric_only(s, t) and per[t][key][-1][2] == occ[0][2])), None)
                if nxt is None:
                    continue
                if nxt[-1][2] == occ[0][2]:   # the later stage's effective row (last one wins inside a stage)
                    drop.setdefault((s, occ[0][0]), set()).add(occ[0][1])
    later = {}
    for si in range(len(STAGES) - 1, -1, -1):
        s = STAGES[si]
        here = rows_of(s, 'bridges')
        for file, i, n in here:
            if any(not fabric_only(s, t) for t in later.get(n[2], ())) and not file.startswith('lib-'):
                drop.setdefault((s, file), set()).add(i)
        for file, i, n in here:
            if s not in SIDE:
                later.setdefault(n[2], set()).add(s)
    return drop


def apply(drop):
    for (stage, file), idx in sorted(drop.items()):
        lines = read(stage, file)
        out = []
        i = 0
        while i < len(lines):
            # a block: comment lines, then row lines up to a blank line or the next comment
            j = i
            while j < len(lines) and lines[j].startswith('#'):
                j += 1
            k = j
            while k < len(lines) and lines[k].strip() and not lines[k].startswith('#'):
                k += 1
            rows = list(range(j, k))
            kept = [r for r in rows if r not in idx]
            if rows and not kept:
                pass                                  # the whole block goes, with its comment
            else:
                out.extend(lines[i:j])
                out.extend(lines[r] for r in kept)
            if k == i:                                # a blank line
                out.append(lines[i])
                k = i + 1
            i = k
        with open(os.path.join(ROOT, stage, file), 'w', encoding='utf-8', newline='\n') as fh:
            fh.write('\n'.join(out))


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    drop = redundant()
    total = 0
    for (stage, file), idx in sorted(drop.items()):
        print(f'{stage}/{file}: {len(idx)} redundant')
        total += len(idx)
    print(f'{total} redundant rows')
    if a.apply:
        apply(drop)
    elif total:
        sys.exit(1)


if __name__ == '__main__':
    main()
