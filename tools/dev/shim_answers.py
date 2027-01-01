#!/usr/bin/env python3
"""Compares what the 1.7.10 or 1.12.2 shim's methods look at with what the original's did (no game, no Gradle).

A shim method that returns a constant, does nothing or never reads a parameter is only wrong when Minecraft's own method did more. The originals are read
from the copies the layer keeps for coremods (<run dir>/.legacyconnector/vanilla: the client jar, Forge's universal jar and its unpacked patches);
nothing of them is written anywhere except to the folder given with --dump. The shim is read from compiled classes (build/classes/java/main).

  python -I tools/dev/shim_answers.py 1.7.10 --vanilla <folder> --classes <folder> --mappings <mappings folder> [--mods <folder with jars>] [--dump <folder>] [--min 5]

One line per finding, ranked by the number of mod jars that call the method on that class or a subclass, plus those that call it through a base type:
  CONST    the shim answers a constant or does nothing, the original did more
  IGNORES  the shim never reads these parameters, the original did
  MISSING  the original class had its own version of a method, the shim class inherits another one

Findings that are no gaps (the modern game or another part of the layer does the work) are listed with their reason in shim-answers-cleared.tsv beside
this file and left out; --all prints them too, with the reason. A line there that hides nothing is named at the end when --mods is given.
"""
import argparse, collections, csv, glob, io, os, struct, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
LEN = {**{i: 1 for i in range(202)}, 16: 2, 17: 3, 18: 2, 19: 3, 20: 3, **{i: 2 for i in list(range(21, 26)) + list(range(54, 59))}, 132: 3,
       **{i: 3 for i in range(153, 169)}, 169: 2, **{i: 3 for i in range(178, 185)}, 185: 5, 186: 5, 187: 3, 188: 2, 189: 3, 192: 3, 193: 3, 197: 4,
       198: 3, 199: 3, 200: 5, 201: 5}


class Class:
    def __init__(self, b):
        n = struct.unpack_from('>H', b, 8)[0]
        c, i, k = [None] * n, 10, 1
        while k < n:
            t = b[i]
            if t == 1:
                l = struct.unpack_from('>H', b, i + 1)[0]
                c[k] = b[i + 3:i + 3 + l].decode('utf-8', 'replace')
                i += 3 + l
            elif t in (7, 8, 16, 19, 20):
                c[k] = (t, struct.unpack_from('>H', b, i + 1)[0]); i += 3
            elif t in (9, 10, 11, 12, 17, 18):
                c[k] = (t,) + struct.unpack_from('>HH', b, i + 1); i += 5
            elif t == 15:
                i += 4
            elif t in (3, 4):
                c[k] = struct.unpack_from('>i' if t == 3 else '>f', b, i + 1)[0]; i += 5
            elif t in (5, 6):
                c[k] = struct.unpack_from('>q' if t == 5 else '>d', b, i + 1)[0]; i += 9; k += 1
            else:
                raise ValueError('constant %d' % t)
            k += 1
        self.pool = c
        name = lambda x: c[c[x][1]] if x else None
        self.access, this, sup, count = struct.unpack_from('>HHHH', b, i)
        self.name, self.super = name(this), name(sup)
        self.interfaces = [name(x) for x in struct.unpack_from('>%dH' % count, b, i + 8)]
        i += 8 + 2 * count
        self.methods = {}
        for kind in (0, 1):
            count = struct.unpack_from('>H', b, i)[0]; i += 2
            for _ in range(count):
                acc, nm, ds, attrs = struct.unpack_from('>HHHH', b, i); i += 8
                code = None
                for _ in range(attrs):
                    an, al = struct.unpack_from('>HI', b, i)
                    if kind and c[an] == 'Code':
                        code = b[i + 14:i + 14 + struct.unpack_from('>I', b, i + 10)[0]]
                    i += 6 + al
                if kind:
                    self.methods[(c[nm], c[ds])] = (acc, code)

    def refs(self):
        for x in self.pool:
            if isinstance(x, tuple) and x[0] in (10, 11):
                nt = self.pool[x[2]]
                yield self.pool[self.pool[x[1]][1]], self.pool[nt[1]], self.pool[nt[2]]


