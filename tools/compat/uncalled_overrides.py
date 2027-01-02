#!/usr/bin/env python3
"""Vanilla and Forge methods that mods' classes override and that nothing of the layer ever calls: they link, load and are silently ignored.

usage: uncalled_overrides.py <mc: 1.12.2|1.7.10> <jar dir> --runtime runtime.jar [--top 100] [--all] [--base Block,Item,...]

No game, no Gradle: reads the class files of a built runtime jar. The layer's calls are followed from every method outside the version's shim (bridges,
adapters, mixins) through the shim itself, so a shim method that only mods call does not count as a caller. Each line: jars, classes, method, kind, the shim class
that has it, jars whose own classes call a method of that name (from a method of another name), callers, an example.
Kinds: "uncalled" = no call site anywhere in the layer; "shim" = only shim methods that nothing outside reaches call it (read the callers: a game path the
layer does not drive, or a helper only mods call); "absent" = the shim does not declare a vanilla method (the synthesizer supplies an empty one at most);
"reflected" = a layer class holds the name as a String, as a hook asked by reflection does (the callers column names the class:
read whether it asks this kind of object); "called" and "no gap" with --all. A call from a method of the same name (super, a wrapper) does not count for "shim".
A caller that only stands in for a mod's own call (Redirects..., CoremodSites...) is no call: with --all, read the callers.
NOT_GAPS below holds what real Forge's game does not call either, with the reason (read in the real Forge 1.7.10 and 1.12.2 classes).
"""
import argparse, collections, csv, io, pathlib, re, struct, sys, zipfile

