#!/usr/bin/env python3
"""Pairs the original body of an old game method with the shim's, most used by mods first (no game, no Gradle).

shim_answers.py finds shim methods that look at less than the original did. A method that does something can still do the wrong thing: a value asked
without the stack, a missing delay, a sound heard by the wrong players, a side check, events in another order. Only reading the two bodies finds that.
The original is read as in shim_answers.py (the user's own copies of the game and Forge) and printed as a short listing with MCP names; the shim side is
its source. Members already compared are listed in shim-bodies-reviewed.tsv beside this file and left out.

  python -I tools/dev/shim_bodies.py 1.7.10 --vanilla <run dir>/.legacyconnector/vanilla --mappings <mappings folder> --mods <folder with jars>
      --classes World,Entity,ItemStack [--top 40] [--skip 0]     the ranked members and both bodies
      --list                                                     the ranking only
      --show World.playSoundEffect,Entity.setFire                these members, reviewed or not (--classes all: every class)
      --all                                                      reviewed members too

The mappings folder holds <version>/methods.csv and fields.csv (in the loader jar under legacyconnector/mappings).

1.4.7 has no shim of its own: its mods run on the 1.7.10 shim behind forward tables. The tool shows the members whose body differs from 1.7.10's (the
vanilla folder needs client-1.4.7.jar and client-1.7.10.jar, no Forge), with the lines only one of the two has, the row of forward/ that translates the
call and the shim's source. Usage is counted by SRG id, so 1.5.2 and 1.6.4 jars count too. No --classes: every class.
b1.7.3 reads client-b1.7.3.jar and <mappings>/b1.7.3/official-named.tsv. Its jars name the game by its obfuscated names.
Listing: p0 is this; p1.. are parameters by slot; L<n> are jump targets.
"""
import argparse, collections, csv, glob, io, os, re, struct, sys, zipfile

sys.path.append(os.path.dirname(os.path.abspath(__file__)))
import shim_answers

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
REVIEWED = os.path.join(HERE, 'shim-bodies-reviewed.tsv')
VERDICTS = ('ok', 'differs', 'fixed')
VERSIONS = ('1.4.7', '1.7.10', '1.12.2', 'b1.7.3')
SHIMS = {'1.4.7': 'v1_7_10', 'b1.7.3': 'vb1_7_3'}
JUMPS = {153: 'if==0', 154: 'if!=0', 155: 'if<0', 156: 'if>=0', 157: 'if>0', 158: 'if<=0', 159: 'if==', 160: 'if!=', 161: 'if<', 162: 'if>=', 163: 'if>',
         164: 'if<=', 165: 'if==', 166: 'if!=', 167: 'goto', 198: 'ifnull', 199: 'ifnonnull'}
MATH = {**{96 + i: '+' for i in range(4)}, **{100 + i: '-' for i in range(4)}, **{104 + i: '*' for i in range(4)}, **{108 + i: '/' for i in range(4)},
        **{112 + i: '%' for i in range(4)}, **{116 + i: 'neg' for i in range(4)}, 120: '<<', 122: '>>', 126: '&', 128: '|', 130: '^'}


def reviewed(path, version):
    """{Class.method/parameters: (verdict, note)} of one version"""
    out = {}
    if not os.path.exists(path): return out
    for n, line in enumerate(open(path, encoding='utf-8'), 1):
        if not line.strip() or line.startswith('#'): continue
        p = line.rstrip('\r\n').split('\t')
        if len(p) != 4 or p[0] not in VERSIONS or not re.match(r'[\w$]+\.[\w$<>]+/\d+$', p[1]) or p[2] not in VERDICTS:
            raise SystemExit('%s:%d: version, Class.method/parameters, %s, note' % (path, n, '|'.join(VERDICTS)))
        if p[0] == version: out[p[1]] = (p[2], p[3])
    return out