def params(desc):
    """(type) of each parameter"""
    out, i = [], 1
    while desc[i] != ')':
        j = i
        while desc[j] == '[': j += 1
        j = desc.index(';', j) + 1 if desc[j] == 'L' else j + 1
        out.append(desc[i:j]); i = j
    return out


def look(code, access, desc, pool):
    """(constant answer or None, indices of the parameters read, instructions, calls)"""
    loads, n, calls, i, first = set(), 0, [], 0, []
    while i < len(code):
        op, w = code[i], None
        if op == 170:
            j = i + 4 - i % 4; lo, hi = struct.unpack_from('>ii', code, j + 4); size = j + 12 + 4 * (hi - lo + 1) - i
        elif op == 171:
            j = i + 4 - i % 4; size = j + 8 + 8 * struct.unpack_from('>i', code, j + 4)[0] - i
        elif op == 196:
            size = 6 if code[i + 1] == 132 else 4
            if 21 <= code[i + 1] <= 25: loads.add(struct.unpack_from('>H', code, i + 2)[0])
        else:
            size = LEN[op]
        if 21 <= op <= 25: loads.add(code[i + 1])
        elif 26 <= op <= 45: loads.add((op - 26) % 4)
        elif op == 132: loads.add(code[i + 1])
        elif 182 <= op <= 185:
            r = pool[struct.unpack_from('>H', code, i + 1)[0]]; calls.append(pool[pool[r[2]][1]])
        if n < 3: first.append((op, bytes(code[i + 1:i + size])))
        n += 1; i += size
    const = None
    if n == 1 and first[0][0] == 177: const = 'nothing'
    elif n == 2 and 172 <= first[1][0] <= 176:
        op, arg = first[0]
        if op == 1: const = 'null'
        elif op <= 15: const = str([-1, 0, 1, 2, 3, 4, 5, 0, 1, 0, 1, 2, 0, 1][op - 2])
        elif op == 16: const = str(struct.unpack('b', arg)[0])
        elif op == 17: const = str(struct.unpack('>h', arg)[0])
        elif op in (18, 19, 20):
            v = pool[int.from_bytes(arg, 'big')]; const = str(pool[v[1]]) if isinstance(v, tuple) else '%g' % v
    slot, read = 0 if access & 8 else 1, []
    for k, t in enumerate(params(desc)):
        if slot in loads: read.append(k)
        slot += 2 if t in 'JD' else 1
    return const, read, n, calls


def gdiff(src, d):
    out, i = bytearray(), 5
    while True:
        c = d[i]; i += 1
        if c == 0: return bytes(out)
        if c <= 246: out += d[i:i + c]; i += c; continue
        if c == 247: l = struct.unpack_from('>H', d, i)[0]; out += d[i + 2:i + 2 + l]; i += 2 + l; continue
        if c == 248: l = struct.unpack_from('>I', d, i)[0]; out += d[i + 4:i + 4 + l]; i += 4 + l; continue
        f = {249: '>HB', 250: '>HH', 251: '>HI', 252: '>IB', 253: '>IH', 254: '>II', 255: '>QI'}[c]
        o, l = struct.unpack_from(f, d, i); i += struct.calcsize(f); out += src[o:o + l]


