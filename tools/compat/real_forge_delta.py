#!/usr/bin/env python3
"""What the real Forge of 1.7.10 or 1.12.2 offers a mod that the layer does not (no game, no Gradle).

  python -I tools/compat/real_forge_delta.py 1.7.10 <forge universal jar> <layer jar or classes folder>... \\
      [--mappings loader/build/generated/mappings/legacyconnector/mappings] [--mods <folder of mod jars>...] [--out list.tsv]
      [--baseline tools/dev/real-forge/baseline.json] [--check | --update]

The client jar and the binpatches are read from beside the universal jar (a run folder's .legacyconnector/vanilla), so the game's classes are compared
as Forge patched them. Nothing of them is written: the list holds names and descriptors only. Later layer paths win over earlier ones (a nightly's
runtime.jar, then build/jc of a worktree).

Compared: classes, their supertypes, public and protected members with full descriptors, static or not, enum constants and constant values.
What the layer does not declare is not missing at run time: Synth answers it, a call does nothing or returns a default. So the status says how it is
short, never "present": class (the whole class is synthesized), member (synthesized: does nothing or a default), signature (the name is there with other
parameters: the link adapts the call, or the member is synthesized), static (there, but static in one and not the other), supertype, constant (another
value), unposted (an event real Forge constructs and nothing of the layer
does, so a handler for it never runs; counted in jars with a method taking it). On 1.12.2 a missing constant of the class's own type is "produced": the runtime makes the value when it is read.

Groups, in the order to work on them: used (the mods' constant pools name it, or a mod class overrides it; counted in jars), reachable (public API a mod
author could call), internal (FML's and Forge's own machinery, one line per class with the reason).

tools/dev/real-forge/cleared.tsv takes out what is answered somewhere else: version, Class or Class.name, reason.
--check exits 1 when a count of the baseline went up; --update records the current counts.
"""
import argparse, collections, csv, glob, io, json, os, re, struct, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
sys.path.append(os.path.join(ROOT, 'tools', 'dev'))
import shim_answers  # gdiff: applying Forge's binary patches

PREFIX = {'1.7.10': 'legacyconnector/v1_7_10/', '1.12.2': 'legacyconnector/v1_12_2/'}
GAME = ('net/minecraft/', 'net/minecraftforge/', 'cpw/mods/fml/')
PUBLIC, PRIVATE, PROTECTED, STATIC, BRIDGE, ENUM, SYNTHETIC = 1, 2, 4, 8, 0x40, 0x4000, 0x1000
OBJECT_METHODS = {'toString()Ljava/lang/String;', 'equals(Ljava/lang/Object;)Z', 'hashCode()I', 'compareTo(Ljava/lang/Object;)I'}
# machinery a mod does not call: how FML found, loaded, patched and connected mods, which the loader and the modern game do here
INTERNAL = (
    (r'(cpw/mods|net/minecraftforge)/fml/common/asm/', "FML's own class transformers: the loader translates instead"),
    (r'(cpw/mods|net/minecraftforge)/fml/common/patcher/', "binary patching of the game: done before the layer exists"),
    (r'(cpw/mods|net/minecraftforge)/fml/common/discovery/', "finding mod jars: the loader's work"),
    (r'(cpw/mods|net/minecraftforge)/fml/common/network/(handshake|internal)/', "FML's handshake and internal packets: the modern connection has its own"),
    (r'(cpw/mods|net/minecraftforge)/fml/repackage/', "libraries Forge carried a copy of"),
    (r'(cpw/mods|net/minecraftforge)/fml/relauncher/(?!Side|SideOnly|FMLRelaunchLog|ReflectionHelper|FMLInjectionData|IFMLLoadingPlugin|IClassTransformer)',
     "starting the game under FML: NeoForge starts it"),
    (r'net/minecraftforge/(server/command|common/util/.*\$Internal)', "Forge's own commands and inner helpers"),
)


