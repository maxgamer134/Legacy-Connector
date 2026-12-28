#!/usr/bin/env python3
"""Applies member-moves.tsv where javac says a name is missing: apply_members.py <errors.log> [--write]
Every change is tied to one error (file, line, name) and to the class javac names as the owner, so a stand-in's own method of the same
name is never touched. member-moves-manual.tsv (kind, class, old name, new name) wins over the generated table; "-" = leave alone, and a
new name with {r} is a pattern: {r} the receiver, {a} the arguments, {a1} {a2} ... one argument each."""
import collections
import difflib
import os
import re
import sys

here = os.path.dirname(os.path.abspath(__file__))
root = os.path.abspath(os.path.join(here, '..', '..', '..'))
write = '--write' in sys.argv
text = open(sys.argv[1], encoding='utf8', errors='replace').read()

dotted = lambda c: re.sub(r'[/$]', '.', c)
table = collections.defaultdict(dict)  # kind+old name -> {owner: new name}
for line in open(os.path.join(here, 'member-moves.tsv'), encoding='utf8'):
    r = line.rstrip('\n').split('\t')
    if len(r) < 8 or r[7] != 'renamed' or r[0] == 'm' and r[2] == '<init>':
        continue
    if r[0] == 'f' and difflib.SequenceMatcher(None, r[2].lower().replace('_', ''), r[4].lower().replace('_', '')).ratio() < 0.6 and r[2] != 'CODEC':
        continue  # fields are paired by type alone: only names that belong together count
    table[r[0] + r[2]].setdefault(dotted(r[1]), set()).add(r[4])
manual = os.path.join(here, 'member-moves-manual.tsv')
if os.path.exists(manual):
    for line in open(manual, encoding='utf8'):
        r = line.rstrip('\n').split('\t')
        if len(r) >= 4 and not line.startswith('#'):
            table[r[0] + r[2]][dotted(r[1])] = set() if r[3] == '-' else {r[3]}

supers = {}
from classfile import load  # noqa: E402
jars = os.environ.get('HOST_JARS', '')
if jars:
    for name, c in load(jars.split(';')).items():
        supers[dotted(name)] = [dotted(x) for x in [c['sup']] + c['interfaces'] if x]
by_simple = collections.defaultdict(list)
for n in supers:
    p = n.split('.')
    k = next((i for i, x in enumerate(p) if x[:1].isupper()), len(p) - 1)
    by_simple['.'.join(p[k:])].append(n)
    by_simple[p[-1]].append(n)


def ancestors(name):
    todo, seen = [name], []
    while todo:
        n = todo.pop(0)
        if n not in seen:
            seen.append(n)
            todo += supers.get(n, [])
    return seen


def source_supers(path):
    s = open(os.path.join(root, path), encoding='utf8').read()
    out = []
    for m in re.finditer(r'\b(?:extends|implements)\s+([\w.,\s<>?]+?)\s*(?:\{|implements\b)', s):
        for t in re.sub(r'<[^{]*>', '', m[1]).split(','):
            t = t.strip()
            if not t:
                continue
            imp = re.search(r'^import ([\w.]+\.' + re.escape(t.split('.')[0]) + r');', s, re.M)
            full = (imp[1] + t[len(t.split('.')[0]):]) if imp else t
            out += [full] if full in supers else by_simple.get(t, [])[:1]
    return out


def lookup(kind, name, owner, path):
    rows = table.get(kind + name)
    if not rows:
        return None
    owner = re.sub(r'<.*', '', owner)
    full = [owner] if owner in supers else by_simple.get(owner, [])
    for start in full or source_supers(path):
        for up in ancestors(start):
            if up in rows:
                return next(iter(rows[up])) if len(rows[up]) == 1 else None
    return None


