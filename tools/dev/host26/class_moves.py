"""Finds which host classes only moved or were renamed between two Minecraft versions, by comparing the class files.
usage: class_moves.py <out.tsv> --old a.jar[,b.jar] --new c.jar[,d.jar]
Rows: old name, new name, how (moved = same simple name and unique; members = found by its members), share of members in common."""
import argparse
import collections
import re

from classfile import load

a = argparse.ArgumentParser()
a.add_argument('out')
a.add_argument('--old', required=True)
a.add_argument('--new', required=True)
o = a.parse_args()
old, new = load(o.old.split(',')), load(o.new.split(','))
gone = {k for k in old if k not in new and not re.search(r'\$\d+$', k)}
fresh = {k for k in new if k not in old and not re.search(r'\$\d+$', k)}
simple = lambda k: k.rsplit('/', 1)[1]
by = collections.defaultdict(list)
for k in fresh:
    by[simple(k)].append(k)
TYPE = re.compile(r'L([^;]+);')


def sig(c, rename):
    me = c['name']  # a class names itself in its own signatures: the same word on both sides, whatever it is called now
    fix = lambda d: TYPE.sub(lambda m: 'LSELF;' if m.group(1) == me else 'L' + simple(rename.get(m.group(1), m.group(1))) + ';', d)
    return {(k, n, fix(d)) for k, n, d, acc in c['members'] if n not in ('<clinit>', '$VALUES', '$values', 'values', 'valueOf') and not n.startswith('lambda$')}


moves, how = {}, {}
for k in sorted(gone):
    if len(by[simple(k)]) == 1:
        moves[k] = by[simple(k)][0]
        how[k] = 'moved'
for _ in range(3):  # members mention renamed types: later rounds see more in common
    taken = set(moves.values())
    left = [k for k in fresh if k not in taken]
    index = collections.defaultdict(set)
    sigs = {}
    for k in left:
        sigs[k] = sig(new[k], {})
        for s in sigs[k]:
            index[s].add(k)
    for k in sorted(gone - moves.keys()):
        outer = k.rsplit('$', 1)[0] if '$' in k else None
        mine = sig(old[k], moves)
        if len(mine) < 3:
            continue
        votes = collections.Counter(c for s in mine if len(index[s]) < 40 for c in index[s])
        best = sorted(((v / len(mine | sigs[c]), c) for c, v in votes.items() if ('$' in c) == ('$' in k)), reverse=True)[:2]
        if best and best[0][0] >= 0.5 and (len(best) < 2 or best[0][0] > best[1][0] * 1.25):
            moves[k], how[k] = best[0][1], 'members'
    for k in gone - moves.keys():  # nested classes follow their outer class
        if '$' in k:
            outer, inner = k.split('$', 1)
            if outer in moves and moves[outer] + '$' + inner in new:
                moves[k], how[k] = moves[outer] + '$' + inner, 'moved'
with open(o.out, 'w', encoding='utf8', newline='\n') as f:
    for k in sorted(moves):
        x, y = sig(old[k], moves), sig(new[moves[k]], {})
        f.write('%s\t%s\t%s\t%.2f\n' % (k, moves[k], how[k], len(x & y) / max(1, len(x | y))))
print('gone', len(gone), 'found again', len(moves), collections.Counter(how.values()))
low = [(k, moves[k]) for k in moves if '$' not in k and how[k] == 'members']
print('by members:', [(simple(a), simple(b)) for a, b in sorted(low)][:60])
