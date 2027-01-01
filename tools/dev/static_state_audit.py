#!/usr/bin/env python3
"""Static-state audit: lists static fields of the layer whose type or name suggests per-world state.

State that survives a server stop in the same JVM (single player: quit to title, open another world) and still
references objects of the old world is a defect class (#113). This scanner reads the sources (no build needed) and writes
tools/dev/agent-tasks/static-state-audit.tsv with one row per candidate field:

  class, field, type, category, lifecycle, cleared-where

category   what the type or name says the field may hold (level, server, registry, blockentity, entity, player, storage,
           scoreboard, recipe, scheduler, itemstack, dimension-map, cache); "?" marks name-only matches
lifecycle  weak (weak keys/values: dies with its referent), cleared (some code clears/reassigns it), consumed (a map or list whose
           entries hold a world, level, server, entity or block entity, and which only ever loses single entries: what never comes for
           its entry stays, and with it the closed world, #744), thread-keeps (a plain ThreadLocal that can hold a world, entity, chunk,
           registries, a generator or a closure, and that some method sets without taking it back in a finally: only its own thread can clear
           it, and an idle worker thread never comes back to it; a reset hook, a generation counter or remove() elsewhere does not help, so
           such a row also replaces a reviewed verdict other than `thread`), world-local (core.WorldLocal: dropped for every thread when the
           server stops), none (never cleared)
cleared-where  files:lines where the field is cleared, reset or reassigned null/new, plus the lifecycle hooks of the owner file

Usage: python tools/dev/static_state_audit.py [--summary] [--check] [--out FILE] [--locals-out FILE]
Singleton-owned rows are candidates reached through declared source types of named or constructed static roots,
and their directly constructed instance fields. They require an explicit field-level disposition in --check mode.
Review `none`, `consumed` and `thread-keeps` rows by hand (`thread`: looked at, and no thread that outlives the world keeps anything); add a justified entry to tools/dev/agent-tasks/static-state-reviewed.tsv
(class<TAB>field<TAB>verdict<TAB>reason) to record a world-independent field (shown as verdict in the TSV).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os
import re
import sys
from functools import lru_cache
from collections import Counter, defaultdict

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SRC_DIRS = [os.path.join(ROOT, "src", "main", "java", "org", "kylebeep", "legacyconnector"),
            os.path.join(ROOT, "src", "main", "java", "legacyconnector")]
REVIEWED = os.path.join(ROOT, "tools", "dev", "agent-tasks", "static-state-reviewed.tsv")
OUT = os.path.join(ROOT, "tools", "dev", "agent-tasks", "static-state-audit.tsv")

TYPE_CATS = [
    ("level", r"\b(ServerLevel|ClientLevel|Level|LevelAccessor|LevelReader|WorldServer|WorldClient|World|IBlockAccess|WorldProvider|DimensionType|ChunkAccess|LevelChunk|Chunk|IChunkProvider|ChunkProvider\w*|WorldGenLevel|WorldGenRegion)\b"),
    ("server", r"\b(MinecraftServer|IntegratedServer|PlayerList|ServerLifecycle\w*)\b"),
    ("registry", r"\b(RegistryAccess|HolderLookup\w*|Holder|HolderSet|Registry|Enchantment\w*|Biome|DamageType|DamageSource|Structure|ConfiguredFeature|PlacedFeature|TrimMaterial|TrimPattern|BannerPattern|JukeboxSong|PaintingVariant|TagKey|LootTable|ResourceManager|ReloadableServerResources|RecipeManager|ServerAdvancementManager)\b"),
    ("blockentity", r"\b(BlockEntity|TileEntity|LegacyBlockEntity)\b"),
    ("entity", r"\b(Entity|LivingEntity|EntityLivingBase|EntityPlayer\w*|Mob)\b"),
    ("player", r"\b(Player|ServerPlayer|LocalPlayer|EntityPlayerMP|GameProfile)\b"),
    ("storage", r"\b(SavedData|WorldSavedData|MapStorage|DimensionDataStorage|ISaveHandler|SaveHandler|MapData)\b"),
    ("scoreboard", r"\b(Scoreboard|Team|PlayerTeam|ScorePlayerTeam|Objective|ScoreObjective)\b"),
    ("recipe", r"\b(RecipeManager|RecipeHolder|Recipe|IRecipe)\b"),
    ("scheduler", r"\b(LevelTicks|ScheduledTick|TickNextTickData|TickPriority|TickingBlockEntity|ServerTickList|TickScheduler)\b"),
    ("itemstack", r"\b(ItemStack)\b"),
]
NAME_CATS = [
    ("dimension-map", r"(?i)(^|_)(by)?(dim|dimension)s?($|_|[A-Z])|dimId|perDim|dimensions"),
    ("level", r"(?i)\b(world|level)s?\b|(^|_)(WORLD|LEVEL)S?($|_)|(world|level)s?[A-Z_]|[a-z](World|Level)s?$"),
    ("server", r"(?i)(^|_)server(s)?($|_)|^server|Server$"),
    ("player", r"(?i)players?"),
    ("scheduler", r"(?i)(pending|queue|queued|scheduled|deferred|tick(s|ing)?(Queue|List)?|todo|backlog)"),
    ("cache", r"(?i)cache|memo|registry|holder|lookup"),
]
MUTABLE_TYPE = re.compile(r"\b(Map|HashMap|IdentityHashMap|WeakHashMap|ConcurrentHashMap|ConcurrentMap|LinkedHashMap|TreeMap|List|ArrayList|LinkedList|Set|HashSet|"
                          r"LinkedHashSet|TreeSet|Queue|Deque|ArrayDeque|ConcurrentLinkedQueue|ConcurrentLinkedDeque|CopyOnWriteArrayList|BlockingQueue|PriorityQueue|"
                          r"Collection|ThreadLocal|WorldLocal|AtomicReference|WeakReference|SoftReference|Cache|LoadingCache|Long2ObjectMap\w*|Int2ObjectMap\w*|Object2\w+Map\w*|"
                          r"Long2\w+Map\w*|Int2\w+Map\w*|\w*Multimap|\w*BiMap|Table|BitSet|\w+\[\])\b")
IMMUTABLE_TYPE = re.compile(r"^(int|long|short|byte|boolean|char|float|double|String|Pattern|Logger|Gson|Random|Method|Field|Class(<.*>)?|Constructor(<.*>)?|MethodHandle|VarHandle|"
                            r"Identifier|ResourceLocation|AtomicInteger|AtomicLong|AtomicBoolean|Lock|ReentrantLock|ReadWriteLock|Object|UUID|Path|File|Charset|DecimalFormat|Codec<.*>|MapCodec<.*>|"
                            r"StreamCodec<.*>|Direction|RandomSource|Unsafe|Throwable)$")

FIELD_RE = re.compile(r"^\s*((?:(?:public|private|protected|static|final|volatile|transient)\s+)+)([\w.<>,?\[\]& ]+?)\s+([\w$]+)\s*(=|;)")
JAVA_TOKEN = re.compile(r'//[^\n]*|/\*[\s\S]*?\*/|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[{}]')
CLASS_HEAD = re.compile(r"\b(?:class|enum|interface|record)\s+([\w$]+)(?=\s|[<{(])")
MODIFIERS = re.compile(r"^(?:(?:public|private|protected|static|final|volatile|transient)\s+)*")
INSTANCE_FIELD = re.compile(r"^([\w$.][\w$.<>,?\[\]& ]*?)\s+([\w$]+(?:\s*,\s*[\w$]+)*)\s*(=|;)")
GEN_RE = re.compile(r"<(.*)>")
RECORD_RE = re.compile(r"\brecord\s+(\w+)\s*(?:<[^>]*>)?\s*\(([^)]*)\)")
NESTED_RE = re.compile(r"\bclass\s+(\w+)[^{;]*\{(.*?)\n    \}", re.S)
# what keeps a closed world in memory when an entry of a static collection holds it
HOLDS_WORLD = re.compile(r"\b(World|WorldServer|WorldClient|Level|ServerLevel|ClientLevel|LevelAccessor|WorldGenLevel|WorldGenRegion|MinecraftServer|IntegratedServer|"
                         r"Entity|LivingEntity|EntityLivingBase|EntityPlayer\w*|Mob|Player|ServerPlayer|BlockEntity|TileEntity|LevelChunk|ChunkAccess|Chunk)\b")
# a point where everything (or everything of one level) goes, as opposed to one entry
WHOLE_CLEAR = r"\s*(::\s*(clear|invalidateAll|clearAll|remove)\b|\.\s*(clear|set|reset|invalidateAll|clearAll)\s*\(|=\s*(null|new|Collections|List\.of|Map\.of|Set\.of)\b|=\s*[^=;]*(null|\bnew\b))"
# what a value left in a thread's local keeps, beyond HOLDS_WORLD: registries and what is made from them, and closures, which may hold anything
THREAD_HOLDS = re.compile(HOLDS_WORLD.pattern + r"|\b(Provider|RegistryAccess|HolderLookup|Registry|BiomeSource|MultiNoiseBiomeSource|\w*ChunkGenerator\w*|RandomState|"
                          r"DimensionTransition|ServerEntity|StructureManager|RenderSection|ClientPlayerEntity|PlayerAdvancements|\w*Container\w*Menu|ContainerWorkbench|"
                          r"DamageSource|BlockGetter|IBlockAccess|BlockAndTintGetter|Runnable|Supplier|Consumer|Function|BiConsumer|BiFunction|Predicate|Object)\b")
METHOD_END = re.compile(r"^(?: {4}|\t| )?\}", re.M)
LIFECYCLE_LINE = re.compile(r"WorldStateReset\s*\.|LevelReleases\s*\.\s*on|Server(Stopped|Stopping)Event|LevelEvent\.Unload|LoggingOut")


def held_types(typ, text):
    """The type with the component types of the records and nested classes of the same file it names."""
    out = typ
    for m in RECORD_RE.finditer(text):
        if re.search(r"\b%s\b" % m.group(1), typ):
            out += " " + m.group(2)
    for m in NESTED_RE.finditer(text):
        if re.search(r"\b%s\b" % m.group(1), typ):
            out += " " + " ".join(re.findall(r"(?m)^        (?:(?:public|private|protected|final|volatile)\s+)*([\w.<>, ]+?)\s+\w+\s*[;=]", m.group(2)))
    return out


def only_consumed(name, lines, decl):
    """No line of the owner clears the whole collection or drops a level's entries in a lifecycle hook (seen within the ten lines after the hook)."""
    whole = re.compile(r"\b" + re.escape(name) + WHOLE_CLEAR)
    named = re.compile(r"\b" + re.escape(name) + r"\b")
    for j, ln in enumerate(lines):
        if j != decl and named.search(ln):
            if whole.search(ln):
                return False
            if any(LIFECYCLE_LINE.search(x) for x in lines[max(0, j - 10):j + 1]):
                return False
    return True