def originals(folder, version, dump):
    """{SRG class name: (Class, {(srg method, srg descriptor): (access, code)})}"""
    names, members = {}, {}
    for line in open(os.path.join(ROOT, 'loader/src/main/resources/legacyconnector/legacy', version, 'notch.txt'), encoding='utf-8'):
        p = line.split()
        if p[0] == 'C': names[p[1]] = p[2]
        elif p[0] == 'M': members[p[1], p[2], p[3]] = p[4]
    raw = {}
    with zipfile.ZipFile(os.path.join(folder, 'client-%s.jar' % version)) as z:
        for e in z.namelist():
            if e.endswith('.class'): raw[e[:-6]] = z.read(e)
    with zipfile.ZipFile(glob.glob(os.path.join(folder, 'forge-%s-*binpatches.jar' % version))[0]) as z:
        for e in z.namelist():
            if not e.startswith('binpatch/client/') or not e.endswith('.binpatch'): continue
            b, i, s = z.read(e), 0, []
            for _ in range(3):
                l = struct.unpack_from('>H', b, i)[0]; s.append(b[i + 2:i + 2 + l].decode()); i += 2 + l
            exists = b[i]; i += 5 if exists else 1
            n = struct.unpack_from('>I', b, i)[0]
            src = s[1].replace('.', '/')
            raw[src] = gdiff(raw.get(src, b'') if exists else b'', b[i + 4:i + 4 + n])
            names.setdefault(src, s[2].replace('.', '/'))
    import re
    ren = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + names.get(m[1], m[1]) + ';', d)
    classes = {k: Class(b) for k, b in raw.items()}
    def srg(c, n, d, seen):
        """a method's name comes from the class that declares it first"""
        while c in classes and c not in seen:
            seen.add(c)
            if (c, n, d) in members: return members[c, n, d]
            for i in classes[c].interfaces:
                r = srg(i, n, d, seen)
                if r: return r
            c = classes[c].super
        return None
    out = {}
    for k, c in classes.items():
        out[names.get(k, k)] = (c, {(srg(k, n, d, set()) or n, ren(d)): v for (n, d), v in c.methods.items()})
        c.srg_super = names.get(c.super, c.super)
        if dump:
            f = os.path.join(dump, names.get(k, k).replace('/', '.') + '.class')
            os.makedirs(dump, exist_ok=True); open(f, 'wb').write(raw[k])
    with zipfile.ZipFile(glob.glob(os.path.join(folder, 'forge-%s-*universal.jar' % version))[0]) as z:
        for e in z.namelist():
            if e.endswith('.class'):
                c = Class(z.read(e)); c.srg_super = c.super; out[c.name] = (c, c.methods)
                if dump: open(os.path.join(dump, c.name.replace('/', '.') + '.class'), 'wb').write(z.read(e))
    return out


def callers(folder, wanted, game_classes=()):
    """{(game class, name, descriptor): jars}: calls, super calls included, on the class or on a mod's class whose nearest game ancestor it is.
    {@code game_classes}: names of the game's classes, which some mods ship changed copies of"""
    out, parent = collections.defaultdict(set), {}
    for j in glob.glob(os.path.join(folder, '**', '*'), recursive=True):
        if not j.lower().endswith(('.jar', '.zip')): continue
        try:
            with zipfile.ZipFile(j) as z:
                for e in z.infolist():
                    if not e.filename.endswith('.class') or e.file_size > 3000000 or e.filename.startswith('net/minecraft'): continue
                    try: c = Class(z.read(e))
                    except Exception: continue
                    if c.name not in game_classes: parent[c.name] = c.super
                    for r in c.refs():
                        if r[1:] in wanted: out[r].add(os.path.basename(j))
        except Exception as ex: print('unreadable', j, ex, file=sys.stderr)
    game = collections.defaultdict(set)
    for (owner, n, d), jars in out.items():
        for _ in range(40):
            if owner not in parent: break
            owner = parent[owner]
        game[owner, n, d] |= jars
    return game


