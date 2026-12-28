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


def skip_back(t, i):
    while i > 0 and t[i - 1].isspace():
        i -= 1
    return i


def close(t, i):
    depth, q = 0, None
    while i < len(t):
        c = t[i]
        if q:
            if c == '\\':
                i += 1
            elif c == q:
                q = None
        elif c in '"\'':
            q = c
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
            if not depth:
                return i + 1
        i += 1
    return -1


def receiver(t, dot):
    i = skip_back(t, dot)
    while True:
        j = i
        while j > 0 and t[j - 1] in ')]':
            depth, k = 0, j - 1
            while k >= 0:
                depth += (t[k] in ')]') - (t[k] in '([')
                if not depth:
                    break
                k -= 1
            if k < 0:
                return -1
            j = k
        while j > 0 and (t[j - 1].isalnum() or t[j - 1] in '_$'):
            j -= 1
        if j == i:
            return -1
        k = skip_back(t, j)
        if t[k - 1:k] == '.':
            i = skip_back(t, k - 1)
            continue
        return j


def arguments(t, a, b):
    """Ranges of the arguments between a and b."""
    out, depth, q, start, i = [], 0, None, a, a
    while i < b:
        c = t[i]
        if q:
            if c == '\\':
                i += 1
            elif c == q:
                q = None
        elif c in '"\'':
            q = c
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
        elif c == ',' and not depth:
            out.append((start, i))
            start = i + 1
        i += 1
    if t[start:b].strip():
        out.append((start, b))
    trim = []
    for s, e in out:
        while s < e and t[s].isspace():
            s += 1
        trim.append((s, skip_back(t, e)))
    return trim


def pieces(t, p, name, new, kind):
    """The replacements [(from, to, text)] of one use, or None when the pattern does not fit it."""
    if '{' not in new:
        return [(p, p + len(name), new)]
    if kind not in ('call', 'field', 'new'):
        return None
    end = p + len(name)
    ranges = {}
    if kind == 'new':
        o = t.find('(', end)
        end = close(t, o)
        if end < 0 or t[end:end + 40].lstrip().startswith('{'):
            return None
        s = p + 3
        while t[s].isspace():
            s += 1
        ranges['t'] = (s, o)
        list_ = arguments(t, o + 1, end - 1)
        if list_:
            ranges['a'] = (list_[0][0], list_[-1][1])
        for i, r in enumerate(list_, 1):
            ranges['a%d' % i] = r
    if kind == 'call':
        o = t.find('(', end)
        end = close(t, o)
        if end < 0:
            return None
        list_ = arguments(t, o + 1, end - 1)
        if list_:
            ranges['a'] = (list_[0][0], list_[-1][1])
        for i, r in enumerate(list_, 1):
            ranges['a%d' % i] = r
    dot = skip_back(t, p)
    if kind != 'new' and t[dot - 1:dot] == '.':
        start = receiver(t, dot - 1)
        if start < 0:
            return None
        ranges['r'] = (start, skip_back(t, dot - 1))
    else:
        start = p
        new = new.replace('{r}.', '')
        if '{r}' in new:
            ranges['r'] = None
            new = new.replace('{r}', 'this')
    out, at = [], start
    parts = re.split(r'\{(\w+)\}', new)
    for i in range(0, len(parts), 2):
        lit = parts[i]
        if i + 1 < len(parts):
            key = parts[i + 1]
            if key not in ranges:
                if key == 'a':
                    ranges[key] = (end - 1, end - 1)
                else:
                    return None
            s, e = ranges[key]
            if s < at:
                return None
            out.append((at, s, lit))
            at = e
        else:
            out.append((at, end, lit))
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
    flat = []
    for group in edits:
        lo, hi = group[0][0], group[-1][1]
        for s, e, text in group:
            if s != e or text:
                # at one place the wider edit opens first and closes last
                flat.append((s, e, -(hi - lo) if s == lo else hi - lo, text))
    flat.sort(key=lambda x: (x[0], x[1], x[2]))
    out, at = [], 0
    for s, e, w, text in flat:
        if s < at:
            skipped['edits overlap in ' + path] += 1
            continue
        out += [now[at:s], text]
        at = e
    text = ''.join(out) + now[at:]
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
