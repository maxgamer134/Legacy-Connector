#!/usr/bin/env python3
"""Refuses new exclusive injectors in the layer's mixins; part of ./gradlew check and tools/dev/quick_check.py.

Only one @Redirect or @ModifyConstant holds per instruction, and an @Overwrite replaces the whole method: the second mod's hook is skipped, or stops the
game when it is required (#720: the anvil's "Too Expensive" limit). MixinExtras' injectors chain instead:
  @Redirect of a call or field      -> @WrapOperation, @ModifyExpressionValue (only the result matters), @WrapWithCondition (a void call left out)
  @ModifyConstant(intValue = 40)    -> @ModifyExpressionValue(at = @At(value = "CONSTANT", args = "intValue=40"))
  @Overwrite                        -> @WrapMethod, @ModifyReturnValue
One that has to stay gets a line in tools/dev/exclusive-injectors.tsv: mixin class, handler method, kind, reason (tab-separated).

Run: py -3 tools/dev/check_exclusive_injectors.py   (exit 1 on an unlisted injector, a line without a reason, or a line whose injector is gone)
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os, re, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
SOURCES = os.path.join(ROOT, "src", "main", "java")
LIST = os.path.join(ROOT, "tools", "dev", "exclusive-injectors.tsv")
# comments and literals in one pattern, so that neither is looked for inside the other
SKIP = re.compile(r'/\*.*?\*/|//[^\n]*|"""(?:\\.|[^\\])*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', re.S)
ANNOTATION = re.compile(r"@(?:org\.spongepowered\.asm\.mixin\.(?:injection\.)?)?(Redirect|ModifyConstant|Overwrite)\b(?!\s*\.)")
MIXIN = re.compile(r"@(?:org\.spongepowered\.asm\.mixin\.)?Mixin\s*\(")
NAME = re.compile(r"([\w$]+)\s*\(")


def after_parens(text, pos):
    """The position after the parenthesis group opening at pos (text without literals), or the end."""
    depth = 0
    for i in range(pos, len(text)):
        depth += (text[i] == "(") - (text[i] == ")")
        if depth == 0: return i + 1
    return len(text)


def injectors(source):
    """[(handler, kind, line)] of the exclusive injectors in a Java source."""
    text = SKIP.sub(lambda m: "\n" * m.group().count("\n") if m.group()[0] == "/" else '""' + "\n" * m.group().count("\n"), source)
    if not MIXIN.search(text): return []
    out = []
    for m in ANNOTATION.finditer(text):
        pos = m.end()
        while True:  # this annotation's own arguments, then further annotations of the handler
            pos += len(text[pos:]) - len(text[pos:].lstrip())
            if text[pos:pos + 1] == "(": pos = after_parens(text, pos)
            elif text[pos:pos + 1] == "@": pos = re.compile(r"@[\w.]+").match(text, pos).end()
            else: break
        name = NAME.search(text, pos)
        out.append((name.group(1) if name else "?", m.group(1), text.count("\n", 0, m.start()) + 1))
    return out


def read_list(text):
    """({(class, handler, kind): reason}, [problem])"""
    rows, problems = {}, []
    for n, line in enumerate(text.splitlines(), 1):
        if not line.strip() or line.startswith("#"): continue
        c = [x.strip() for x in line.split("\t")]
        if len(c) != 4 or not all(c): problems.append(f"exclusive-injectors.tsv:{n}: needs mixin class, handler, kind and reason, tab-separated")
        elif tuple(c[:3]) in rows: problems.append(f"exclusive-injectors.tsv:{n}: {c[0]}.{c[1]} is listed twice")
        else: rows[tuple(c[:3])] = c[3]
    return rows, problems


def compare(found, rows):
    """found: {(class, handler, kind): place}; the problems against the listed rows."""
    out = [f"{place}: @{k[2]} {k[1]} pushes out other mods' hooks on the same code (or is pushed out): use a MixinExtras injector, or give the reason in "
           "tools/dev/exclusive-injectors.tsv" for k, place in found.items() if k not in rows]
    return out + [f"exclusive-injectors.tsv: {k[0]}.{k[1]} has no @{k[2]} any more: remove the line" for k in rows if k not in found]


def main():
    found = {}
    for folder, _, files in os.walk(SOURCES):
        for f in files:
            if not f.endswith(".java"): continue
            path = os.path.join(folder, f)
            with open(path, encoding="utf-8") as fh: source = fh.read()
            if "Mixin" not in source: continue
            for handler, kind, line in injectors(source):
                found[(f[:-5], handler, kind)] = f"{os.path.relpath(path, ROOT).replace(os.sep, '/')}:{line}"
    with open(LIST, encoding="utf-8") as fh: rows, problems = read_list(fh.read())
    problems += compare(found, rows)
    for p in problems: print(p)
    print(f"{len(problems)} problem(s) with exclusive injectors" if problems else f"ok: {len(found)} exclusive injectors, all with a reason")
    return 1 if problems else 0


if __name__ == "__main__": sys.exit(main())