def thread_keeps(name, typ, text):
    """Whether a method of the owner puts a value into this ThreadLocal and does not take it back in a finally (or a scope's close)."""
    if not re.search(r"\bThreadLocal<", typ):
        return False
    seen, held = set(), typ.split("ThreadLocal<", 1)[1]
    while True:  # the component types of the file's own records and classes, through each other
        more = held_types(held, text)
        if more == held or len(seen) > 5:
            break
        seen.add(len(seen))
        held = " ".join(sorted(set(re.findall(r"[\w$]+", more))))
    if not THREAD_HOLDS.search(held):
        return False
    n = r"(?<![\w$.])(?:\w+\.)?" + re.escape(name)
    back = re.compile(n + r"\s*\.\s*(remove|set)\s*\(")
    for m in re.finditer(n + r"\s*\.\s*set\s*\((?!\s*null\s*\))", text):
        end = METHOD_END.search(text, m.end())
        rest = text[m.end():end.start() if end else len(text)]
        starts = [e.end() for e in METHOD_END.finditer(text, 0, m.start())]
        before = text[starts[-1] if starts else 0:m.start()]
        if "finally" in before:
            continue  # the restoring one
        if any(back.search(part) for part in rest.split("finally")[1:]):
            continue
        return True
    # a container made with the local: what is put into it leaves by itself or not at all
    made = re.search(re.escape(name) + r"\s*=\s*(?:java\.lang\.)?ThreadLocal\s*\.\s*withInitial", text)
    return bool(made) and not re.search(r"finally[^@]{0,300}?" + back.pattern + r"|finally\s*\{[^}]*\.\s*(pop|remove|removeLast|removeFirst|poll\w*|clear|close)\s*\(", text)