# method -> (classes it applies to or None for all, why a mod's override is no gap)
GENERATOR = ("IChunkProvider", "IChunkGenerator")
NOT_GAPS = {
    "recolourBlock": (None, "neither the game nor Forge calls it: a mod's painter does"),
    "recolorBlock": (None, "neither the game nor Forge calls it: a mod's painter does"),
    "getValidRotations": (None, "neither the game nor Forge calls it: a mod's wrench does"),
    "getPlantMetadata": (None, "neither the game nor Forge calls it"),
    "getWelcomeMessage": (None, "neither the game nor Forge shows it: a mod's teleporter may"),
    "getDepartMessage": (None, "neither the game nor Forge shows it: a mod's teleporter may"),
    "saveExtraData": (GENERATOR, "the game calls it on the world's ChunkProviderServer, which does not pass it to the generator"),
    "saveChunks": (GENERATOR, "the game calls it on the world's ChunkProviderServer, which does not pass it to the generator"),
    "canSave": (GENERATOR, "the game calls it on the world's ChunkProviderServer, which does not pass it to the generator"),
    "mergeItemStack": (("Container",), "only a container's own transferStackInSlot calls it"),
    "getLoadedChunkCount": (GENERATOR, "the game asks the world's ChunkProviderServer, not the generator"),
    "loadChunk": (GENERATOR, "the game asks the world's ChunkProviderServer, which only asks the generator to provide"),
    "tickRate": (("Block",), "only vanilla's own block classes ask it of themselves (falling, button, plate...), and the shim's copies do"),
    "isBlockSolid": (("Block",), "only liquids ask it of themselves (1.7.10; gone in 1.12.2)"),
    "addInformation": (("Block",), "1.7.10's Block has no such method: a mod's own ItemBlock asks it"),
    "drawSlot": (("GuiContainer",), "private in the game, so a mod's method is never dispatched"),
    "drawItemStack": (("GuiContainer", "GuiScreen"), "private in the game"),
    "getSlotAtPosition": (("GuiContainer",), "private in the game"),
    "renderToolTip": (("GuiScreen",), "a helper a screen calls itself"),
    "renderHoveredToolTip": (("GuiContainer",), "a helper a screen calls itself"),
    "drawDefaultBackground": (("GuiScreen",), "a helper a screen calls itself"),
    "addButton": (("GuiScreen",), "a helper a screen calls itself"),
    "drawCenteredString": (("Gui",), "a helper a screen calls itself"),
    "drawString": (("Gui",), "a helper a screen calls itself"),
    "drawHorizontalLine": (("Gui",), "a helper a screen calls itself"),
    "drawVerticalLine": (("Gui",), "a helper a screen calls itself"),
    "drawTexturedModalRect": (("Gui",), "a helper a screen calls itself"),
    "getXSize": (("GuiContainer",), "neither the game nor Forge calls it: an item viewer does"),
    "getYSize": (("GuiContainer",), "neither the game nor Forge calls it: an item viewer does"),
    "getSlotUnderMouse": (("GuiContainer",), "neither the game nor Forge calls it"),
    "isFocused": (("GuiScreen",), "a screen has no such method in the game"),
    "rayTrace": (("Item",), "a helper an item calls itself"),
    "onItemRightClick(ItemStack;World;EntityPlayer;)": (("Item",), "1.12.2's Item has no such signature: a method left from an older version"),
    "getItemMaxDamageFromStack": (("Item",), "neither the game nor Forge calls it"),
    "getTexture": (("Entity", "Item"), "the game has no such method: a mod's renderer asks it"),
    "setLightLevel": (("Block",), "a setter a mod calls on its own block"),
    "setSoundType": (("Block",), "a setter a mod calls on its own block"),
    "setCreativeTab": (("Block", "Item"), "a setter a mod calls on its own object"),
    "setTranslationKey": (("Block", "Item"), "a setter a mod calls on its own object"),
    "setTextureName": (("Item",), "a setter a mod calls on its own item"),
    "setHarvestLevel": (("Item", "Block"), "a setter a mod calls on its own object"),
    "getBlockColor": (("Block",), "neither the game nor Forge calls it on a block"),
    "canBlockCatchFire": (("BlockFire",), "neither the game nor Forge calls it"),
    "isBedFoot": (("Block",), "neither the game nor Forge calls it"),
    "onInventoryChanged": (("TileEntity",), "a name from before 1.5: a method left from an older version"),
    "getServerWorld": (("EntityPlayerMP", "EntityPlayer"), "the game asks only its own players"),
    "preparePlayerToSpawn": (("Entity",), "the game asks only its own players"),
    "updateItemUse": (("EntityPlayer",), "the game asks only its own players"),
    "setEquipmentBasedOnDifficulty": (("EntityLiving",), "vanilla's mobs ask it of themselves, and the shim's copies do"),
    "isMap": (("Item",), "the game can only send a map packet for an ItemMapBase, which the layer does"),
}
# whole interfaces a mod implements for an object of its own, which the game's world never gets
NOT_GAP_CLASSES = {
    "ISaveHandler": "a mod implements it for a world of its own making; the game's save handler is its own",
    "IPlayerFileData": "a mod implements it for a world of its own making",
}
BASES = "world/chunk/IChunkProvider world/chunk/IChunkGenerator world/chunk/storage/IChunkLoader world/storage/ISaveHandler block/Block item/Item tileentity/TileEntity entity/Entity entity/EntityLivingBase world/WorldProvider world/biome/Biome world/biome/BiomeGenBase client/gui/inventory/GuiContainer client/gui/GuiScreen inventory/Container"
# instruction lengths; 0 = see code
LEN = [1] * 256
for r, n in ((range(0x10, 0x11), 2), (range(0x11, 0x12), 3), (range(0x12, 0x13), 2), (range(0x13, 0x15), 3), (range(0x15, 0x1A), 2), (range(0x36, 0x3B), 2), (range(0x84, 0x85), 3),
             (range(0x99, 0xA9), 3), (range(0xA9, 0xAA), 2), (range(0xB2, 0xB9), 3), (range(0xB9, 0xBB), 5), (range(0xBB, 0xBC), 3), (range(0xBC, 0xBD), 2),
             (range(0xBD, 0xBE), 3), (range(0xC0, 0xC2), 3), (range(0xC5, 0xC6), 4), (range(0xC6, 0xC8), 3), (range(0xC8, 0xCA), 5)):
    for op in r:
        LEN[op] = n


