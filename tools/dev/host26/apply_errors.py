#!/usr/bin/env python3
"""Repairs what one rule can repair in many places, at the exact spots javac named: apply_errors.py <errors.log> [--write]
Rules are in error-fixes.tsv: what javac could not find or reach (method name / field name), the simple name of the type it looked in, the new
name or pattern (see edits.py). A spot is only touched while its line still reads as in the log."""
import collections
import os
import re
import sys

from edits import merged, pieces

here = os.path.dirname(os.path.abspath(__file__))
root = os.path.abspath(os.path.join(here, '..', '..', '..'))
write = '--write' in sys.argv
log = [x for x in sys.argv[1:] if not x.startswith('--')][0]
rules = {}
for l in open(os.path.join(here, 'error-fixes.tsv'), encoding='utf8'):
    r = l.rstrip('\r\n').split('\t')
    if len(r) >= 3 and not l.startswith('#'):
        rules[r[0], r[1]] = r[2]
head = re.compile(r'^(src/\S+?\.java):(\d+): error: (.*)$')
simple = lambda t: re.sub(r'<.*', '', t.strip()).split('.')[-1].split('$')[-1]
found, lines = collections.defaultdict(dict), open(log, encoding='utf8', errors='replace').read().split('\n')
for i, l in enumerate(lines):
    m = head.match(l)
    if not m:
        continue
    code, name, place = lines[i + 1].rstrip('\r'), None, None
    caret = lines[i + 2].find('^') if i + 2 < len(lines) else -1
    p = re.match(r'(\w+)(\(.*\))? has (?:private|protected) access in (.+)', m[3])
    if p:
        name, place = p[1], simple(p[3])
    elif m[3].startswith('cannot find symbol'):
        for x in lines[i + 3:i + 6]:
            y = re.match(r'\s+symbol:\s+(?:method|variable) (\w+)', x)
            z = re.match(r'\s+location: (?:variable \w+ of type |class |interface |enum )(.+)', x)
            name = y[1] if y else name
            place = simple(z[1]) if z else place
            if head.match(x):
                break
    if name and (name, place) in rules and caret >= 0:
        found[m[1]][int(m[2]), caret] = (code, name, rules[name, place], place)
done, skipped, changed = collections.Counter(), collections.Counter(), 0
for path in sorted(found):
    p = os.path.join(root, path)
    raw = open(p, encoding='utf8', newline='').read()
    crlf, now = '\r\n' in raw, raw.replace('\r\n', '\n')
    text, starts, edits = now.split('\n'), [0], []
    for l in text:
        starts.append(starts[-1] + len(l) + 1)
    for (line, caret), (code, name, new, place) in found[path].items():
        if text[line - 1] != code:
            skipped['line changed'] += 1
            continue
        at = re.compile(r'(?<![\w$])' + name + r'(?![\w$])').search(now, starts[line - 1] + caret)
        if not at or now[starts[line - 1] + caret:at.start()].strip(' \n.'):
            skipped['name not at the caret: ' + name] += 1
            continue
        kind = 'call' if now[at.end():].lstrip()[:1] == '(' else 'field'
        assigned = kind == 'field' and re.match(r'\s*([-+*/|&^]?=(?!=)|\+\+|--)', now[at.end():])
        got = None if assigned and new.endswith(')') else pieces(now, at.start(), name, new, kind)
        if got is None:
            skipped[f'does not fit: {place}.{name}'] += 1
            continue
        edits.append(got)
        done[f'{place}.{name} -> {new}'] += 1
    out, lost = merged(now, edits)
    skipped['overlap'] += lost
    if out != now:
        changed += 1
        if write:
            open(p, 'w', encoding='utf8', newline='').write(out.replace('\n', '\r\n') if crlf else out)
print(sum(done.values()), 'places in', changed, 'files', '' if write else '(dry run)')
for c in (done, skipped):
    for k, v in c.most_common(70):
        print(f'{v:6}  {k}')
    print('---')