def java_files():
    for base in SRC_DIRS:
        for dp, _, fs in os.walk(base):
            for f in fs:
                if f.endswith(".java"):
                    yield os.path.join(dp, f)


def classname(path):
    rel = os.path.relpath(path, ROOT).replace("\\", "/")
    rel = rel.split("src/main/java/", 1)[1][:-5]
    return rel.replace("/", ".")


def categories(typ, name):
    cats = []
    for c, rx in TYPE_CATS:
        if re.search(rx, typ):
            cats.append(c)
    if not cats:
        for c, rx in NAME_CATS:
            if re.search(rx, name):
                cats.append(c + "?")
    return cats


def lifecycle_events(text):
    ev = []
    for tag in ("ServerStoppedEvent", "ServerStoppingEvent", "ServerAboutToStartEvent", "ServerStartingEvent", "LevelEvent.Unload",
                "ClientPlayerNetworkEvent", "FMLServerStoppedEvent", "FMLServerStoppingEvent", "LevelReleases", "LevelEvent.Load", "ClientLogout", "LoggingOut"):
        if tag in text:
            ev.append(tag)
    return ev


def declared_fields(text):
    """Source-level declarations, not locals or anonymous-class fields. Preserve line numbers."""
    masked = JAVA_TOKEN.sub(lambda m: m[0] if m[0] in ('{', '}') else re.sub(r'[^\n]', ' ', m[0]), text)
    scopes, header = [], ""
    for i, line in enumerate(masked.splitlines()):
        if scopes and scopes[-1]:
            # Same-line annotations (notably @Unique) can precede the modifiers.
            left = re.sub(r'^(?:@[\w$.]+(?:\([^()]*\))?\s+)+', '', line.lstrip())
            mods = MODIFIERS.match(left)
            match = INSTANCE_FIELD.match(left[mods.end():])
            if match:
                for name in match[2].split(','):
                    yield tuple(scopes), i, mods[0].split(), match[1].strip(), name.strip()
        for part in re.split(r'([{};])', line):
            if part == '{':
                match = CLASS_HEAD.search(header)
                # Named annotation arguments before a class (e.g. @Mixin(value = ...)) are not assignments to a field.
                scopes.append(match[1] if match and '=' not in header[match.start():] and all(scopes) else None)
                header = ""
            elif part == '}':
                if scopes:
                    scopes.pop()
                header = ""
            elif part == ';':
                header = ""
            else:
                header += " " + part


