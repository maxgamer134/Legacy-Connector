#!/usr/bin/env python3
"""Finds which members of host classes were only renamed (or got another signature) between two Minecraft versions, by comparing their code.
usage: member_moves.py <out.tsv> --old a.jar[,b.jar] --new c.jar[,d.jar]   (reads class-moves.tsv and class-moves-manual.tsv beside it)
Rows: kind (m/f), new class, old name, old signature (in new class names), new name, new signature, share of the code in common, how:
renamed (same signature, other name), signature (same name, other signature), both; gone = nothing alike left in that class."""
import argparse
import collections
import os
import re
import struct
import zipfile

from classfile import HOST

here = os.path.dirname(os.path.abspath(__file__))
a = argparse.ArgumentParser()
a.add_argument('out')
a.add_argument('--old', required=True)
a.add_argument('--new', required=True)
o = a.parse_args()

SIZE = {}
for op in range(256):
    SIZE[op] = 1
for op in [16, 18, 188, 169] + list(range(21, 26)) + list(range(54, 59)):
    SIZE[op] = 2
for op in [17, 19, 20, 132, 187, 189, 192, 193, 198, 199] + list(range(153, 169)) + list(range(178, 185)):
    SIZE[op] = 3
SIZE[185] = SIZE[186] = SIZE[200] = SIZE[201] = 5
SIZE[197] = 4


def parse(b):
    n = struct.unpack('>H', b[8:10])[0]
    p, cp, i = 10, [None] * n, 1
    while i < n:
        t = b[p]
        if t == 1:
            size = struct.unpack('>H', b[p + 1:p + 3])[0]
            cp[i] = b[p + 3:p + 3 + size].decode('utf8', 'replace')
            p += 3 + size
        elif t in (7, 8, 16, 19, 20):
            cp[i] = (t, struct.unpack('>H', b[p + 1:p + 3])[0])
            p += 3
        elif t in (5, 6):
            cp[i] = (t, b[p + 1:p + 9])
            p += 9
            i += 1
        elif t == 15:
            cp[i] = (t, 0)
            p += 4
        elif t in (3, 4):
            cp[i] = (t, b[p + 1:p + 5])
            p += 5
        else:
            cp[i] = (t,) + struct.unpack('>HH', b[p + 1:p + 5])
            p += 5
        i += 1

    def word(k):
        c = cp[k]
        if c is None or isinstance(c, str):
            return str(c)
        if c[0] in (7, 8, 16):
            return cp[c[1]].rsplit('/', 1)[-1]
        if c[0] in (9, 10, 11):
            return cp[cp[c[2]][1]]
        if c[0] in (17, 18):
            return 'dyn:' + cp[cp[c[2]][1]]
        return repr(c[1])

    access, this, sup, count = struct.unpack('>HHHH', b[p:p + 8])
    p0 = p + 8
    p += 8 + 2 * count
    members = []
    for kind in 'fm':
        k = struct.unpack('>H', b[p:p + 2])[0]
        p += 2
        for _ in range(k):
            acc, nm, ds, at = struct.unpack('>HHHH', b[p:p + 8])
            p += 8
            body = collections.Counter()
            for _ in range(at):
                an, size = struct.unpack('>HI', b[p:p + 6])
                if cp[an] == 'Code':
                    start = p + 14
                    length = struct.unpack('>I', b[p + 10:p + 14])[0]
                    q = start
                    while q < start + length:
                        op = b[q]
                        if op == 170 or op == 171:
                            body['switch'] += 1
                            r = q + 1
                            r += (4 - (r - start) % 4) % 4
                            if op == 170:
                                lo, hi = struct.unpack('>ii', b[r + 4:r + 12])
                                q = r + 12 + 4 * (hi - lo + 1)
                            else:
                                q = r + 8 + 8 * struct.unpack('>i', b[r + 4:r + 8])[0]
                            continue
                        if op == 196:
                            q += 6 if b[q + 1] == 132 else 4
                            continue
                        if op == 18:
                            body['c:' + word(b[q + 1])] += 1
                        elif op in (19, 20, 187, 189, 192, 193) or 178 <= op <= 186:
                            body['c:' + word(struct.unpack('>H', b[q + 1:q + 3])[0])] += 1
                        elif not (21 <= op <= 78 or op in (0, 87, 89, 167)):
                            body[op] += 1
                        q += SIZE[op]
                elif cp[an] == 'ConstantValue':
                    body['v:' + word(struct.unpack('>H', b[p + 6:p + 8])[0])] += 1
                p += 6 + size
            if not acc & 0x1000:
                members.append((kind, cp[nm], cp[ds], acc, body))
    faces = [cp[cp[x][1]] for x in struct.unpack('>%dH' % count, b[p0:p0 + 2 * count])]
    return cp[cp[this][1]], ([cp[cp[sup][1]]] if sup else []) + faces, members


