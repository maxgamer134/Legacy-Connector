#!/usr/bin/env python3
"""Who posts a legacy Forge/FML event: the original game against the layer, ranked by the jars that subscribe.

  event_audit.py 1.12.2 --vanilla <dir with client jar, Forge universal and binpatches> --mappings <mcp csv dir> --mods <jar dir>
    [--min 10] [--event PlayerEvent$BreakSpeed]

For each event class that at least --min jars subscribe to: the methods of the original that construct it (a constructor inside an
event helper such as ForgeEventFactory is replaced by the helper's callers) and the files of the layer that construct it. It finds
the places; whether they agree in time, side, cancelling and state is read from them (verdicts: tools/dev/event-audit.tsv).
"""
import argparse, collections, glob, os, re, sys, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import shim_answers, shim_bodies

ROOT = shim_answers.ROOT
BUS = {'1.7.10': b'cpw/mods/fml/common/eventhandler/SubscribeEvent', '1.12.2': b'net/minecraftforge/fml/common/eventhandler/SubscribeEvent'}
HELPERS = ('ForgeHooks', 'ForgeEventFactory', 'FMLCommonHandler', 'EventFactory', 'ForgeHooksClient', 'FMLClientHandler')
EVENT = re.compile(r'\(L((?:net/minecraftforge|cpw/mods/fml)/[\w/$]*Event[\w$]*);\)V')


def subscribers(folder, version):
    """{event class: set of jars with a method taking it, in a class that uses the version's SubscribeEvent}"""
    out = collections.defaultdict(set)
    for jar in glob.glob(os.path.join(folder, '*.jar')):
        try:
            with zipfile.ZipFile(jar) as z:
                for e in z.infolist():
                    if not e.filename.endswith('.class') or e.file_size > 3000000 or e.filename.startswith(('net/minecraft', 'cpw/')): continue
                    b = z.read(e)
                    if BUS[version] not in b: continue
                    for _, desc in shim_answers.Class(b).methods:
                        m = EVENT.match(desc)
                        if m: out[m[1]].add(os.path.basename(jar))
        except Exception as ex:  # a jar the zip module or the class reader cannot take
            print('skipped %s: %s' % (os.path.basename(jar), ex), file=sys.stderr)
    return out


def index(game):
    """(constructed event simple name -> {(class, method)}, (class simple, method) -> {(class, method) that calls it})"""
    built, calls = collections.defaultdict(set), collections.defaultdict(set)
    for name, (cls, methods) in game.classes.items():
        if not name.startswith(('net/minecraft', 'cpw/')): continue
        simple = name.split('/')[-1]
        for (m, d), (acc, code) in methods.items():
            if not code: continue
            here = (simple, game.mcp.get(m, m))
            for line in shim_bodies.listing(code, cls.pool, lambda kind, owner, n, desc: game.name(kind, owner, n, desc)):
                s = line.strip()
                if s.startswith('super ') and s.endswith('.<init>()'):
                    target = s[6:-len('.<init>()')]
                    if 'Event' in target and not (m == '<init>' and 'Event' in simple): built[target].add(here)  # not a subclass's super() call
                elif s.endswith('()'):
                    target = s.split(' ')[-1][:-2]
                    if target.split('.')[0] in HELPERS: calls[tuple(target.rsplit('.', 1))].add(here)
    return built, calls


def sites(event, built, calls):
    """The places of the original that post the event, helpers replaced by who calls them."""
    out = set()
    for owner, method in built.get(event, ()):
        if owner not in HELPERS:
            out.add('%s.%s' % (owner, method))
            continue
        todo, seen = [(owner, method)], set()
        while todo:
            h = todo.pop()
            if h in seen: continue
            seen.add(h)
            callers = calls.get(h, ())
            if not callers: out.add('%s.%s (no caller)' % h)
            for c in callers:
                if c[0] in HELPERS: todo.append(c)
                else: out.add('%s.%s<-%s.%s' % (c + h))
    return sorted(out)


def layer(version):
    """[(relative path, text)] of the version's shim and bridges, and the shared core."""
    tag = 'v' + version.replace('.', '_')
    out = []
    for base in ('src/main/java/legacyconnector/' + tag, 'src/main/java/org/kylebeep/legacyconnector/' + tag,
                 'src/main/java/org/kylebeep/legacyconnector/core'):
        for dirpath, _, files in os.walk(os.path.join(ROOT, base)):
            for f in files:
                if f.endswith('.java'):
                    p = os.path.join(dirpath, f)
                    out.append((os.path.relpath(p, ROOT).replace(os.sep, '/'), open(p, encoding='utf-8').read()))
    return out


def ours(event, sources):
    parts = event.split('$')
    pattern = re.compile(r'\bnew\s+(?:[\w.]+\.)?' + r'\.'.join(re.escape(p) for p in parts) + r'\s*(?:<[^>]*>)?\(')
    short = re.compile(r'\bnew\s+' + re.escape(parts[-1]) + r'\s*(?:<[^>]*>)?\(')
    out = []
    for path, text in sources:
        found = [m.start() for m in pattern.finditer(text)]
        if len(parts) > 1 and parts[0].split('.')[-1] in text: found += [m.start() for m in short.finditer(text)]
        for at in sorted(set(found)):
            out.append('%s:%d' % (path.split('/')[-1], text.count('\n', 0, at) + 1))
    return out


def show(game, wanted):
    """The instructions of the original's Class.method (MCP names, simple class name)."""
    simple, method = wanted.rsplit('.', 1)
    for name, (cls, methods) in game.classes.items():
        if name.split('/')[-1] != simple: continue
        for (m, d), (_, code) in methods.items():
            if game.mcp.get(m, m) != method or not code: continue
            print('==== %s.%s %s' % (name, method, d))
            for line in shim_bodies.listing(code, cls.pool, game.name): print(line)


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('version', choices=['1.7.10', '1.12.2'])
    for o in ('--vanilla', '--mappings', '--mods'): a.add_argument(o, required=True)
    a.add_argument('--min', type=int, default=10); a.add_argument('--event'); a.add_argument('--show', help='Class.method,... of the original')
    a = a.parse_args()
    if a.show:
        game = shim_bodies.Game(a.version, a.vanilla, a.mappings)
        for wanted in a.show.split(','): show(game, wanted)
        return
    subs = subscribers(a.mods, a.version)
    game = shim_bodies.Game(a.version, a.vanilla, a.mappings)
    built, calls = index(game)
    sources = layer(a.version)
    for name, jars in sorted(subs.items(), key=lambda kv: (-len(kv[1]), kv[0])):
        event = name.split('/')[-1]
        if a.event and event != a.event or not a.event and len(jars) < a.min: continue
        print('%s\t%d\n  original: %s\n  layer: %s' % (event, len(jars), '; '.join(sites(event, built, calls)) or '-', '; '.join(ours(event, sources)) or '-'))


if __name__ == '__main__': main()