def listing(code, pool, member=lambda kind, owner, name, desc: owner + '.' + name):
    """The instructions that say what a body does, one per line. {@code member} names a referenced method or field."""
    out, targets, i = [], set(), 0

    def ref(k):
        r = pool[k]
        nt = pool[r[2]]
        return r[0], pool[pool[r[1]][1]], pool[nt[1]], pool[nt[2]]

    while i < len(code):
        op, text = code[i], None
        if op == 170:
            j = i + 4 - i % 4; default, lo, hi = struct.unpack_from('>iii', code, j); size = j + 12 + 4 * (hi - lo + 1) - i
            goes = {lo + k: i + struct.unpack_from('>i', code, j + 12 + 4 * k)[0] for k in range(hi - lo + 1)}
            targets.update(goes.values()); targets.add(i + default)
            text = 'switch ' + ' '.join('%d:L%d' % kv for kv in goes.items()) + ' else L%d' % (i + default)
        elif op == 171:
            j = i + 4 - i % 4; default, n = struct.unpack_from('>ii', code, j); size = j + 8 + 8 * n - i
            goes = {struct.unpack_from('>i', code, j + 8 + 8 * k)[0]: i + struct.unpack_from('>i', code, j + 12 + 8 * k)[0] for k in range(n)}
            targets.update(goes.values()); targets.add(i + default)
            text = 'switch ' + ' '.join('%d:L%d' % kv for kv in goes.items()) + ' else L%d' % (i + default)
        elif op == 196:
            size = 6 if code[i + 1] == 132 else 4
        else:
            size = shim_answers.LEN[op]
        if op == 1: text = 'null'
        elif 2 <= op <= 15: text = str([-1, 0, 1, 2, 3, 4, 5, 0, 1, 0, 1, 2, 0, 1][op - 2])
        elif op == 16: text = str(struct.unpack('b', code[i + 1:i + 2])[0])
        elif op == 17: text = str(struct.unpack_from('>h', code, i + 1)[0])
        elif op in (18, 19, 20):
            v = pool[code[i + 1] if op == 18 else struct.unpack_from('>H', code, i + 1)[0]]
            text = ('class ' if v[0] == 7 else 'string ') + repr(pool[v[1]]) if isinstance(v, tuple) else '%g' % v
        elif 21 <= op <= 25: text = 'p%d' % code[i + 1]
        elif 26 <= op <= 45: text = 'p%d' % ((op - 26) % 4)
        elif 54 <= op <= 58: text = '=p%d' % code[i + 1]
        elif 59 <= op <= 78: text = '=p%d' % ((op - 59) % 4)
        elif op == 132: text = 'p%d += %d' % (code[i + 1], struct.unpack('b', code[i + 2:i + 3])[0])
        elif op in MATH: text = MATH[op]
        elif op in JUMPS or op in (200, 201):
            to = i + struct.unpack_from('>i' if op >= 200 else '>h', code, i + 1)[0]
            targets.add(to); text = '%s L%d' % (JUMPS.get(op, 'goto'), to)
        elif 172 <= op <= 177: text = 'return'
        elif 178 <= op <= 185:
            kind, owner, name, desc = ref(struct.unpack_from('>H', code, i + 1)[0])
            what = member('F' if kind == 9 else 'M', owner, name, desc)
            text = {178: 'get ', 179: 'put ', 180: 'get ', 181: 'put ', 182: '', 183: 'super ', 184: 'static ', 185: ''}[op] + what + ('' if kind == 9 else '()')
        elif op in (187, 192, 193):
            v = pool[struct.unpack_from('>H', code, i + 1)[0]]
            text = {187: 'new ', 192: 'cast ', 193: 'instanceof '}[op] + pool[v[1]].split('/')[-1]
        elif 46 <= op <= 53: text = '[get]'
        elif 79 <= op <= 86: text = '[put]'
        elif op == 190: text = 'length'
        elif op == 191: text = 'throw'
        if text is not None: out.append((i, text))
        i += size
    lines, waiting = [], sorted(targets)
    for at, text in out:
        while waiting and waiting[0] <= at: lines.append('L%d:' % waiting.pop(0))
        lines.append('  ' + text)
    lines += ['L%d:' % t for t in waiting]
    return lines


