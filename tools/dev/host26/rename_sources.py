"""Applies class-moves.tsv and class-moves-manual.tsv to the runtime's Java sources: imports, qualified names, simple names that came from an
import, and class names in mixin strings. Other strings are only counted: they may name an OLD game's class on purpose.
usage: rename_sources.py [--write] <source folder>..."""
import collections
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
write = '--write' in sys.argv
roots = [a for a in sys.argv[1:] if not a.startswith('--')]
moves, skip = {}, set()
for name in ('class-moves.tsv', 'class-moves-manual.tsv'):
    for line in open(os.path.join(HERE, name), encoding='utf8'):
        if line.strip() and not line.startswith('#'):
            a, b = line.rstrip('\n').split('\t')[:2]
            if b == '-':
                skip.add(a)
                moves.pop(a, None)
            else:
                moves[a] = b
dots = lambda s: s.replace('/', '.').replace('$', '.')
source = {dots(a): dots(b) for a, b in moves.items()}
top = {a: b for a, b in source.items()}
simple = lambda s: s.rsplit('.', 1)[1]
QUAL = re.compile(r'(?<![\w.$/])((?:net\.minecraft|net\.neoforged|com\.mojang)(?:\.\w+)+)')
PATH = re.compile(r'(?<![\w/])(L?)((?:net/minecraft|net/neoforged|com/mojang)(?:/\w+)+(?:\$\w+)*)')
TOKEN = re.compile(r'"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'|//[^\n]*|/\*.*?\*/', re.S)
IMPORT = re.compile(r'^import (static )?([\w.]+?)(\.\*)?;', re.M)
stats, clash, other = collections.Counter(), [], collections.Counter()


def longest(name):
    parts = name.split('.')
    for i in range(len(parts), 2, -1):
        head = '.'.join(parts[:i])
        if head in top:
            return top[head] + ''.join('.' + p for p in parts[i:])
    return name


def work(path):
    text = open(path, encoding='utf8', newline='').read()
    if not ('net.minecraft' in text or 'net/minecraft' in text or 'net.neoforged' in text or 'com.mojang' in text):
        return
    mixin = '@Mixin' in text
    names = {}
    for static, name, star in IMPORT.findall(text):
        if not static and name in top and simple(name) != simple(top[name]):
            new = simple(top[name])
            if re.search(r'(?<![\w.])%s\b' % new, TOKEN.sub('', text)):
                clash.append((path, name, new))
            else:
                names[simple(name)] = new
        if star and not static and any(k.rsplit('.', 1)[0] == name for k in top):
            stats['wildcard import of a package with moved classes'] += 1
    kept = {n for _, n, _ in clash}

    def code(part):
        out = QUAL.sub(lambda m: longest(m.group(1)), part)
        for a, b in names.items():
            out = re.sub(r'(?<![\w.$])%s\b(?!\s*\()' % a, b, out)
            out = re.sub(r'(?<=new )%s\b' % a, b, out)
        return out

    def string(part):
        def slash(m):
            new = moves.get(m.group(2))
            if new is None:
                return m.group(0)
            if not mixin:
                other[m.group(2)] += 1
                return m.group(0)
            return m.group(1) + new
        def dotted(m):
            new = longest(m.group(1))
            if new != m.group(1) and not mixin:
                other[m.group(1)] += 1
                return m.group(0)
            return new
        return QUAL.sub(dotted, PATH.sub(slash, part))

    out, at = [], 0
    for m in TOKEN.finditer(text):
        out.append(code(text[at:m.start()]))
        t = m.group(0)
        out.append(string(t) if t[0] == '"' else code(t) if t[0] == '/' else t)
        at = m.end()
    out.append(code(text[at:]))
    result = ''.join(out)
    if result != text:
        stats['files changed'] += 1
        if write:
            with open(path, 'w', encoding='utf8', newline='') as f:
                f.write(result)


for root in roots:
    for r, ds, fs in os.walk(root):
        for f in fs:
            if f.endswith('.java'):
                stats['files'] += 1
                work(os.path.join(r, f))
print(dict(stats))
print('new simple name already used in the file:', len(clash), [(os.path.basename(p), n, x) for p, n, x in clash[:12]])
print('names in other strings, left alone:', sum(other.values()), other.most_common(8))