def singleton_fields(texts, locals_out=None):
    """Find fields behind source-owned static instance roots, including nested owned objects.

    Resolve source types using package/import names; never guess between unrelated shims sharing a simple name.
    This is a candidate finder, not a Java parser or points-to analysis.
    """
    owners = defaultdict(list)
    source_lines = {p: text.splitlines() for p, text in texts.items()}
    for p, text in texts.items():
        package = classname(p).rpartition('.')[0]
        for scope, i, mods, typ, name in declared_fields(text):
            owner = package + '.' + '.'.join(scope)
            owners[owner].append((p, i, mods, typ, name))
            if locals_out is not None and re.search(r'\b(?:ThreadLocal|WorldLocal|ThreadRegion)\s*<', typ):
                # Include non-singleton fields, aliases, nested types and erased payloads too.
                # Absence of a set() in this file does not prove the field is harmless.
                uses = re.compile(r'(?<![\w$])' + re.escape(name) + r'\s*\.\s*(setIfCurrent|set|remove|dropAll|get|view)\s*\(')
                operations = sorted(set(uses.findall(text)))
                locals_out.append((owner, name, typ, str(i + 1), ','.join(operations)))

    @lru_cache(None)
    def imports(p):
        return {s.rsplit('.', 1)[-1]: s for s in re.findall(r'(?m)^import\s+([\w$.]+)\s*;', texts[p])}

    def resolve(p, owner, token):
        package = classname(p).rpartition('.')[0]
        head, dot, tail = token.partition('.')
        imported = imports(p).get(head)
        scopes = owner[len(package) + 1:].split('.')
        options = ['.'.join([package, *scopes[:i], token]) for i in range(len(scopes), 0, -1)]
        options += [imported + dot + tail if imported else '', package + '.' + token, token]
        return next((s for s in options if s in owners), None)

    roots = set()
    for owner, fields in owners.items():
        for p, i, mods, typ, name in fields:
            if 'static' not in mods:
                continue
            target = resolve(p, owner, typ.split('<', 1)[0].strip())
            if target and (re.search(r'(?i)(?:^|\$|_)(instance|singleton)$', name)
                           or constructs(p, i, name, source_lines)):
                roots.add(target)
    visited = set()
    while roots:
        owner = roots.pop()
        if owner in visited:
            continue
        visited.add(owner)
        for p, i, mods, typ, name in owners[owner]:
            if 'static' in mods:
                continue
            # Containers, weak references and ThreadLocals are already candidates at their owning field;
            # their element types are not themselves process-wide singleton objects.
            target = resolve(p, owner, typ.split('<', 1)[0].strip())
            if target and target not in visited and constructs(p, i, name, source_lines):
                roots.add(target)
            yield p, i, owner, mods, typ, name


