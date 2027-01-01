"""Vanilla objects that answer a less specific method than 1.7.10 did.

For every vanilla block, item and entity view, compares each method of 1.7.10's class chain with the shim class chain: a method is a gap when
the shim's nearest declaration sits in a class above the one 1.7.10 declared it in (a vanilla wrapper then answers a superclass's or the
base's default: fire was a solid cube, a pig's breeding item wheat). Entity views count shim Entity's own declarations as covered (the
view answers them from the modern entity). Block's own generic answers for vanilla wrappers (Block.mcc$vanillaShell:
the modern block's shapes, power, comparator, placement, mobility; drops via the loot table) count as covered where no shim class in
between overrides them.

Usage: py -3 tools/dev/scan_vanilla_overrides.py <repo> [blocks|items|entities ...] [--all]
--all lists every method; by default blocks are limited to queries mods make of a block (IMPORTANT), items and entities skip sounds,
icons and rendering.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os, re, sys

args = [a for a in sys.argv[1:] if not a.startswith("--")]
repo = args[0] if args else "."
kinds = args[1:] or ["blocks", "items", "entities", "tiles", "itemblocks", "enchantments", "potions", "biomes"]
show_all = "--all" in sys.argv
legacy = os.path.join(repo, "loader/src/main/resources/legacyconnector/legacy/1.7.10")
shimroot = os.path.join(repo, "src/main/java/legacyconnector/v1_7_10")
bridge = os.path.join(repo, "src/main/java/org/kylebeep/legacyconnector/v1_7_10/bridge")

IMPORTANT_BLOCK = {
    "getCollisionBoundingBoxFromPool", "getSelectedBoundingBoxFromPool", "isCollidable", "canCollideCheck", "setBlockBoundsBasedOnState",
    "setBlockBoundsForItemRender", "addCollisionBoxesToList", "collisionRayTrace", "isOpaqueCube", "renderAsNormalBlock", "isNormalCube",
    "getBlocksMovement", "canProvidePower", "isProvidingWeakPower", "isProvidingStrongPower", "canConnectRedstone",
    "hasComparatorInputOverride", "getComparatorInputOverride", "isReplaceable", "isLadder", "isBurning", "isFlammable", "getFlammability",
    "getFireSpreadSpeed", "isFireSource", "isBed", "canSustainPlant", "canSustainLeaves", "isSideSolid", "isWood", "isLeaves", "isFoliage",
    "canBeReplacedByLeaves", "isAir", "getMobilityFlag", "canPlaceBlockAt", "canBlockStay", "canPlaceBlockOnSide", "getRenderType",
    "getLightOpacity", "getLightValue", "isBlockSolid", "getPlantType", "getPlant", "getPlantMetadata", "isBeaconBase", "canEntityDestroy",
    "isToolEffective", "getExplosionResistance", "func_149730_j", "isBlockNormalCube", "getRenderBlockPass", "canRenderInPass",
    "onEntityCollidedWithBlock", "onEntityWalking", "onFallenUpon", "velocityToAddToEntity", "isSilkHarvestable", "canSilkHarvest",
    "quantityDropped", "getItemDropped", "damageDropped", "getDrops", "isReplaceableOreGen", "canDropFromExplosion", "getEnchantPowerBonus",
}
# Block answers these for a vanilla wrapper from the modern block (or 1.7.10's constant table, or the loot table) when no shim class
# between it and Block overrides them
GENERIC_BLOCK = {
    "getCollisionBoundingBoxFromPool", "getSelectedBoundingBoxFromPool", "setBlockBoundsBasedOnState", "addCollisionBoxesToList",
    "collisionRayTrace", "getBlocksMovement", "canProvidePower", "isProvidingWeakPower", "isProvidingStrongPower",
    "hasComparatorInputOverride", "getComparatorInputOverride", "isOpaqueCube", "renderAsNormalBlock", "getRenderType",
    "getRenderBlockPass", "canPlaceBlockAt", "canBlockStay", "getMobilityFlag", "getDrops", "quantityDropped", "getItemDropped",
    "damageDropped",
}
SKIP = ("Sound", "Icon", "registerIcons", "Render", "Color", "SpriteNumber", "requiresMultipleRenderPasses", "Particle")

methods, supers = {}, {}
for line in open(os.path.join(legacy, "methods.txt"), encoding="utf-8"):
    p = line.split()
    if len(p) < 4 or not p[0].startswith("net/minecraft/"): continue
    acc = int(p[3])
    if acc & 0x2 or acc & 0x8 or p[1] in ("<init>", "<clinit>"): continue
    methods.setdefault(p[0], set()).add(p[1])
for line in open(os.path.join(legacy, "hierarchy.txt"), encoding="utf-8"):
    p = line.split()
    if len(p) >= 2 and p[0].startswith("net/minecraft/"): supers[p[0]] = p[1]
by_simple = {}
for c in set(methods) | set(supers):
    by_simple.setdefault(c.split("/")[-1], set()).add(c)

_src = {}
def shim_src(c):
    if c not in _src:
        p = os.path.join(shimroot, c + ".java")
        _src[c] = open(p, encoding="utf-8").read() if os.path.exists(p) else None
    return _src[c]

_decl = {}
def declared(c):
    """Names of the public/protected methods a shim class declares."""
    if c not in _decl:
        s = shim_src(c) or ""
        _decl[c] = set(re.findall(r"\b(?:public|protected)\s+(?:final\s+|synchronized\s+|abstract\s+)*[\w.<>\[\]?, ]+?\s+(\w+)\s*\(", s))
    return _decl[c]

def shim_super(c):
    s = shim_src(c)
    if s is None: return None
    m = re.search(r"class\s+" + c.split("/")[-1] + r"\b[^{]*?extends\s+([\w.]+)", s)
    if not m: return None
    for cand in by_simple.get(m.group(1).split(".")[-1], ()):
        if shim_src(cand) is not None: return cand
    return None

def nearest_shim(c, base):
    while c and c != base and shim_src(c) is None: c = supers.get(c)
    return c or base

def gaps(real_cls, shim_cls, base, keep, generic=(), base_covers=False):
    real_chain = []; c = real_cls
    while c and c != base: real_chain.append(c); c = supers.get(c)
    real_chain.append(base)
    rank = {c: i for i, c in enumerate(real_chain)}
    shim_chain = []; c = shim_cls
    while c and c != base: shim_chain.append(c); c = shim_super(c)
    shim_chain.append(base)
    out = []
    for i, c in enumerate(real_chain[:-1]):
        for m in methods.get(c, ()):
            if not keep(m) or any(rc in real_chain[:i] and m in methods.get(rc, ()) for rc in real_chain[:i]): continue
            owner = next((sc for sc in shim_chain if m in declared(sc)), None)
            if owner is not None and rank.get(owner, len(real_chain)) <= i: continue
            if m in generic and (owner is None or owner == base): continue
            if base_covers and owner == base: continue
            out.append(m)
    return sorted(set(out))

def report(rows):
    grouped = {}
    for name, real_cls, shim_cls, missing in rows:
        if missing: grouped.setdefault((real_cls.split("/")[-1], shim_cls.split("/")[-1], tuple(missing)), []).append(name)
    for (rc, sc, missing), names in sorted(grouped.items()):
        shown = ", ".join(names[:6]) + ("..." if len(names) > 6 else "")
        print(f"  {rc} (shim {sc}) [{shown}]: {', '.join(missing)}")

def runtime_table(path, var):
    src = open(path, encoding="utf-8").read()
    i = src.index(var + " = Map.ofEntries("); j = src.index(");", i)
    return re.findall(r'entry\("(\w+)",\s*"(\w+)"\)', src[i:j])

if "blocks" in kinds:
    base = "net/minecraft/block/Block"
    rows = []
    for name, simple in runtime_table(os.path.join(bridge, "BlockBridge.java"), "RUNTIME_CLASSES"):
        real = "net/minecraft/block/" + simple
        shim = real
        while shim and shim != base and not (shim_src(shim) and "VanillaInfo" in shim_src(shim)): shim = supers.get(shim)
        rows.append((name, real, shim or base, gaps(real, shim or base, base, (lambda m: True) if show_all else (lambda m: m in IMPORTANT_BLOCK), GENERIC_BLOCK)))
    print("blocks:"); report(rows)

keep_plain = (lambda m: True) if show_all else (lambda m: not any(k in m for k in SKIP))
if "items" in kinds:
    base = "net/minecraft/item/Item"
    rows = []
    for name, simple in runtime_table(os.path.join(bridge, "ItemBridge.java"), "RUNTIME_CLASSES"):
        real = "net/minecraft/item/" + simple
        shim = nearest_shim(real, base)
        rows.append((name, real, shim, gaps(real, shim, base, keep_plain)))
    print("items:"); report(rows)

if "entities" in kinds:
    base = "net/minecraft/entity/Entity"
    src = open(os.path.join(bridge, "VanillaMobViews.java"), encoding="utf-8").read() + open(os.path.join(bridge, "EntityBridge.java"), encoding="utf-8").read()
    rows = []
    for simple in sorted(set(re.findall(r"new (?:[\w.]+\.)?(Entity\w+)\(", src))):
        cands = sorted(c for c in by_simple.get(simple, ()) if c.startswith("net/minecraft/entity/"))
        if not cands: continue
        real = cands[0]
        shim = nearest_shim(real, base)
        rows.append((simple, real, shim, gaps(real, shim, base, keep_plain, base_covers=True)))
    print("entities:"); report(rows)


def listed(label, files, pattern, pkg, base, real_of=None):
    """Vanilla objects of the classes a shim source constructs ({@code new X(}): tile entity views, enchantments, potions, biomes."""
    src = "".join(open(os.path.join(repo, f), encoding="utf-8").read() for f in files)
    rows = []
    for simple in sorted(set(re.findall(pattern, src))):
        cands = sorted(c for c in by_simple.get(simple, ()) if c.startswith(pkg))
        if not cands: continue
        real = cands[0]
        shim = nearest_shim(real, base)
        rows.append((simple, real, shim, gaps(real, shim, base, keep_plain)))
    print(label + ":"); report(rows)

S = "src/main/java/"
if "tiles" in kinds:
    listed("tiles", [S + "org/kylebeep/legacyconnector/v1_7_10/bridge/TileEntityBridge.java"], r"new (?:[\w.]+\.)?(TileEntity\w+)\(",
           "net/minecraft/tileentity/", "net/minecraft/tileentity/TileEntity")
if "itemblocks" in kinds:
    listed("itemblocks", [S + "org/kylebeep/legacyconnector/v1_7_10/bridge/ItemBridge.java"], r"(Item(?:Block|MultiTexture|Cloth|Slab|Leaves|Colored|LilyPad|DoublePlant|AnvilBlock|Piston|Snow|BlockWithMetadata))",
           "net/minecraft/item/", "net/minecraft/item/Item")
if "enchantments" in kinds:
    listed("enchantments", [S + "legacyconnector/v1_7_10/net/minecraft/enchantment/Enchantment.java"], r"new (Enchantment\w+)\(",
           "net/minecraft/enchantment/", "net/minecraft/enchantment/Enchantment")
if "potions" in kinds:
    # 1.7.10 potion classes the shim builds as plain Potion are gaps by construction: list 1.7.10's subclasses of Potion
    rows = []
    for c, sup in sorted(supers.items()):
        if sup == "net/minecraft/potion/Potion":
            rows.append((c.split("/")[-1], c, nearest_shim(c, sup), gaps(c, nearest_shim(c, sup), sup, keep_plain)))
    print("potions (1.7.10 subclasses of Potion):"); report(rows)
if "biomes" in kinds:
    rows = []
    for c, sup in sorted(supers.items()):
        if c.startswith("net/minecraft/world/biome/BiomeGen") and c != "net/minecraft/world/biome/BiomeGenBase":
            base = "net/minecraft/world/biome/BiomeGenBase"
            shim = nearest_shim(c, base)
            rows.append((c.split("/")[-1], c, shim, gaps(c, shim, base, keep_plain)))
    print("biomes (1.7.10 subclasses of BiomeGenBase):"); report(rows)
