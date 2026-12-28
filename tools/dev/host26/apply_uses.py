#!/usr/bin/env python3
"""Applies the member tables to our source: apply_uses.py <old commit> <uses.tsv[.gz]>... [--write]
The uses were resolved by javac in the source of <old commit>; each one is found again in today's file by its line and its place among the
same names on that line. A new name with {r} is a pattern: {r} the receiver, {a} all arguments, {a1} {a2} ... single ones, in the order they
have in the source, {t} the class of a "new"; an argument the pattern leaves out is dropped. A use already changed is not found again, so running it twice is safe."""
import collections
import difflib
import os
import re
import subprocess
import sys

from edits import merged, pieces
from worklist import match, rules, uses

root = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..'))
write = '--write' in sys.argv
commit, *files = [x for x in sys.argv[1:] if not x.startswith('--')]
table = rules()
todo = collections.defaultdict(set)
skipped, done = collections.Counter(), collections.Counter()
for f, kind, at, args, hosts in uses(files):
    m = match(table, kind, hosts)
    if m and m[3][0] and m[3][1] in ('renamed', 'manual') and (kind != 'new' or '{' in m[3][0]) and m[1] != m[3][0]:
        todo[f[f.index('src/'):]].add((at[0], at[1], kind, 'new' if kind == 'new' else m[1], m[3][0], m[0]))


def old_sources(paths):
    p = subprocess.run(['git', '-C', root, 'cat-file', '--batch'], input=''.join(f'{commit}:{x}\n' for x in paths).encode(), stdout=subprocess.PIPE).stdout
    out, i = {}, 0
    for x in paths:
        e = p.index(b'\n', i)
        head = p[i:e].split()
        i = e + 1
        if head[-1] == b'missing':
            continue
        n = int(head[2])
        out[x] = p[i:i + n].decode('utf8').replace('\r\n', '\n')
        i += n + 1
    return out


token = lambda n: re.compile(r'(?<![\w$])' + re.escape(n) + r'(?![\w$])')
old = old_sources(sorted(todo))
changed = 0
for path in sorted(todo):
    p = os.path.join(root, path)
    if path not in old or not os.path.exists(p):
        skipped['file gone'] += len(todo[path])
        continue
    raw = open(p, encoding='utf8', newline='').read()
    crlf = '\r\n' in raw
    now, was = raw.replace('\r\n', '\n'), old[path]
    a, b = was.split('\n'), now.split('\n')
    if len(a) == len(b):
        lines = range(len(a))
    else:
        lines = [None] * len(a)
        for tag, i1, i2, j1, j2 in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes():
            if tag == 'equal' or tag == 'replace' and i2 - i1 == j2 - j1:
                for k in range(i2 - i1):
                    lines[i1 + k] = j1 + k
    starts_a, starts_b = [0], [0]
    for l in a:
        starts_a.append(starts_a[-1] + len(l) + 1)
    for l in b:
        starts_b.append(starts_b[-1] + len(l) + 1)
    import bisect
    edits = []
    for s, e, kind, name, new, owner in sorted(todo[path]):
        i = bisect.bisect_right(starts_a, s) - 1
        rx, col = token(name), s - starts_a[i]
        before = [m.start() for m in rx.finditer(a[i])]
        j = lines[i]
        after = [m.start() for m in rx.finditer(b[j])] if j is not None else []
        if col not in before or len(before) != len(after):
            skipped['not found again: ' + owner + '.' + name] += 1
            continue
        got = pieces(now, starts_b[j] + after[before.index(col)], name, new, kind)
        if got is None:
            skipped[f'pattern does not fit a {kind}: {owner}.{name}'] += 1
            continue
        edits.append(got)
        done[f'{owner}.{name} -> {new}'] += 1
    text, lost = merged(now, edits)
    if lost:
        skipped['edits overlap in ' + path] += lost
    if text != now:
        changed += 1
        if write:
            open(p, 'w', encoding='utf8', newline='').write(text.replace('\n', '\r\n') if crlf else text)
print(sum(done.values()), 'uses in', changed, 'files', '' if write else '(dry run)')
for k, v in done.most_common(40):
    print(f'{v:6}  {k}')
print('--- skipped', sum(skipped.values()))
for k, v in skipped.most_common(40):
    print(f'{v:6}  {k}')