def constructs(p, i, name, lines):
    return bool(re.search(r'(?<![\w$])' + re.escape(name) + r'\s*=\s*new\s+[\w$.]+', '\n'.join(lines[p][i:i + 3])))


def main():
    args = sys.argv[1:]
    out = OUT
    if "--out" in args:
        out = args[args.index("--out") + 1]
    reviewed = {}
    if os.path.exists(REVIEWED):
        with open(REVIEWED, encoding="utf-8") as f:
            for ln in f:
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 4 and not ln.startswith("#"):
                    reviewed[(p[0], p[1])] = (p[2], p[3])
    texts = {}
    for p in sorted(java_files()):
        try:
            with open(p, encoding="utf-8", errors="replace") as f:
                texts[p] = f.read()
        except OSError:
            pass
    # clearing patterns per field name, searched in every file (static fields are mostly referenced by simple name in the owner)
    rows = []
    owned = defaultdict(lambda: defaultdict(list))
    inventory = [] if '--locals-out' in args else None
    for p, i, owner, mods, typ, name in singleton_fields(texts, inventory):
        owned[p][i].append((owner, mods, typ, name))
    if inventory is not None:
        target = args[args.index('--locals-out') + 1]
        os.makedirs(os.path.dirname(os.path.abspath(target)), exist_ok=True)
        with open(target, 'w', encoding='utf-8', newline='\n') as f:
            f.write('class\tfield\ttype\tline\toperations-in-file\n')
            for row in sorted(inventory):
                f.write('\t'.join(row) + '\n')
        print('%d thread fields -> %s' % (len(inventory), target))
    by_field = defaultdict(list)
    for p, text in texts.items():
        for token in sorted(set(re.findall(r'\b\w+\b', text))):
            by_field[token].append(p)
    for p, text in texts.items():
        cn = classname(p)
        lines = text.split("\n")
        events = lifecycle_events(text)
        candidates = [(i, True, *f) for i, fields in owned[p].items() for f in fields]
        for i, ln in enumerate(lines):
            if 'static' in ln and (m := FIELD_RE.match(ln)) and 'static' in m[1].split():
                candidates.append((i, False, cn, m[1].split(), m[2].strip(), m[3]))
        for i, instance, owner, mods, typ, name in candidates:
            ln = lines[i]
            if "(" in typ or typ in ("return", "new", "throw", "else"):
                continue
            if not instance and name.isupper() and "final" in mods and not MUTABLE_TYPE.search(typ) and not re.search(TYPE_CATS[0][1], typ):
                continue  # constant
            if IMMUTABLE_TYPE.match(typ):
                continue
            cats = categories(held_types(typ, text), name)
            world_local = bool(re.search(r"\bWorldLocal<", typ) or re.search(r"\b%s\s*=\s*new [\w.]*\bWorldLocal<" % re.escape(name), ln))
            keeps = not world_local and thread_keeps(name, typ, text)
            if not cats and (world_local or keeps or 'ThreadLocal<' in typ and any(
                    rf == name and (owner == rc or owner.endswith('.' + rc)) for rc, rf in reviewed)):
                cats = ["thread"]
            mutable = bool(MUTABLE_TYPE.search(typ))
            if not cats:
                continue
            if all(c.endswith("?") for c in cats) and not mutable:
                continue
            # lifecycle: weak / cleared / none
            span = "\n".join(lines[i:i + 3])
            weak = bool(re.search(r"weak|Weak|WeakHashMap|WeakReference|weakKeys|weakValues|softValues", typ + " " + span))
            clr_rx = re.compile(r"\b" + re.escape(name) + r"\s*(::\s*(clear|invalidateAll|clearAll)\b|\.\s*(clear|removeIf|remove|set|reset|invalidateAll|cleanUp|clearAll|forEach)\s*\(|=\s*(null|new|Collections|List\.of|Map\.of|Set\.of)\b|=\s*[^=;]*(null|\bnew\b))")
            where = []
            simple = cn.rsplit(".", 1)[1]
            qual_rx = re.compile(r"\b" + re.escape(simple) + r"\s*\.\s*" + re.escape(name) + r"\b")
            for q in [p, *(q for q in by_field[name] if q != p)]:
                t = texts[q]
                own = q == p
                if not own and (simple + '.' + name not in t and simple + ' .' + name not in t or not qual_rx.search(t)):
                    continue
                tl = t.split(chr(10))
                for j, l2 in enumerate(tl):
                    if name in l2 and clr_rx.search(l2) and (own or qual_rx.search(l2)):
                        if own and j == i:
                            continue
                        where.append("%s:%d" % (os.path.basename(q)[:-5], j + 1))
                        if len(where) >= 6:
                            break
                if len(where) >= 6:
                    break
            life = "weak" if weak else ("cleared" if where else "none")
            if life == "cleared" and MUTABLE_TYPE.search(typ) and "ThreadLocal" not in typ and HOLDS_WORLD.search(held_types(typ, text)) \
                    and all(w.startswith(simple + ":") for w in where) and only_consumed(name, lines, i):
                life = "consumed"
            if world_local:
                life = "world-local"
            elif keeps:
                life = "thread-keeps"
            if not mutable and not world_local and cats and all(c.endswith("?") for c in cats):
                continue
            hooks = ",".join(events)
            # the class column of the reviewed file may be a dotted suffix (v1_7_10.net.minecraft.util.DamageSource); field "*" covers all fields
            rev = None
            for (rc, rf), v in reviewed.items():
                if rf in ((name,) if instance else (name, "*")) and (owner == rc or owner.endswith("." + rc)):
                    rev = v
                    if rf == name:
                        break  # the field's own line before the class's
            if rev and (world_local or keeps and rev[0] != "thread"):
                rev = None
            rows.append((owner, name, typ.replace("\t", " "), "+".join(cats), ("reviewed-" + rev[0]) if rev else life,
                         ";".join(where) + (" | singleton-owned" if instance else "") + (" | hooks:" + hooks if hooks else "") + (" | " + rev[1] if rev else "")))
    rows.sort()
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("class\tfield\ttype\tcategory\tlifecycle\tcleared-where\n")
        for r in rows:
            f.write("\t".join(r) + "\n")
    cnt = Counter()
    for r in rows:
        cnt[(r[3].split("+")[0].rstrip("?"), r[4])] += 1
    print("%d candidate fields -> %s" % (len(rows), os.path.relpath(out, ROOT)))
    if "--summary" in args:
        by = defaultdict(dict)
        for (c, l), n in cnt.items():
            by[c][l] = n
        for c in sorted(by):
            print("  %-14s %s" % (c, by[c]))
    if "--check" in args:
        unresolved = [r for r in rows if needs_review(r)]
        for r in unresolved:
            print("Unresolved: %s.%s (%s)" % (r[0], r[1], r[4]))
        return int(bool(unresolved))
    return 0


def needs_review(row):
    return row[4] in ("none", "consumed", "thread-keeps", "reviewed-left") or (
        " | singleton-owned" in row[5] and not (row[4].startswith("reviewed-") or row[4] == "world-local"))


if __name__ == "__main__":
    sys.exit(main())