def parse(b):
    """A class file as a dict: access, name, super, ifaces, fields {(name, desc): (access, constant)}, methods {(name, desc): access}, refs, classes."""
    n = struct.unpack_from('>H', b, 8)[0]
    cp, i, k = [None] * n, 10, 1
    while k < n:
        t = b[i]
        if t == 1:
            size = struct.unpack_from('>H', b, i + 1)[0]
            cp[k] = b[i + 3:i + 3 + size].decode('utf-8', 'replace'); i += 3 + size
        elif t in (7, 8, 16, 19, 20):
            cp[k] = (t, struct.unpack_from('>H', b, i + 1)[0]); i += 3
        elif t in (9, 10, 11, 12, 17, 18):
            cp[k] = (t,) + struct.unpack_from('>HH', b, i + 1); i += 5
        elif t == 15:
            i += 4
        elif t in (3, 4):
            cp[k] = struct.unpack_from('>i' if t == 3 else '>f', b, i + 1)[0]; i += 5
        elif t in (5, 6):
            cp[k] = struct.unpack_from('>q' if t == 5 else '>d', b, i + 1)[0]; i += 9; k += 1
        else:
            raise ValueError('constant %d' % t)
        k += 1
    cls = lambda x: cp[cp[x][1]] if x else None
    access, this, sup, count = struct.unpack_from('>HHHH', b, i)
    out = {'access': access, 'name': cls(this), 'super': cls(sup), 'ifaces': [cls(x) for x in struct.unpack_from('>%dH' % count, b, i + 8)],
           'fields': {}, 'methods': {}}
    i += 8 + 2 * count
    for kind in ('fields', 'methods'):
        count = struct.unpack_from('>H', b, i)[0]; i += 2
        for _ in range(count):
            acc, nm, ds, attrs = struct.unpack_from('>HHHH', b, i); i += 8
            constant = None
            for _ in range(attrs):
                an, size = struct.unpack_from('>HI', b, i)
                if cp[an] == 'ConstantValue':
                    v = cp[struct.unpack_from('>H', b, i + 6)[0]]
                    constant = cp[v[1]] if isinstance(v, tuple) else v
                i += 6 + size
            out[kind][cp[nm], cp[ds]] = (acc, constant) if kind == 'fields' else acc
    out['refs'] = [('F' if x[0] == 9 else 'M', cls_name(cp, x[1]), cp[cp[x[2]][1]], cp[cp[x[2]][2]]) for x in cp if isinstance(x, tuple) and x[0] in (9, 10, 11)]
    out['classes'] = [cp[x[1]] for x in cp if isinstance(x, tuple) and x[0] == 7]
    return out


def cls_name(cp, index):
    return cp[cp[index][1]]