def load(jars):
    out = {}
    for jar in jars.split(','):
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if n.endswith('.class') and n.startswith(HOST) and not re.search(r'\$\d+\.class$', n):
                    name, sup, members = parse(z.read(n))
                    out[name] = (sup, members)
    return out


rename = {}
for f in ('class-moves.tsv', 'class-moves-manual.tsv'):
    for line in open(os.path.join(here, f), encoding='utf8'):
        r = line.rstrip('\n').split('\t')
        if len(r) > 1 and not line.startswith('#'):
            rename.pop(r[0], None)
            if r[1] != '-':
                rename[r[0]] = r[1]
old, new = load(o.old), load(o.new)
fix = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + rename.get(m[1], m[1]) + ';', d)


def inherited(name):
    todo, done, seen = [name], set(), set()
    while todo:
        n = todo.pop()
        if n in new and n not in done:
            done.add(n)
            seen |= {(k, m, d) for k, m, d, acc, body in new[n][1]}
            todo += new[n][0]
    return seen


def alike(x, y):
    both, all_ = sum((x & y).values()), sum((x | y).values())
    return both / all_ if all_ else 0.0


rows, tally = [], collections.Counter()
for cls, (sup, members) in sorted(old.items()):
    now = rename.get(cls, cls)
    if now not in new:
        continue
    have = inherited(now)
    before = {(k, n, fix(d)) for k, n, d, acc, body in members}
    gone = [(k, n, fix(d), acc, body) for k, n, d, acc, body in members if (k, n, fix(d)) not in have and not n.startswith(('lambda$', '$', '<cl'))]
    fresh = [m for m in new[now][1] if (m[0], m[1], m[2]) not in before and not m[1].startswith(('lambda$', '$', '<cl'))]
    pairs = []
    for i, g in enumerate(gone):
        for j, f in enumerate(fresh):
            if g[0] != f[0] or (g[1] == '<init>') != (f[1] == '<init>'):
                continue
            share = alike(g[4], f[4])
            same_name, same_sig = g[1] == f[1], g[2] == f[2]
            if g[0] == 'f' and not same_name:
                only = same_sig and sum(x[0] == 'f' and x[2] == g[2] for x in gone) == 1 and sum(x[0] == 'f' and x[2] == g[2] for x in fresh) == 1
                if not only:
                    continue
                share = 0.5
            if not (same_name or same_sig and (share >= 0.5 or not g[4] and not f[4]) or share >= 0.7 and sum(g[4].values()) >= 6):
                continue
            pairs.append((share + same_name * 0.6 + same_sig * 0.4, share, i, j))
    ga, fr = set(), set()
    for score, share, i, j in sorted(pairs, reverse=True):
        if i in ga or j in fr:
            continue
        ga.add(i)
        fr.add(j)
        g, f = gone[i], fresh[j]
        how = 'signature' if g[1] == f[1] else 'renamed' if g[2] == f[2] else 'both'
        rows.append((g[0], now, g[1], g[2], f[1], f[2], f'{share:.2f}', how))
        tally[g[0] + ' ' + how] += 1
    for i, g in enumerate(gone):
        if i not in ga and not g[3] & 2:
            rows.append((g[0], now, g[1], g[2], '', '', '', 'gone'))
            tally[g[0] + ' gone'] += 1
with open(o.out, 'w', encoding='utf8', newline='\n') as f:
    f.write('# kind, class, old name, old signature, new name, new signature, share, how (generated: member_moves.py)\n')
    for r in rows:
        f.write('\t'.join(r) + '\n')
print(dict(tally))
