#!/usr/bin/env python3
"""What the host port still has to change: worklist.py <uses.tsv[.gz]>... [--top N] [--class part] [--files]
Joins the uses javac resolved against the old host (uses/HostUses.java) with member-moves.tsv."""
import argparse
import collections
import difflib
import gzip
import os
import re

here = os.path.dirname(os.path.abspath(__file__))


def read(name):
    p = os.path.join(here, name)
    return [l.rstrip('\n').split('\t') for l in open(p, encoding='utf8') if not l.startswith('#')] if os.path.exists(p) else []


def classes():
    out = {}
    for f in ('class-moves.tsv', 'class-moves-manual.tsv'):
        for r in read(f):
            if len(r) > 1:
                out[r[0]] = None if r[1] == '-' else r[1]
    return out


CLASSES = classes()
renamed = lambda c: CLASSES.get(c) or c
fix = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + renamed(m[1]) + ';', d)


def rules():
    """(kind, class, name) -> {descriptor or '': (new name or pattern, how, new descriptor)}; the manual table wins."""
    out = collections.defaultdict(dict)
    for r in read('member-moves.tsv'):
        if r[0] == 'f' and r[7] != 'signature' and r[4] and r[2] != 'CODEC' and difflib.SequenceMatcher(None, r[2].lower(), r[4].lower()).ratio() < 0.6:
            r[4], r[7] = '', 'gone'  # a field has no code to compare: a pair by type alone says nothing when the names differ too
        out[r[0], r[1], r[2]][r[3]] = (r[4], r[7], r[5])
    for r in read('member-moves-manual.tsv'):
        if len(r) >= 4:
            key = r[0], r[1], r[2]
            if len(r) > 4 and r[4]:
                out[key][r[4]] = (r[3], 'manual', '')
            elif r[3] == '-':
                out[key] = {d: ('', 'gone', '') for d in out[key]} or {'': ('', 'gone', '')}
            else:
                out[key] = {'': (r[3], 'manual', '')}
    return out


def uses(files):
    for f in files:
        with (gzip.open if f.endswith('.gz') else open)(f, 'rt', encoding='utf8') as h:
            for l in h:
                r = l.rstrip('\n').split('\t')
                hosts = [r[i:i + 3] for i in range(7, len(r), 3)]
                yield r[0], r[1], [int(x) for x in r[2:6]], r[6], hosts


def match(table, kind, hosts):
    """The first host member of a use that changed: (class, name, descriptor, rule), or None when none did."""
    k = 'f' if kind == 'field' else 'm'
    for c, n, d in hosts:
        if c in CLASSES and CLASSES[c] is None:
            return c, n, d, ('', 'class gone', '')
        rows = table.get((k, renamed(c), n))
        if rows:
            rule = rows.get(fix(d)) or rows.get('')
            if rule:
                return renamed(c), n, fix(d), rule
    return None


if __name__ == '__main__':
    a = argparse.ArgumentParser()
    a.add_argument('files', nargs='+')
    a.add_argument('--top', type=int, default=60)
    a.add_argument('--part', default='')
    a.add_argument('--how', default='')
    a.add_argument('--where', action='store_true')
    o = a.parse_args()
    table, count, how, where = rules(), collections.Counter(), collections.Counter(), collections.defaultdict(collections.Counter)
    total = 0
    for f, kind, at, args, hosts in uses(o.files):
        total += 1
        m = match(table, kind, hosts)
        if m:
            how[m[3][1]] += 1
            if o.part in m[0] and o.how in m[3][1]:
                key = m[0], m[1], m[2], m[3]
                count[key] += 1
                where[key][kind + ' ' + '/'.join(f.split('/')[-4:])] += 1
    print(total, 'uses;', dict(how))
    s = lambda t: t.replace('net/minecraft/', '').replace('java/lang/', '').replace('java/util/', '')
    for (c, n, d, (new, h, nd)), k in count.most_common(o.top):
        print(f'{k:5} {h:10} {s(c)}.{n}{s(d)} -> {new}{s(nd)}'[:330])
        if o.where:
            for w, x in where[c, n, d, (new, h, nd)].most_common(4):
                print('        ', x, w)