def real_api(universal, version, mappings):
    """{class: parsed class} with readable class, method and field names, and the SRG -> MCP table."""
    folder = os.path.dirname(os.path.abspath(universal))
    names, methods, fields, mcp = {}, {}, {}, {}
    for line in open(os.path.join(ROOT, 'loader/src/main/resources/legacyconnector/legacy', version, 'notch.txt'), encoding='utf-8'):
        p = line.split()
        if p[0] == 'C': names[p[1]] = p[2]
        elif p[0] == 'M': methods[p[1], p[2], p[3]] = p[4]
        elif p[0] == 'F': fields[p[1], p[2]] = p[3]
    # as McpMappings.forVersion: the fallback table, the primary one wins
    for f in ('fallback-methods.csv', 'fallback-fields.csv', 'methods.csv', 'fields.csv'):
        table = os.path.join(mappings, version, f)
        if os.path.exists(table):
            for r in csv.reader(open(table, encoding='utf-8')): mcp[r[0]] = r[1]
    raw = {}
    with zipfile.ZipFile(os.path.join(folder, 'client-%s.jar' % version)) as z:
        for e in z.namelist():
            if e.endswith('.class'): raw[e[:-6]] = z.read(e)
    with zipfile.ZipFile(glob.glob(os.path.join(folder, 'forge-%s-*binpatches.jar' % version))[0]) as z:
        for e in z.namelist():
            if not e.startswith('binpatch/client/') or not e.endswith('.binpatch'): continue
            b, i, s = z.read(e), 0, []
            for _ in range(3):
                size = struct.unpack_from('>H', b, i)[0]; s.append(b[i + 2:i + 2 + size].decode()); i += 2 + size
            exists = b[i]; i += 5 if exists else 1
            size = struct.unpack_from('>I', b, i)[0]
            src = s[1].replace('.', '/')
            raw[src] = shim_answers.gdiff(raw.get(src, b'') if exists else b'', b[i + 4:i + 4 + size])
            names.setdefault(src, s[2].replace('.', '/'))
    with zipfile.ZipFile(universal) as z:
        for e in z.namelist():
            if e.endswith('.class'): raw[e[:-6]] = z.read(e)
    classes = {}
    for key, b in raw.items():
        c = parse(b)
        if names.get(key, key).startswith(GAME): classes[key] = c
    rename = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + names.get(m[1], m[1]) + ';', d)

    def srg(owner, name, desc, seen):
        """a method's SRG name comes from the class that declares it first"""
        while owner in classes and owner not in seen:
            seen.add(owner)
            if (owner, name, desc) in methods: return methods[owner, name, desc]
            for i in classes[owner]['ifaces']:
                found = srg(i, name, desc, seen)
                if found: return found
            owner = classes[owner]['super']
        return None

    out = {}
    for key, c in classes.items():
        readable = names.get(key, key)
        out[readable] = {'access': c['access'], 'name': readable, 'super': names.get(c['super'], c['super']),
                         'ifaces': [names.get(i, i) for i in c['ifaces']],
                         'fields': {(mcp.get(fields.get((key, n), n), fields.get((key, n), n)), rename(d)): v for (n, d), v in c['fields'].items()},
                         'methods': {}, 'refs': [(k, names.get(o, o), n, d) for k, o, n, d in c['refs']]}
        for (n, d), acc in c['methods'].items():
            s = srg(key, n, d, set()) or n
            out[readable]['methods'][mcp.get(s, s), rename(d)] = acc
    return out, mcp


# the runtime's own classes: some shim classes extend one, and inherit a legacy superclass and members through it
BASES = 'org/kylebeep/legacyconnector/'


def layer_api(paths, version):
    """{class without the layer's prefix: parsed class}, from jars, class folders and folders of both; a later path wins. A class of the other
    shim that one of these may extend is kept as ~version/name."""
    prefix = PREFIX[version]
    roots = {p: '' if p == prefix else '~%s/' % p.split('/')[1] for p in PREFIX.values()}
    out = {}

    def own(s):
        """a descriptor's types as the real ones name them"""
        for p in PREFIX.values(): s = s.replace(p, '')
        return s

    def parent(s):
        """a supertype: ours by name, another shim's marked ~, anything else !, the game's own classes have names the old ones had"""
        if s is None: return None
        return next((mark + s[len(p):] for p, mark in roots.items() if s.startswith(p)), '!' + s)

    def add(b):
        c = parse(b)
        name = parent(c['name'])
        if name.startswith('!') and not name.startswith('!' + BASES): return
        out[name] = {'access': c['access'], 'super': parent(c['super']), 'ifaces': [parent(i) for i in c['ifaces']],
                     'fields': {(n, own(d)): v for (n, d), v in c['fields'].items()},
                     'methods': {(n, own(d)): v for (n, d), v in c['methods'].items()}}

    for path in paths:
        if os.path.isdir(path):
            for p in list(roots) + [BASES]:
                for f in glob.glob(os.path.join(path, p, '**', '*.class'), recursive=True):
                    full = os.path.abspath(f)
                    with open('\\\\?\\' + full if os.name == 'nt' else full, 'rb') as h: add(h.read())
        else:
            with zipfile.ZipFile(path) as z:
                for e in z.namelist():
                    if e.startswith(tuple(roots) + (BASES,)) and e.endswith('.class'): add(z.read(e))
    return out


