#!/usr/bin/env python3
"""Groups javac's errors of compile.sh: count_errors.py <runtime-errors.log> [area]. Without an area: errors and files per area, then the
most frequent missing symbols, so one table row or helper is written for the biggest groups first."""
import collections
import re
import sys

text = open(sys.argv[1], encoding='utf8', errors='replace').read()
only = sys.argv[2] if len(sys.argv) > 2 else None
head = re.compile(r'^(?:\S*?/)?((?:src|loader|build)/\S+?\.java):(\d+): error: (.*)$')


def area(path):
    p = re.sub(r'^.*?src/(main|test)/java/', '', path).split('/')
    if p[0] == 'legacyconnector':
        return 'stand-ins ' + p[1]
    return 'layer ' + '/'.join(p[3:5 if p[3] in ('core', 'client') and len(p) > 5 else 4])


errors, current = [], None
for line in text.splitlines():
    m = head.match(line)
    if m:
        current = [m[1], int(m[2]), m[3], '', '']
        errors.append(current)
    elif current and line.strip().startswith('symbol:'):
        current[3] = re.sub(r'\s+', ' ', line.split(':', 1)[1]).strip()
    elif current and line.strip().startswith('location:'):
        current[4] = re.sub(r'\s+', ' ', line.split(':', 1)[1]).strip()
if only:
    errors = [e for e in errors if area(e[0]) == only]
per, files = collections.Counter(), collections.defaultdict(set)
for e in errors:
    per[area(e[0])] += 1
    files[area(e[0])].add(e[0])
print(f'{len(errors)} errors in {len({e[0] for e in errors})} files')
for a, n in per.most_common():
    print(f'{n:7} {len(files[a]):5}  {a}')
kinds = collections.Counter()
for path, _, msg, symbol, where in errors:
    where = re.sub(r'^variable \S+ of type ', '', where)
    kinds[(re.sub(r"\b[a-z]\w*\.java\b", '', msg)[:150], symbol[:110], (where if symbol.startswith(('method', 'variable')) else '')[:80])] += 1
print()
for (msg, symbol, where), n in kinds.most_common(80):
    print(f'{n:6}  {msg}' + (f' | {symbol}' if symbol else '') + (f' | {where}' if where else ''))