def cleared(path, version):
    """{Class.method: reason} of one version"""
    out = {}
    if not os.path.exists(path): return out
    for n, line in enumerate(open(path, encoding='utf-8'), 1):
        if not line.strip() or line.startswith('#'): continue
        p = line.rstrip('\r\n').split('\t')
        if len(p) != 3 or p[0] not in ('1.7.10', '1.12.2') or '.' not in p[1] or not p[2].strip(): raise SystemExit('%s:%d: version, Class.method, reason' % (path, n))
        if p[0] == version: out[p[1]] = p[2]
    return out


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('version', choices=['1.7.10', '1.12.2'])
    for o in ('--vanilla', '--classes', '--mappings'): a.add_argument(o, required=True)
    a.add_argument('--cleared', default=os.path.join(os.path.dirname(os.path.abspath(__file__)), 'shim-answers-cleared.tsv')); a.add_argument('--all', action='store_true')
    a.add_argument('--mods'); a.add_argument('--dump'); a.add_argument('--min', type=int, default=5)
    a = a.parse_args()
    known, used = cleared(a.cleared, a.version), set()
    prefix = 'legacyconnector/v%s/' % a.version.replace('.', '_')
    mcp = {}
    for r in csv.reader(open(os.path.join(a.mappings, a.version, 'methods.csv'), encoding='utf-8')): mcp[r[0]] = r[1]
    orig = originals(a.vanilla, a.version, a.dump)
    shim = {}
    base = os.path.join(a.classes, prefix)
    for f in glob.glob(os.path.join(base, '**', '*.class'), recursive=True):
        full = os.path.abspath(f)
        with open('\\\\?\\' + full if os.name == 'nt' else full, 'rb') as h: c = Class(h.read())  # Windows: paths over 260 characters
        n = c.name[len(prefix):]
        c.methods = {(m, d.replace(prefix, '')): v for (m, d), v in c.methods.items()}
        c.parent = c.super[len(prefix):] if c.super.startswith(prefix) else None
        shim[n] = c
    rows = []
    for n, c in shim.items():
        if n not in orig: continue
        for (m, d), (acc, code) in orig[n][1].items():
            if code is None or m.startswith('<') or acc & 0x1000 or acc & 2: continue
            o = look(code, acc, d, orig[n][0].pool)
            keys = [(x, d) for x in dict.fromkeys((mcp.get(m, m), m))]
            mine = next((c.methods[k] for k in keys if k in c.methods), None)
            if mine is None:
                p = c.parent
                while p in shim and not any(k in shim[p].methods for k in keys): p = shim[p].parent
                if p in shim and not acc & 8:
                    pa, pc = next(shim[p].methods[k] for k in keys if k in shim[p].methods)
                    s = look(pc, pa, d, shim[p].pool) if pc else ('abstract', [], 0, [])
                    if s[0] is not None and s[0] != o[0]: rows.append(('MISSING', n, keys[0][0], m, d, 'from %s: %s' % (p.split('/')[-1], s[0]), o))
                continue
            if mine[1] is None: continue
            s = look(mine[1], mine[0], d, c.pool)
            if s[0] is not None:
                if s[0] != o[0]: rows.append(('CONST', n, keys[0][0], m, d, s[0], o))
            else:
                skip = [k for k in o[1] if k not in s[1]]
                if skip: rows.append(('IGNORES', n, keys[0][0], m, d, ' '.join(params(d)[k].split('/')[-1].strip(';') + '#%d' % k for k in skip), o))
    calls = callers(a.mods, {(r[3], r[4]) for r in rows}) if a.mods else {}
    byname = collections.defaultdict(list)
    for (owner, m, d), jars in calls.items(): byname[m, d].append((owner, jars))
    def ancestors(n):
        while n:
            yield n
            for i in orig[n][0].interfaces if n in orig else (): yield i
            n = orig[n][0].srg_super if n in orig else None
    def count(r):
        own, base, mine = set(), set(), set(ancestors(r[1]))
        for owner, jars in byname[r[3], r[4]]:
            if r[1] in ancestors(owner): own |= jars
            elif owner in mine: base |= jars
        return len(own), len(base - own)
    rows = sorted(((count(r), r) for r in rows), key=lambda x: (-x[0][0], -x[0][1], x[1][1], x[1][2]))
    for (own, base), r in rows:
        name = r[1].split('/')[-1] + '.' + r[2]
        why = known.get(name)
        if why: used.add(name)
        if a.mods and own < a.min or why and not a.all: continue
        o = r[6]
        print('%d+%d' % (own, base), r[0], name, r[3] if r[3] != r[2] else '', r[4].replace('net/minecraft/', ''), '|', r[5], '| original:',
              o[0] if o[0] is not None else '%d instructions, calls %s' % (o[2], ' '.join(dict.fromkeys(o[3]))[:90]), *(['| cleared:', why] if why else []))
    print('%d methods cleared' % len(used), file=sys.stderr)
    if a.mods and set(known) - used: print('cleared, but no finding any more:', ' '.join(sorted(set(known) - used)), file=sys.stderr)


if __name__ == '__main__': main()