def ancestors(classes, name):
    seen, queue = [], [name]
    while queue:
        n = queue.pop(0)
        if n in seen: continue
        seen.append(n)
        c = classes.get(n)
        if c: queue += [c['super']] * bool(c['super']) + c['ifaces']
    return seen


# supertypes of layer classes that are not read and give them members of the same names
EXTERNAL = ('!io/netty/', '!net/minecraft/network/FriendlyByteBuf', '!java/io/', '!java/util/', '!java/net/URLClassLoader', '!java/lang/Iterable', '!java/lang/Thread', '!java/lang/Enum')


def lookup(layer, owner, kind, name, desc, static):
    """How a member of the real class stands in the layer: None = there as declared, else 'member', 'signature' or 'static'."""
    other = None
    for n in ancestors(layer, owner):
        c = layer.get(n)
        if not c: continue
        if kind == 'F':
            # a virtual field first (the linker turns a mod's access into the accessor; a field of that name may stand behind it)
            if ('mcc$get$' + name, '(L%s;)%s' % (n.split('/', 1)[1] if n.startswith('~') else n, desc)) in c['methods']: return None if not static else 'static'
            if ('mcc$get$' + name, '()' + desc) in c['methods']: return None if static else 'static'
            found = c['fields'].get((name, desc))
            if found is not None and not found[0] & PRIVATE: return None if bool(found[0] & STATIC) == static else 'static'
            if any(f[0] == name for f in c['fields']) or any(m[0] == 'mcc$get$' + name for m in c['methods']): other = 'signature'
        else:
            found = c['methods'].get((name, desc))
            if found is not None and not found & PRIVATE: return None if bool(found & STATIC) == static else 'static'
            if any(m[0] == name for m in c['methods']): other = 'signature'
    if kind == 'M' and name != '<init>' and any(n.startswith(EXTERNAL) for n in ancestors(layer, owner)):
        return None
    return other or 'member'


def compare(real, layer, version):
    """Rows (status, class, kind, name, desc, note) for everything public or protected the layer is short of."""
    rows = []
    for name, c in sorted(real.items()):
        if not c['access'] & PUBLIC or re.search(r'\$\d', name) or c['access'] & SYNTHETIC: continue
        if name not in layer:
            rows.append(('class', name, '', '', '', ''))
            continue
        here = {a.split('/', 1)[1] if a.startswith('~') else a for a in ancestors(layer, name)}
        for parent in [c['super']] + c['ifaces']:
            if parent and parent.startswith(GAME) and parent not in here: rows.append(('supertype', name, '', '', '', parent))
        for kind, members in (('F', c['fields']), ('M', c['methods'])):
            for (n, d), v in members.items():
                acc, constant = v if kind == 'F' else (v, None)
                if not acc & (PUBLIC | PROTECTED) or acc & (SYNTHETIC | BRIDGE) or n == '<clinit>' or n.startswith(('access$', 'lambda$')): continue
                if kind == 'M' and n + d in OBJECT_METHODS: continue
                if n == '<init>' and c['access'] & ENUM: continue
                short = lookup(layer, name, kind, n, d, bool(acc & STATIC))
                if n == '<init>' and short and (n, d) not in layer[name]['methods']: short = 'signature' if any(m[0] == n for m in layer[name]['methods']) else 'member'
                if short == 'member' and version == '1.12.2' and kind == 'F' and acc & STATIC and d == 'L%s;' % name: short = 'produced'
                if short:
                    rows.append((short, name, kind, n, d, 'enum constant' if acc & ENUM else ''))
                elif constant is not None:
                    mine = layer[name]['fields'].get((n, d))
                    if mine and mine[1] is not None and mine[1] != constant: rows.append(('constant', name, kind, n, d, 'real %r, layer %r' % (constant, mine[1])))
    return rows