def join(lines, width=150):
    """The listing with several instructions to a line."""
    out, cur = [], ''
    for line in lines:
        if line.endswith(':') and not line.startswith(' '):
            if cur: out.append(cur)
            cur = line
            continue
        s = line.strip()
        if cur and len(cur) + len(s) + 3 > width: out.append(cur); cur = ''
        cur = cur + '; ' + s if cur else '  ' + s
    if cur: out.append(cur)
    return out


def source_methods(text, names, count, limit=60):
    """The declarations in a Java source of a method called one of {@code names} with {@code count} parameters, each with its body."""
    out = []
    for name in names:
        for m in re.finditer(r'^[ \t]+(?:@[\w.]+(?:\([^)\n]*\))?\s+)*(?:(?:public|protected|private|static|final|synchronized|default|abstract|native)\s+)*[\w$<][\w$.<>\[\], ?]*?\s+'
                             + re.escape(name) + r'\s*\(', text, re.M):
            if re.search(r'\b(return|new|else|throw)\s+\w', m.group()): continue
            i, depth, commas, any_ = m.end(), 1, 0, False
            while i < len(text) and depth:
                c = text[i]
                if c in '(<': depth += 1
                elif c in ')>': depth -= 1
                elif c == ',' and depth == 1: commas += 1
                if depth and not c.isspace(): any_ = True
                i += 1
            if (commas + 1 if any_ else 0) != count: continue
            brace, semi = text.find('{', i), text.find(';', i)
            if brace < 0 or 0 <= semi < brace:
                out.append(text[m.start():semi + 1]); continue
            depth, j = 0, brace
            while j < len(text):
                c = text[j]
                if c in '"\'':
                    j += 1
                    while j < len(text) and text[j] != c: j += 2 if text[j] == '\\' else 1
                elif text.startswith('//', j): j = text.find('\n', j)
                elif text.startswith('/*', j): j = text.find('*/', j) + 1
                elif c == '{': depth += 1
                elif c == '}':
                    depth -= 1
                    if not depth: break
                j += 1
            lines = text[m.start():j + 1].split('\n')
            out.append('\n'.join(lines[:limit] + (['    ... %d more lines' % (len(lines) - limit)] if len(lines) > limit else [])))
    return out


class Game:
    """The originals with their names."""

    def __init__(self, version, vanilla, mappings):
        self.version = version
        self.names, self.members = {}, {}
        for line in open(os.path.join(ROOT, 'loader/src/main/resources/legacyconnector/legacy', version, 'notch.txt'), encoding='utf-8'):
            p = line.split()
            if p[0] == 'C': self.names[p[1]] = p[2]
            elif p[0] == 'M': self.members['M', p[1], p[2], p[3]] = p[4]
            elif p[0] == 'F': self.members['F', p[1], p[2]] = p[3]
        self.mcp = {}
        for f in ('fallback-methods.csv', 'fallback-fields.csv', 'methods.csv', 'fields.csv'):
            path = os.path.join(mappings, version, f)
            if os.path.exists(path):
                for r in csv.reader(open(path, encoding='utf-8')):
                    if len(r) > 1: self.mcp[r[0]] = r[1]
        self.classes = shim_answers.originals(vanilla, version, None)
        # Forge's own classes come with the obfuscated names of the game in their descriptors; mods call them by the names
        ren = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + self.names.get(m[1], m[1]) + ';', d)
        for key, (cls, methods) in list(self.classes.items()):
            self.classes[key] = (cls, {(n, ren(d)): v for (n, d), v in methods.items()})
            cls.srg_super = self.names.get(cls.srg_super, cls.srg_super)

    def calls(self, mods, declared):
        """{(class, member, descriptor): jars}"""
        return shim_answers.callers(mods, {(m, d) for _, m, d in declared})

    def name(self, kind, owner, name, desc):
        """"Class.member" of a reference in an original body, by the class that declares it."""
        start = self.names.get(owner, owner)
        seen, todo = set(), [start]
        while todo:
            c = todo.pop(0)
            if c in seen or c not in self.classes: continue
            seen.add(c)
            cls = self.classes[c][0]
            key = (kind, cls.name, name, desc) if kind == 'M' else (kind, cls.name, name)
            srg = self.members.get(key)
            if srg:
                name = self.mcp.get(srg, srg)
                break
            todo += [self.names.get(i, i) for i in cls.interfaces] + [cls.srg_super]
        return start.split('/')[-1] + '.' + self.mcp.get(name, name)

    def find(self, simple):
        """The class of a simple name."""
        found = sorted((c for c in self.classes if c.split('/')[-1] == simple), key=lambda c: (not c.startswith('net/minecraft/'), len(c)))
        if not found: raise SystemExit('no class ' + simple)
        return found[0]

    def chain(self, c):
        while c in self.classes:
            yield c
            c = self.classes[c][0].srg_super