edits, tally, missed = collections.defaultdict(list), collections.Counter(), collections.Counter()
pattern = re.compile(r'^(?:\S*?/)?((?:src|loader)/\S+?\.java):(\d+): error: cannot find symbol\n(.*)\n( *)\^\n  symbol: +(method|variable) (\w+).*\n(?:  location: (.*)\n)?', re.M)
for m in pattern.finditer(text):
    path, line, src, caret, kind, name, where = m[1], int(m[2]), m[3], len(m[4]), m[5], m[6], m[7] or ''
    owner = re.sub(r'^(?:variable \S+ of type|class|interface|enum|record|package|@interface) ', '', where)
    new = lookup(kind[0] if kind == 'method' else 'f', name, owner, path)
    if new and new != name:
        edits[path].append((line, name, new, src))
        tally[(kind, owner, name, new)] += 1
    else:
        missed[(kind, owner, name)] += 1


def close(t, i):
    """Index after the bracket that closes the one at i (strings and chars skipped), or -1 when it is not on this line."""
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
    """Start of the expression that ends before the dot: names, calls and indexes, right to left."""
    i = dot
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
        if t[j - 1:j] == '.' and j > 0:
            i = j - 1
            continue
        return j


def arguments(t):
    out, depth, q, start, i = [], 0, None, 0, 0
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
        elif c == ',' and not depth:
            out.append(t[start:i].strip())
            start = i + 1
        i += 1
    return out + ([t[start:].strip()] if t.strip() else [])


def pattern_edit(t, name, new, method):
    """Rewrites the calls of name on this line by the pattern; None when one does not fit on the line."""
    at, count = 0, 0
    while True:
        m = re.compile(r'(?<![\w"$])' + re.escape(name) + (r'\s*\(' if method else r'\b(?!\s*\()')).search(t, at)
        if not m:
            return t, count
        end = close(t, m.end() - 1) if method else m.end()
        if end < 0:
            return t, count
        inner = t[m.end():end - 1] if method else ''
        if t[m.start() - 1:m.start()] == '.':
            start = receiver(t, m.start() - 1)
            if start < 0:
                return t, count
            r = t[start:m.start() - 1]
        else:
            start, r = m.start(), 'this'
        out = new.replace('{r}', r).replace('{a}', inner)
        for i, a_ in enumerate(arguments(inner), 1):
            out = out.replace('{a%d}' % i, a_)
        out = out.replace('this.', '') if r == 'this' else out
        t = t[:start] + out + t[end:]
        at, count = start + len(out), count + 1


for m in re.finditer(r'^(?:\S*?/)?((?:src|loader)/\S+?\.java):(\d+): error: (\w+)(?:\([^)]*\))? has (?:private|protected) access in (\S+)\n(.*)\n', text, re.M):
    kind = 'm' if '(' in m[0].split('error:')[1].split(' has ')[0] else 'f'
    new = lookup(kind, m[3], m[4], m[1])
    if new and new != m[3]:
        edits[m[1]].append((int(m[2]), m[3], new, m[5]))
        tally[(kind, m[4], m[3], new)] += 1
    else:
        missed[('private ' + kind, m[4], m[3])] += 1
done = 0
for path, list_ in edits.items():
    p = os.path.join(root, path)
    lines = open(p, encoding='utf8', newline='').read().split('\n')
    for line, name, new, src in set(list_):
        # the name's line: javac points at the dot, the name may stand on the next line of a chain
        for at in (line - 1, line):
            if '{r}' in new:
                lines[at], n = pattern_edit(lines[at], name, new, bool(re.search(r'(?<![\w"])' + name + r'\s*\(', lines[at])))
                done += n
                if n:
                    break
                continue
            fixed, n = re.subn(r'(?<![\w"])' + re.escape(name) + r'(?=\s*\()' if '(' in lines[at] and re.search(r'(?<![\w"])' + name + r'\s*\(', lines[at]) else r'(?<![\w"])' + re.escape(name) + r'\b(?!\s*\()', new, lines[at])
            if n:
                lines[at] = fixed
                done += 1
                break
    if write:
        open(p, 'w', encoding='utf8', newline='').write('\n'.join(lines))
print(f'{done} lines in {len(edits)} files' + ('' if write else ' (dry run)'))
for (kind, owner, name, new), n in tally.most_common():
    print(f'{n:5}  {owner}.{name} -> {new} ({kind})')
print('--- not in the table')
for (kind, owner, name), n in missed.most_common(60):
    print(f'{n:5}  {owner}.{name} ({kind})')