def mod_uses(folders, real, mcp, version):
    """({(class, name, descriptor): jars} for members, {class: jars}) of the game as the mods' classes name and override them."""
    members, classes = collections.defaultdict(set), collections.defaultdict(set)
    handlers = collections.defaultdict(set)
    parents, refs, seen = {}, [], set()
    for folder in folders:
        for j in glob.glob(os.path.join(folder, '**', '*.jar'), recursive=True):
            base = os.path.basename(j)
            if base in seen: continue
            seen.add(base)
            try:
                with zipfile.ZipFile(j) as z:
                    for e in z.infolist():
                        if not e.filename.endswith('.class') or e.file_size > 3000000 or e.filename.startswith(GAME + ('META-INF/',)): continue
                        try: c = parse(z.read(e))
                        except Exception: continue
                        parents[c['name']] = [c['super']] + c['ifaces']
                        for n in c['classes']:
                            if n in real: classes[n].add(base)
                        for kind, owner, n, d in c['refs']:
                            if not owner.startswith('['): refs.append((base, owner, mcp.get(n, n), d))
                        for (n, d), acc in c['methods'].items():
                            taken = re.match(r'\(L([^;]+);\)V$', d)
                            if taken and taken[1] in real: handlers[taken[1]].add(base)
                            if not acc & (PRIVATE | STATIC) and n != '<init>': refs.append((base, '^' + c['name'], mcp.get(n, n), d))
            except Exception as ex:
                print('unreadable', base, ex, file=sys.stderr)
    declares = {name: set(c['methods']) | set(c['fields']) for name, c in real.items()}
    cache = {}

    def game_owner(owner, name, override):
        key = (owner, name, override)  # name: (name, descriptor)
        if key not in cache:
            found, queue, done = None, list(parents.get(owner, ())) if override else [owner], set()
            while queue:
                n = queue.pop(0)
                if n is None or n in done: continue
                done.add(n)
                if n in real:
                    hit = next((a for a in ancestors(real, n) if name in declares.get(a, ())), None)
                    if hit: found = hit; break
                    continue
                queue += parents.get(n, ())
            cache[key] = found
        return cache[key]

    for jar, owner, n, d in refs:
        name = (n, d)
        override = owner.startswith('^')
        found = game_owner(owner.lstrip('^'), name, override)
        if found: members[found, n, d].add(jar)
    return members, classes, handlers


EVENT_ROOTS = ('cpw/mods/fml/common/eventhandler/Event', 'net/minecraftforge/fml/common/eventhandler/Event')


def constructions(classes):
    """(events of Forge, those of them that some class constructs), from parsed classes; a subclass's super() call is not a construction."""
    events = {n for n in classes if set(ancestors(classes, n)) & set(EVENT_ROOTS)}
    built = set()
    for n, c in classes.items():
        for _, owner, member, _ in c['refs']:
            if member == '<init>' and owner in events and owner not in ancestors(classes, n): built.add(owner)
    return events, built


def layer_constructs(paths, version):
    """Every class any class of the layer (shim, bridges, adapters, mixins) constructs, without the layer's prefix."""
    prefix, out = PREFIX[version], set()

    def add(b):
        if prefix.encode() not in b: return
        c = parse(b)
        mine, parent = c['name'].replace(prefix, ''), (c['super'] or '').replace(prefix, '')
        for _, owner, member, _ in c['refs']:
            if member == '<init>' and owner.startswith(prefix) and owner[len(prefix):] not in (parent, mine): out.add(owner[len(prefix):])

    for path in paths:
        if os.path.isdir(path):
            for f in glob.glob(os.path.join(path, '**', '*.class'), recursive=True):
                full = os.path.abspath(f)
                with open('\\\\?\\' + full if os.name == 'nt' else full, 'rb') as h: add(h.read())
        else:
            with zipfile.ZipFile(path) as z:
                for e in z.namelist():
                    if e.startswith(('legacyconnector', 'org/kylebeep/')) and e.endswith('.class'): add(z.read(e))
    return out


def unposted(real, layer_built, subscribed):
    """Rows for the events real Forge or the game constructs and the layer never does: a mod's handler for one never runs."""
    _, built = constructions(real)
    return [('unposted', n, '', '', '', '%d jars subscribe' % len(subscribed.get(n, ()))) for n in sorted(built - layer_built)]