class Beta(Game):
    """Beta 1.7.3: no SRG ids; the loader's table names each member by its obfuscated owner, name and descriptor."""

    def __init__(self, vanilla, mappings):
        self.version, self.names, self.members, self.mcp = 'b1.7.3', {}, {}, {}
        for line in open(os.path.join(mappings, 'b1.7.3', 'official-named.tsv'), encoding='utf-8'):
            p = line.rstrip('\r\n').split('\t')
            if len(p) < 4 or p[1] != 'c': continue
            if p[0] == 'C': self.names[p[2]] = p[3]
            elif p[0] == 'M': self.members['M', p[2], p[3], p[4]] = p[5]
            elif p[0] == 'F': self.members['F', p[2], p[3]] = p[5]
        ren = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + self.names.get(m[1], m[1]) + ';', d)
        self.classes, self.official = {}, {}
        with zipfile.ZipFile(os.path.join(vanilla, 'client-b1.7.3.jar')) as z:
            raw = [shim_answers.Class(z.read(e)) for e in z.namelist() if e.endswith('.class')]
        for c in raw: c.srg_super = self.names.get(c.super, c.super)
        for c in raw: self.classes[self.names.get(c.name, c.name)] = (c, {})
        for name, (c, methods) in self.classes.items():
            for (n, d), v in c.methods.items():
                key = self.member(name, n, d), ren(d)
                methods[key] = v
                self.official.setdefault((n, d), key)

    def member(self, owner, n, d):
        return self.name('M', owner, n, d).split('.')[-1]

    def calls(self, mods, declared):
        found, out = shim_answers.callers(mods, set(self.official), self.names), collections.defaultdict(set)
        for (owner, n, d), who in found.items():
            owner = self.names.get(owner, owner)
            if owner in self.classes: out[owner, self.member(owner, n, d), self.official[n, d][1]] |= who
        return out


def plain(path):
    """{class: Class} of a jar"""
    with zipfile.ZipFile(path) as z: return {c.name: c for c in (shim_answers.Class(z.read(e)) for e in z.namelist() if e.endswith('.class'))}


class Older(Game):
    """1.4.7 beside 1.7.10: the same SRG ids, so a member is paired by its id."""

    def __init__(self, vanilla, mappings, version='1.4.7'):
        self.version, self.names, self.members, self.mcp = version, {}, {}, {}
        for line in open(os.path.join(ROOT, 'loader/src/main/resources/legacyconnector/legacy', version, 'notch.txt'), encoding='utf-8'):
            p = line.split()
            if p[0] == 'C': self.names[p[1]] = p[2]
            elif p[0] == 'M': self.members['M', p[1], p[2], p[3]] = p[4]
            elif p[0] == 'F': self.members['F', p[1], p[2]] = p[3]
        for v in ('1.4.7', '1.7.10'):
            for f in ('fallback-methods.csv', 'fallback-fields.csv', 'methods.csv', 'fields.csv'):
                path = os.path.join(mappings, v, f)
                if os.path.exists(path):
                    for r in csv.reader(open(path, encoding='utf-8')):
                        if len(r) > 1: self.mcp[r[0]] = r[1]
        self.classes = {}
        for c in plain(os.path.join(vanilla, 'client-%s.jar' % version)).values():
            c.srg_super = self.names.get(c.super, c.super)
            self.classes[self.names.get(c.name, c.name)] = (c, {})
        ren = lambda d: re.sub(r'L([^;]+);', lambda m: 'L' + self.names.get(m[1], m[1]) + ';', d)
        self.bodies = {}
        for name, (c, methods) in self.classes.items():
            for (n, d), v in c.methods.items():
                srg = self.members.get(('M', c.name, n, d))
                if not srg: continue
                methods[srg, ren(d)] = v
                if v[1]: self.bodies.setdefault(srg, {})[name] = [x.strip() for x in listing(v[1], c.pool, self.short)]

    def short(self, kind, owner, name, desc):
        return self.name(kind, owner, name, desc).split('.')[-1]