def pool_of(b):
    count, p, i = struct.unpack_from(">H", b, 8)[0], 10, 1
    pool = [None] * count
    while i < count:
        t = b[p]
        if t == 1:
            n = struct.unpack_from(">H", b, p + 1)[0]
            pool[i] = b[p + 3:p + 3 + n].decode("utf-8", "replace")
            p += 3 + n
        elif t in (5, 6):
            p += 9
            i += 1
        elif t == 8:
            pool[i] = ("s", struct.unpack_from(">H", b, p + 1)[0])
            p += 3
        elif t in (7, 16, 19, 20):
            pool[i] = struct.unpack_from(">H", b, p + 1)[0]
            p += 3
        elif t == 15:
            pool[i] = ("h", b[p + 1], struct.unpack_from(">H", b, p + 2)[0])
            p += 4
        else:
            pool[i] = struct.unpack_from(">HH", b, p + 1) if t not in (3, 4) else None
            p += 5
        i += 1
    return pool, p


def ref(pool, i):
    owner, nt = pool[i]
    n, d = pool[nt]
    return pool[pool[owner]], pool[n], pool[d]


def strings(b):
    """The class's String constants."""
    pool, _ = pool_of(b)
    return {pool[e[1]] for e in pool if isinstance(e, tuple) and e[0] == "s"}


def calls(code, pool):
    out, p, n = set(), 0, len(code)
    while p < n:
        op = code[p]
        if 0xB6 <= op <= 0xB9:
            out.add((op,) + ref(pool, code[p + 1] << 8 | code[p + 2]))
        if op == 0xAA:
            q = (p + 4) & ~3
            low, high = struct.unpack_from(">ii", code, q + 4)
            p = q + 12 + 4 * (high - low + 1)
        elif op == 0xAB:
            q = (p + 4) & ~3
            p = q + 8 + 8 * struct.unpack_from(">i", code, q + 4)[0]
        elif op == 0xC4:
            p += 6 if code[p + 1] == 0x84 else 4
        else:
            p += LEN[op]
    return out


