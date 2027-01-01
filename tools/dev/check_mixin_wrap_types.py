"""Checks that every @WrapOperation / @Redirect handler in the mixins returns exactly the wrapped call's return type.

javac accepts a supertype (HitResult for a call returning BlockHitResult), but Mixin refuses the handler at class load and the game
does not start (2026-12-10, ArrowCollisionHookMixin). Run: py -3 tools/dev/check_mixin_wrap_types.py (exit 1 on a mismatch).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
MIXINS = os.path.join(ROOT, 'src/main/java/org/kylebeep/legacyconnector/mixin')
PRIM = {'Z': 'boolean', 'I': 'int', 'J': 'long', 'F': 'float', 'D': 'double', 'V': 'void', 'B': 'byte', 'S': 'short', 'C': 'char'}
ANN = re.compile(r'@(WrapOperation|Redirect)\s*\((.*?)\)\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:private|public|protected)\s+(?:static\s+)?([\w.<>\[\], ?]+?)\s+[\w$]+\s*\(', re.S)


def simple(desc):
    m = re.search(r'\)(\[*)(L([\w/$]+);|[ZIJFDVBSC])', desc)
    if not m:
        return None
    arr = '[]' * len(m.group(1))
    if m.group(3):
        return m.group(3).split('/')[-1].split('$')[-1] + arr
    return PRIM[m.group(2)] + arr


bad = 0
for dirpath, _, files in os.walk(MIXINS):
    for f in files:
        if not f.endswith('.java'):
            continue
        text = open(os.path.join(dirpath, f), encoding='utf-8').read()
        for m in ANN.finditer(text):
            t = re.search(r'target\s*=\s*"([^"]+)"', m.group(2))
            if not t or '(' not in t.group(1):
                continue
            want = simple(t.group(1))
            got = re.sub(r'<.*>', '', m.group(3)).split('.')[-1].strip()
            if want and got != want:
                bad += 1
                print(f'{f}: handler returns {got}, wrapped call returns {want}  ({t.group(1)})')
print('ok' if not bad else f'{bad} mismatch(es)')
sys.exit(1 if bad else 0)