NOISE = re.compile(r'^(L\d+:|goto|if\S* L\d+|return|=?p\d+$|cast |new |super <init>|\[get\]$|get \S*(blockID|itemID|blocksList|itemsList)$)')


def only(a, b):
    """What the listing {@code a} does that {@code b} does not, without the jumps, locals and id lookups."""
    count = lambda l: collections.Counter(x for x in l if not NOISE.match(x))
    return list((count(a) - count(b)).elements())


def forward_rows(srg, name):
    out = []
    for path in sorted(glob.glob(os.path.join(ROOT, 'loader/src/main/resources/legacyconnector/forward', '1.[456].*', '*.tsv'))):
        for line in open(path, encoding='utf-8'):
            if not line.startswith('#') and (name in line.split('\t') or srg in line.split('\t')): out.append(path.replace(os.sep, '/').split('forward/')[1] + ': ' + line.strip())
    return out


def heir(game, cls, bodies):
    """The class of {@code bodies} that has the member today: the same one, wherever it moved to, or the superclass that took it (EntityLiving to
    EntityLivingBase); None: neither."""
    simple = cls.split('/')[-1]
    today = next((k for k in game.classes if k.split('/')[-1] == simple), cls)
    return next((k for k in bodies if k.split('/')[-1] == simple), None) or next((c for c in game.chain(today) if c in bodies), None)


def older(a):
    """The members of 1.4.7 whose body differs from 1.7.10's."""
    old, new = Older(a.vanilla, a.mappings), Older(a.vanilla, a.mappings, '1.7.10')
    used = collections.defaultdict(set)
    for j in glob.glob(os.path.join(a.mods, '**', '*'), recursive=True):
        if not j.lower().endswith(('.jar', '.zip')): continue
        try:
            with zipfile.ZipFile(j) as z:
                for e in z.namelist():
                    if e.endswith('.class'):
                        for i in re.findall(rb'func_\d+_[A-Za-z]+_?', z.read(e)): used[i.decode()].add(j)
        except Exception as ex: print('unreadable', j, ex, file=sys.stderr)
    sources = collections.defaultdict(list)
    for path in glob.glob(os.path.join(ROOT, 'src/main/java/legacyconnector/v1_7_10/net/minecraft/**/*.java'), recursive=True): sources[os.path.basename(path)[:-5]].append(path)
    done, rows = reviewed(a.reviewed, '1.4.7'), []
    classes, asked = set((a.classes or '').split(',')) - {''}, set((a.show or '').split(',')) - {''}
    for cls, (c, methods) in old.classes.items():
        simple = cls.split('/')[-1]
        for srg, desc in methods:
            mine, theirs = old.bodies.get(srg, {}).get(cls), new.bodies.get(srg)
            if not mine or not theirs and not asked: continue
            now = heir(new, cls, theirs or {})
            other = theirs[now] if now else None
            if other is None:
                if not asked: continue
                other = [] # gone or moved since
            gone, came = only(mine, other), only(other, mine)
            key = '%s.%s/%d' % (simple, old.mcp.get(srg, srg), len(shim_answers.params(desc)))
            if asked and not {key, key.split('/')[0]} & asked or classes and simple not in classes: continue
            if not asked and (not gone and not came or key in done and not a.all): continue
            rows.append((-len(used[srg]), key, srg, desc, mine, gone, came, (now or cls).split('/')[-1]))
    rows.sort()
    for n, key, srg, desc, mine, gone, came, now in rows[a.skip:a.skip + a.top]:
        print(key, ' %d jars' % -n)
        if a.list: continue
        print('  only 1.4.7: ' + '; '.join(gone)); print('  only 1.7.10: ' + '; '.join(came))
        for line in join(mine): print('    ' + line)
        name = old.mcp.get(srg, srg)
        for row in forward_rows(srg, name): print('  row ' + row)
        for path in sources[now]:
            for body in source_methods(open(path, encoding='utf-8').read(), dict.fromkeys((name, srg)), len(shim_answers.params(desc))): print(body)