def parse(b, code):
    """(name, super, interfaces, {(name, desc): (access, calls)}, handles)"""
    pool, p = pool_of(b)
    u2 = lambda at: struct.unpack_from(">H", b, at)[0]
    name, sup, n = pool[pool[u2(p + 2)]], u2(p + 4), u2(p + 6)
    faces = [pool[pool[u2(p + 8 + 2 * i)]] for i in range(n)]
    p += 8 + 2 * n
    methods = {}
    for kind in range(2):
        n = u2(p)
        p += 2
        for _ in range(n):
            access, m, d, attrs = u2(p), pool[u2(p + 2)], pool[u2(p + 4)], u2(p + 6)
            p += 8
            body = ()
            for _ in range(attrs):
                size = struct.unpack_from(">I", b, p + 2)[0]
                if kind and code and pool[u2(p)] == "Code":
                    body = calls(b[p + 14:p + 14 + struct.unpack_from(">I", b, p + 10)[0]], pool)
                p += 6 + size
            if kind:
                methods[m, d] = (access, body)
    handles = {(0xB6,) + ref(pool, h[2]) for h in pool if isinstance(h, tuple) and h[0] == "h" and h[1] >= 5} if code else ()
    return name, pool[pool[sup]] if sup else None, faces, methods, handles


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version", choices=["1.12.2", "1.7.10"])
    ap.add_argument("jars")
    ap.add_argument("--runtime", required=True)
    ap.add_argument("--top", type=int, default=100)
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--base", default="")
    a = ap.parse_args()
    shim = "legacyconnector/v" + a.version.replace(".", "_") + "/"
    layer, mcp = {}, {}
    reflected = collections.defaultdict(set)    # String constant -> layer classes: a hook asked by reflection has its name in one
    with zipfile.ZipFile(a.runtime) as z:
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF"):
                b = z.read(n)
                c = parse(b, True)
                layer[c[0]] = c
                for text in strings(b):
                    reflected[text].add(c[0].rsplit("/", 1)[-1])
        root = pathlib.Path(__file__).resolve().parents[2]
        # as McpMappings: the fallback table, the primary one wins
        for table in ("fallback-methods.csv", "methods.csv"):
            path = "legacyconnector/mappings/" + a.version + "/" + table
            if path in z.namelist():
                for row in csv.reader(io.TextIOWrapper(z.open(path), "utf-8")):
                    mcp[row[0]] = row[1]
    below = collections.defaultdict(list)
    for c in layer.values():
        for s in [c[1]] + c[2]:
            if s:
                below[s].append(c[0])
    memo = {}

    def above(c, get):
        """The class and everything over it."""
        out, todo = [], [c]
        while todo:
            x = todo.pop()
            if x and x not in out:
                out.append(x)
                got = get(x)
                if got:
                    todo += [got[0]] + list(got[1])
        return out

    def layer_above(c):
        if c not in memo:
            memo[c] = above(c, lambda x: (layer[x][1], layer[x][2]) if x in layer else None)
        return memo[c]

    def under(c):
        out, todo = set(), [c]
        while todo:
            x = todo.pop()
            if x not in out:
                out.add(x)
                todo += below[x]
        return out

    called = collections.defaultdict(set)   # (owner, name, desc) of virtual calls -> callers outside the shim
    done, todo = set(), []
    for c in layer.values():
        for (m, d), (access, body) in c[3].items():
            modern = c[0].startswith(shim) and any(s.startswith(("net/minecraft/", "com/mojang/", "net/neoforged/")) for s in layer_above(c[0]))
            if not c[0].startswith(shim) or m == "<clinit>" or modern:
                todo.append((c[0], m, d))
        if not c[0].startswith(shim):
            todo.append((c[0], None, None))
    while todo:
        node = todo.pop()
        if node in done:
            continue
        done.add(node)
        c = layer[node[0]]
        body = c[4] if node[1] is None else c[3][node[1:]][1]
        if node[1] is not None and node[0].startswith(shim) and c[4]:
            todo.append((node[0], None, None))
        for op, owner, m, d in body:
            if owner not in layer:
                continue
            if op in (0xB6, 0xB9):
                key = (owner, m, d)
                new = key not in called
                called[key].add(node[0].rsplit("/", 1)[-1] + "." + str(node[1]) if not node[0].startswith(shim) else "")
                if not new:
                    continue
                for x in under(owner):
                    if (m, d) in layer[x][3]:
                        todo.append((x, m, d))
            for x in layer_above(owner):
                if x in layer and (m, d) in layer[x][3]:
                    todo.append((x, m, d))
                    break
    print(f"# {len(done)} methods of the layer reached, {len(called)} called methods", file=sys.stderr)

    # every call site of the layer, reached or not, but for a method passing its own name on
    sites = collections.defaultdict(set)    # (name, desc) -> (owner, caller)
    for c in layer.values():
        for (m, d), (access, body) in c[3].items():
            for op, owner, n, desc in body:
                if n != m and owner in layer:
                    sites[n, desc].add((owner, c[0].rsplit("/", 1)[-1] + "." + m))

    shim_names = {m for c in layer.values() if c[0].startswith(shim) for m, _ in c[3]}
    supers, found = {}, []
    jars = sorted(pathlib.Path(a.jars).glob("*.jar"))
    intern = sys.intern
    for jar in jars:
        try:
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if not n.endswith(".class") or n.startswith("META-INF/"):
                        continue
                    try:
                        c = parse(z.read(n), False)
                    except (IndexError, struct.error, TypeError, KeyError):
                        continue
                    if c[0].startswith("net/minecraft/"):
                        continue
                    supers[intern(c[0])] = (intern(c[1]) if c[1] else None, tuple(map(intern, c[2])))
                    keep = [(intern(m), intern(d)) for (m, d), (access, _) in c[3].items() if not access & 0x100A and m[0] != "<"
                            and (m.startswith("func_") or m in shim_names)]
                    if keep:
                        found.append((intern(jar.name), intern(c[0]), keep))
        except (zipfile.BadZipFile, OSError):
            continue
    want = ["net/minecraft/" + b for b in BASES.split() if not a.base or b.rsplit("/", 1)[-1] in a.base.split(",")]
    # every method the shim declares, to tell a member the shim lacks from a mod's method that has an interface's name without the interface
    declared = {(m, d[:d.index(")") + 1]) for c in layer.values() if c[0].startswith(shim) for m, d in c[3]}
    unrelated = foreign = 0
    result = collections.defaultdict(set)
    for jar, name, keep in found:
        chain = above(name, lambda x: supers.get(x))
        # a jar's own copy of an API the shim has (cofh, baubles...) is dropped by the loader: the shim's counts
        first = [x for x in chain if x is not None and shim + x in layer]
        over = [y for x in first for y in layer_above(shim + x)]
        base = next((b for b in reversed(want) if shim + b in over), None)
        if not base:
            continue
        for m, d in keep:
            mapped = mcp.get(m, m)
            desc = re.sub(r"L((?:net/minecraft|net/minecraftforge|cpw/mods)/[^;]+);", lambda x: "L" + shim + x[1] + ";", d)
            args = desc[:desc.index(")") + 1]
            own = [x for x in over if x in layer and any(k == mapped and e.startswith(args) for k, e in layer[x][3])]
            if not own:
                if m.startswith("func_") and (mapped, args) in declared:
                    unrelated += 1  # the class does not implement what has it: the game could not call it either
                elif m.startswith("func_"):
                    result[mapped, d, "absent", base, m].add((jar, name, ""))
                continue
            callers = set()
            live = False
            for x in over:
                for k, e in ((k, e) for k, e in layer[x][3] if k == mapped and e.startswith(args)) if x in layer else ():
                    if any((y, mapped, e) in called for y in over):
                        live = True
                        for y in over:
                            callers |= called.get((y, mapped, e), set())
            # another mod's API (cofh, NEI...), which the mod may carry a copy of: not the game's or Forge's to call
            if not own[-1].startswith((shim + "net/", shim + "cpw/")) and not a.all:
                foreign += 1
                continue
            kind = "called"
            if not live:
                inside = {caller for y in over for k, e in (layer[y][3] if y in layer else ()) if k == mapped and e.startswith(args)
                          for owner, caller in sites.get((k, e), ()) if owner in over}
                kind, callers = ("shim", inside) if inside else ("uncalled", set())
                if mapped in reflected:
                    kind, callers = "reflected", reflected[mapped]
            if kind != "called" or a.all:
                result[mapped, d, kind, own[-1].rsplit("/", 1)[-1], m].add((jar, name, ",".join(sorted(callers)[:6])))
    excluded = 0
    for key in list(result):
        short = re.sub(r"L[^;]*/", "", key[1])
        classes, why = NOT_GAPS.get(key[0] + short[:short.index(")") + 1], NOT_GAPS.get(key[0], (None, None)))
        if key[3] in NOT_GAP_CLASSES:
            classes, why = None, NOT_GAP_CLASSES[key[3]]
        if why and (classes is None or key[3] in classes):
            where = result.pop(key)
            excluded += 1
            if a.all:
                result[key[:2] + ("no gap",) + key[3:]] = {(j, n, why) for j, n, _ in where}
    print(f"# {excluded} entries left out as no gap (NOT_GAPS; --all lists them); {unrelated} methods of classes without the interface that has the name; {foreign} of other mods' APIs",
          file=sys.stderr)
    top = sorted(result.items(), key=lambda e: (-len({w[0] for w in e[1]}), e[0]))[:a.top]
    own = mod_callers(jars, {key[4] for key, _ in top})
    for (m, d, kind, base, srg), where in top:
        some = min(where)
        print(f"{len({w[0] for w in where})}\t{len(where)}\t{m}{re.sub(r'L[^;]*/', '', d)}\t{kind}\t{base.rsplit('/', 1)[-1]}\t{len(own[srg])}\t{some[2]}\t{some[0][:28]} {some[1]}")


def mod_callers(jars, names):
    """{name in the mods' classes: jars that call it from a method of another name}"""
    out = collections.defaultdict(set)
    wanted = [(n, n.encode()) for n in names]
    for jar in jars:
        try:
            with zipfile.ZipFile(jar) as z:
                for entry in z.namelist():
                    if not entry.endswith(".class") or entry.startswith(("META-INF/", "net/minecraft/")):
                        continue
                    b = z.read(entry)
                    if not any(raw in b and jar.name not in out[n] for n, raw in wanted):
                        continue
                    try:
                        c = parse(b, True)
                    except (IndexError, struct.error, TypeError, KeyError):
                        continue
                    for (m, _), (_, body) in c[3].items():
                        for _, _, n, _ in body:
                            if n in names and n != m:
                                out[n].add(jar.name)
        except (zipfile.BadZipFile, OSError):
            continue
    return out


if __name__ == "__main__":
    main()
