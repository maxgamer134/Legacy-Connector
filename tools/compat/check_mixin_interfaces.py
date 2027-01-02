#!/usr/bin/env python3
"""Interface methods that a game class gets from mixed-in interfaces and cannot run.

usage: check_mixin_interfaces.py <neoforge-merged.jar> <jar or dir>...

Give it everything that mixes into the game: the TRANSLATED mod jars (TranslateFabric / checkLegacyMod output, nested jars are
read), the layer's runtime jar and Forgified Fabric API. For every concrete game class it resolves each method of the interfaces
mixins add, as the JVM does:
  CLASH    two interfaces have a default, neither more specific, no class method: the call throws
  MISSING  no class method and no default: AbstractMethodError
A mixin a plugin switches off is read as applied, so a finding can be spurious; a mixin never applied on this side is too.
"""
import io
import struct
import sys
import zipfile
from pathlib import Path

PRIVATE, STATIC, ABSTRACT, INTERFACE = 0x2, 0x8, 0x400, 0x200
MIXIN = 'Lorg/spongepowered/asm/mixin/Mixin;'
SHADOW = 'Lorg/spongepowered/asm/mixin/Shadow;'


def parse(data):
    n = struct.unpack_from('>H', data, 8)[0]
    pos, pool, i = 10, {}, 1
    while i < n:
        tag = data[pos]
        pos += 1
        if tag == 1:
            length = struct.unpack_from('>H', data, pos)[0]
            pool[i] = data[pos + 2:pos + 2 + length].decode('utf8', 'replace')
            pos += 2 + length
        elif tag in (7, 8, 16, 19, 20):
            pool[i] = struct.unpack_from('>H', data, pos)[0]
            pos += 2
        elif tag in (5, 6):
            pos += 8
            i += 1
        else:
            pos += 3 if tag == 15 else 4
        i += 1

    def u2():
        nonlocal pos
        v = struct.unpack_from('>H', data, pos)[0]
        pos += 2
        return v

    def class_name(index):
        return pool[pool[index]] if index else None

    def value(into):
        nonlocal pos
        tag = chr(data[pos])
        pos += 1
        if tag == 'e':
            pos += 4
        elif tag == '@':
            annotation()
        elif tag == '[':
            for _ in range(u2()):
                value(into)
        else:
            v = pool.get(u2())
            if into is not None and tag in 'cs':
                v = v[1:-1] if v.startswith('L') and v.endswith(';') else v.replace('.', '/')
                into.append(v)

    def annotation(targets=None):
        kind = pool[u2()]
        for _ in range(u2()):
            key = pool[u2()]
            value(targets if kind == MIXIN and key in ('value', 'targets') else None)
        return kind

    def attributes(targets=None):
        nonlocal pos
        kinds = set()
        for _ in range(u2()):
            name = pool[u2()]
            length = struct.unpack_from('>I', data, pos)[0]
            pos += 4
            end = pos + length
            if name in ('RuntimeVisibleAnnotations', 'RuntimeInvisibleAnnotations'):
                for _ in range(u2()):
                    kinds.add(annotation(targets))
            pos = end
        return kinds

    access, this, parent = u2(), u2(), u2()
    interfaces = [class_name(u2()) for _ in range(u2())]
    methods = {}
    for kind in ('field', 'method'):
        for _ in range(u2()):
            flags, name, desc = u2(), u2(), u2()
            marks = attributes()
            if kind == 'method' and not pool[name].startswith('<'):
                methods[(pool[name], pool[desc])] = (flags, SHADOW in marks)
    targets = []
    kinds = attributes(targets)
    return {'name': class_name(this), 'super': class_name(parent), 'interfaces': interfaces, 'access': access,
            'methods': methods, 'mixin': targets if MIXIN in kinds else None}


def read(source, out, is_game=False):
    with zipfile.ZipFile(source) as z:
        for name in z.namelist():
            if name.endswith('.jar'):
                read(io.BytesIO(z.read(name)), out, is_game)
            elif name.endswith('.class') and not name.startswith('META-INF/versions/'):
                out.append(parse(z.read(name)))


def check(game, others):
    """game, others: parsed classes. Returns sorted (kind, method, interfaces, classes)."""
    games = {c['name']: c for c in game}
    classes = dict(games)
    for c in others:
        classes.setdefault(c['name'], c)
    mixed, merged = {}, {}
    for c in others:
        if c['mixin'] is None:
            continue
        for target in c['mixin']:
            if target not in games:
                continue
            mixed.setdefault(target, set()).update(i for i in c['interfaces'] if i in classes)
            accessor = c['access'] & INTERFACE
            for key, (flags, shadow) in c['methods'].items():
                # an accessor interface's abstract methods are generated into the target
                if shadow or flags & STATIC or (flags & ABSTRACT and not accessor):
                    continue
                merged.setdefault(target, {})[key] = flags & ~ABSTRACT

    def closure(name, seen):
        if name in seen or name not in classes:
            return seen
        seen.add(name)
        for i in classes[name]['interfaces'] + sorted(mixed.get(name, ())):
            closure(i, seen)
        return seen

    def declared(name, key):
        """flags of an interface's method, mixins into it included, or None."""
        flags = merged.get(name, {}).get(key)
        if flags is None:
            flags = classes[name]['methods'].get(key, (None,))[0]
        return None if flags is None or flags & (STATIC | PRIVATE) else flags

    found = {}
    for c in game:
        if c['access'] & (INTERFACE | ABSTRACT):
            continue
        chain, at = [], c['name']
        while at in classes:
            chain.append(at)
            at = classes[at]['super']
        interfaces = set()
        for name in chain:
            for i in classes[name]['interfaces'] + sorted(mixed.get(name, ())):
                closure(i, interfaces)
        added = set()
        for name in chain:
            for i in mixed.get(name, ()):
                closure(i, added)
        # also what mixins put on the interfaces the class has
        for name in interfaces:
            for i in mixed.get(name, ()):
                closure(i, added)
        added = {i for i in added if i not in games}
        if not added:
            continue
        keys = {k for i in added for k, (flags, _) in classes[i]['methods'].items() if not flags & (STATIC | PRIVATE)}
        for key in keys:
            own = [f for name in chain for f in (merged.get(name, {}).get(key), classes[name]['methods'].get(key, (None,))[0])
                   if f is not None and not f & (STATIC | PRIVATE)]
            if any(not f & ABSTRACT for f in own):
                continue
            declaring = [i for i in interfaces if declared(i, key) is not None]
            most = [i for i in declaring if not any(o != i and i in closure(o, set()) for o in declaring)]
            defaults = [i for i in most if not declared(i, key) & ABSTRACT]
            if len(defaults) == 1 and not own:
                continue
            kind = 'CLASH' if len(defaults) > 1 and not own else 'MISSING'
            found.setdefault((kind, key[0] + key[1], tuple(sorted(defaults or most))), []).append(c['name'])
    return sorted((k, m, i, sorted(v)) for (k, m, i), v in found.items())


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    game, others = [], []
    read(argv[0], game, True)
    for arg in argv[1:]:
        path = Path(arg)
        for jar in (sorted(path.rglob('*.jar')) if path.is_dir() else [path]):
            read(jar, others)
    result = check(game, others)
    for kind, method, interfaces, where in result:
        print(f'{kind} {method}\n    {", ".join(interfaces)}\n    {len(where)} class(es), e.g. {", ".join(where[:3])}')
    print(f'{len(result)} finding(s)')
    return 1 if result else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