def shim_source(version, cls):
    path = os.path.join(ROOT, 'src/main/java/legacyconnector', SHIMS.get(version, 'v' + version.replace('.', '_')), cls.split('$')[0] + '.java')
    return open(path, encoding='utf-8').read() if os.path.exists(path) else None


def show(game, cls, member, header):
    srg, desc = member
    code_of = game.classes[cls][1][member]
    access, code = code_of
    name = game.mcp.get(srg, srg)
    print('=' * 8, header)
    print('original %s%s' % ('static ' if access & 8 else '', desc.replace('net/minecraft/', '').replace('net/minecraftforge/', 'forge/')))
    if code:
        for line in join(listing(code, game.classes[cls][0].pool, game.name)): print(line)
    else:
        print('  abstract')
    count = len(shim_answers.params(desc))
    for c in game.chain(cls):
        text = shim_source(game.version, c)
        found = source_methods(text, dict.fromkeys((name, srg)), count) if text else []
        if found:
            print('shim %s' % c.split('/')[-1] + ('' if c == cls else ' (inherited: the shim has none in %s)' % cls.split('/')[-1]))
            for body in found: print(body)
            return
    print('shim: none')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('version', choices=VERSIONS)
    for o in ('--vanilla', '--mappings', '--mods'): a.add_argument(o, required=True)
    a.add_argument('--classes'); a.add_argument('--show'); a.add_argument('--top', type=int, default=40); a.add_argument('--skip', type=int, default=0)
    a.add_argument('--list', action='store_true'); a.add_argument('--all', action='store_true'); a.add_argument('--reviewed', default=REVIEWED)
    a = a.parse_args()
    if not a.classes and not a.show and a.version != '1.4.7': raise SystemExit('--classes or --show')
    sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    if a.version == '1.4.7': return older(a)
    game = Beta(a.vanilla, a.mappings) if a.version == 'b1.7.3' else Game(a.version, a.vanilla, a.mappings)
    done = reviewed(a.reviewed, a.version)
    wanted = list(game.classes) if a.classes == 'all' else [game.find(c) for c in (a.classes or ','.join(s.split('.')[0] for s in a.show.split(','))).split(',')]
    declared = {}
    for cls in wanted:
        for (m, d), (acc, code) in game.classes[cls][1].items():
            if not m.startswith('<') and not acc & 0x1002: declared[cls, m, d] = acc
    calls = game.calls(a.mods, declared)
    jars = collections.defaultdict(set)
    for (owner, m, d), who in calls.items():
        found = next((c for c in game.chain(owner) if (m, d) in game.classes[c][1]), None)
        if found: jars[found, m, d] |= who
    rows = sorted(declared, key=lambda k: (-len(jars[k]), k))
    key = lambda k: '%s.%s/%d' % (k[0].split('/')[-1], game.mcp.get(k[1], k[1]), len(shim_answers.params(k[2])))
    if a.show:
        asked = set(a.show.split(','))
        rows = [k for k in rows if key(k).split('/')[0] in asked or key(k) in asked]
    elif not a.all:
        rows = [k for k in rows if key(k) not in done]
    for k in rows[a.skip:a.skip + a.top]:
        header = '%s  %d jars' % (key(k), len(jars[k])) + ('  [%s: %s]' % done[key(k)] if key(k) in done else '')
        if a.list: print(header)
        else: show(game, k[0], (k[1], k[2]), header)


if __name__ == '__main__': main()