def internal(name):
    return next((why for pattern, why in INTERNAL if re.match(pattern, name)), None)


def cleared(version):
    path, out = os.path.join(ROOT, 'tools', 'dev', 'real-forge', 'cleared.tsv'), {}
    if os.path.exists(path):
        for line in open(path, encoding='utf-8'):
            p = line.rstrip('\r\n').split('\t')
            if len(p) == 3 and p[0] == version: out[p[1]] = p[2]
    return out


def rank(rows, used_members, used_classes, known=()):
    """(group, jars, status, class, member, note) in the order to work on them; the internal ones one line per class."""
    out, inner = [], collections.Counter()
    for status, cls, kind, name, desc, note in rows:
        if cls in known or cls + '.' + name in known: continue
        why = internal(cls)
        jars = len(used_classes.get(cls, ())) if status in ('class', 'supertype') else len(used_members.get((cls, name, desc), ()))
        if status == 'unposted': jars = int(note.split()[0])
        if why:
            inner[cls, why, jars if status == 'class' else len(used_classes.get(cls, ()))] += 1
            continue
        member = name + (desc if kind == 'M' else ':' + desc if kind else '')
        out.append(('used' if jars else 'reachable', jars, status, cls, member, note))
    out.sort(key=lambda r: (r[0] != 'used', -r[1], r[3], r[4], r[2]))
    out += [('internal', jars, '%d rows' % n, cls, '', why) for (cls, why, jars), n in sorted(inner.items())]
    return out


def counts(ranked):
    c = collections.Counter()
    for group, _, status, *_ in ranked:
        if group != 'internal': c[status] += 1
    c['used'] = sum(1 for r in ranked if r[0] == 'used')
    return dict(sorted(c.items()))


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('version', choices=sorted(PREFIX))
    a.add_argument('universal')
    a.add_argument('layer', nargs='+')
    a.add_argument('--mappings', default=os.path.join(ROOT, 'loader/build/generated/mappings/legacyconnector/mappings'))
    a.add_argument('--mods', nargs='*', default=[])
    a.add_argument('--out')
    a.add_argument('--baseline', default=os.path.join(ROOT, 'tools', 'dev', 'real-forge', 'baseline.json'))
    a.add_argument('--check', action='store_true')
    a.add_argument('--update', action='store_true')
    a = a.parse_args()
    real, mcp = real_api(a.universal, a.version, a.mappings)
    layer = layer_api(a.layer, a.version)
    rows = compare(real, layer, a.version)
    used_members, used_classes, subscribed = mod_uses(a.mods, real, mcp, a.version)
    rows += unposted(real, layer_constructs(a.layer, a.version), subscribed)
    ranked = rank(rows, used_members, used_classes, cleared(a.version))
    now = counts(ranked)
    print(a.version, 'real classes %d, layer classes %d |' % (len(real), len(layer)), ', '.join('%s %d' % kv for kv in now.items()))
    if a.out:
        with open(a.out, 'w', encoding='utf-8', newline='\n') as f:
            f.write('# group\tmod jars\tstatus\tclass\tmember\tnote  (tools/compat/real_forge_delta.py %s; names only)\n' % a.version)
            for r in ranked: f.write('\t'.join(str(x) for x in r) + '\n')
    base = json.load(open(a.baseline, encoding='utf-8')) if os.path.exists(a.baseline) else {}
    if a.update:
        # "used" depends on the jars at hand, so it is not held
        base[a.version] = {k: v for k, v in now.items() if k != 'used'}
        with open(a.baseline, 'w', encoding='utf-8', newline='\n') as f: f.write(json.dumps(base, indent=1, sort_keys=True) + '\n')
    elif a.check:
        up = ['%s %d -> %d' % (k, base.get(a.version, {}).get(k, 0), v) for k, v in now.items() if k != 'used' and v > base.get(a.version, {}).get(k, 0)]
        if up:
            print('went up:', ', '.join(up))
            sys.exit(1)


if __name__ == '__main__':
    main()
