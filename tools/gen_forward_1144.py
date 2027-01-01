#!/usr/bin/env python3
"""Generates the mechanical rows of forward stage Z0 (1.14.4 to 1.15.2): loader/src/main/resources/legacyconnector/forward/1.14.4/{mc-classes,mc-members}.tsv.

usage: gen_forward_1144.py --mojang-a m1144.txt --mcp-a mcp_config-1.14.4-*.zip --mojang-b m1152.txt --mcp-b mcp_config-1.15.2-*.zip [--review review.txt]

Inputs are the build-time inputs of :loader:genSrgMojang1144 / 1152 (downloaded outside the repository, never committed); the delta comes from tools/compat/delta_1144.py.
Rows carry the provenance `gen`; a `hand` row for the same key in the existing file is kept and wins. The generator replaces the `gen` rows on every run.

- mc-classes.tsv: Mojang 1.14.4 class name TAB Mojang 1.15.2 name (the later stages' tables compose onto it). Only moves the generator can vouch for are written (same
  simple name; the 1.15 worldgen configuration family; a short accepted list). Everything else goes to the review file.
- mc-members.tsv: renamed methods and fields (owner TAB name TAB descriptor (fields: ':' + descriptor) TAB new name TAB provenance), owners and descriptors in the host's names
  (every class rename of the chain applied: this stage's classes, then the later stages' mc-classes.tsv). GlStateManager.x -> GlStateManager._x included: the 1.16.5 stage's
  call rows route `_x` on to the fixed-function emulation.
"""
import argparse, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools" / "compat"))
import delta_1144 as d  # noqa: E402

FWD = ROOT / "loader/src/main/resources/legacyconnector/forward"
LATER = ["1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
# renames whose target is not recognisable by name but were read in the delta (checked against the Mojang files by hand)
ACCEPT = {
    "net/minecraft/client/multiplayer/MultiPlayerLevel": "net/minecraft/client/multiplayer/ClientLevel",
    "net/minecraft/client/renderer/EntityBlockRenderer": "net/minecraft/client/renderer/BlockEntityWithoutLevelRenderer",
    "com/mojang/blaze3d/vertex/VertexBufferUploader": "com/mojang/blaze3d/vertex/BufferUploader",
    "net/minecraft/client/renderer/entity/LavaSlimeRenderer": "net/minecraft/client/renderer/entity/MagmaCubeRenderer",
    "net/minecraft/client/gui/screens/inventory/CartographyScreen": "net/minecraft/client/gui/screens/inventory/CartographyTableScreen",
    "net/minecraft/world/inventory/CartographyMenu": "net/minecraft/world/inventory/CartographyTableMenu",
    "net/minecraft/network/protocol/game/DebugVillagerNameGenerator": "net/minecraft/network/protocol/game/DebugMobNameGenerator",
    "net/minecraft/world/level/biome/CheckerboardBiomeSource": "net/minecraft/world/level/biome/CheckerboardColumnBiomeSource",
    "net/minecraft/world/level/levelgen/feature/FlowerFeature": "net/minecraft/world/level/levelgen/feature/AbstractFlowerFeature",
}


# renames read in the Mojang files that the id join cannot vouch for (MCP gave the renamed members new ids and a pairing by signature is ambiguous): owner, name, new name.
# Checked against the 1.15.2 mapping file by hand; they are written as `hand` rows. Rows the pairing proposed for the same members are taken from the review list below.
HAND_PICKED = {
    ("net/minecraft/client/gui/screens/inventory/InventoryScreen", "renderPlayerModel"), ("net/minecraft/client/Options", "keySneak"),
    ("net/minecraft/client/model/HumanoidModel", "sneaking"), ("net/minecraft/client/player/Input", "sneakKeyDown"),
    ("net/minecraft/world/item/context/UseOnContext", "isSneaking"), ("net/minecraft/world/phys/shapes/EntityCollisionContext", "isSneaking"),
    ("net/minecraft/world/phys/shapes/EntityCollisionContext", "sneaking"), ("net/minecraft/client/resources/model/UnbakedModel", "getTextures"),
    ("net/minecraft/world/entity/Entity", "setSneaking"), ("net/minecraft/world/entity/Pose", "SNEAKING"),
    ("net/minecraft/world/entity/vehicle/Boat", "makeStepSound"), ("net/minecraft/world/level/block/piston/PistonBaseBlock", "isViewBlocking"),
    ("net/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings", "getPalette"),
    ("com/mojang/blaze3d/vertex/VertexBuffer", "delete"), ("com/mojang/blaze3d/vertex/VertexFormat", "clear"),
    ("net/minecraft/world/entity/item/ItemEntity", "merge"), ("net/minecraft/world/entity/ai/goal/FollowOwnerGoal", "isTeleportFriendlyBlock"),
    ("net/minecraft/world/entity/LivingEntity", "spawnItemUseParticles"), ("net/minecraft/world/level/dimension/end/EndDragonFight", "hasExitPortal"),
    ("net/minecraft/world/level/timers/TimerQueue", "addEvent"), ("net/minecraft/world/inventory/MenuType", "CARTOGRAPHY"),
    ("net/minecraft/network/protocol/game/ServerboundPlayerInputPacket", "isSneaking"),
    ("net/minecraft/network/protocol/game/DebugMobNameGenerator", "getVillagerName"),
    ("net/minecraft/advancements/critereon/EntityFlagsPredicate", "isSneaking"), ("net/minecraft/advancements/critereon/EntityFlagsPredicate$Builder", "isSneaking"),
    ("net/minecraft/client/renderer/entity/LivingEntityRenderer", "isVisible"),
}
# members the pairing could not take because the target of the signature is shared (Entity.isSneaking () Z): owner, name, descriptor, new name
HAND_EXTRA = [
    ("net/minecraft/world/entity/Entity", "isSneaking", "()Z", "isShiftKeyDown"),
    ("net/minecraft/world/entity/Entity", "isVisuallySneaking", "()Z", "isCrouching"),
]


def simple(c):
    return c.rsplit("/", 1)[-1]


def accept(old, new):
    if old in ACCEPT:
        return ACCEPT[old] == new
    base = old.split("$")[0]
    if base != old and base in ACCEPT:                      # inner classes follow their outer class
        return new.startswith(ACCEPT[base]) and old[len(base):] == new[len(ACCEPT[base]):]
    if simple(old) == simple(new):                           # a package move (feature/*Config -> feature/configurations/*, renderer.entity.X -> model.X)
        return True
    if "levelgen/feature/" in old or "levelgen/placement/" in old:
        return new.endswith("DecoratorConfiguration") or new.endswith("FeatureConfiguration")
    if old.startswith("net/minecraft/client/renderer/chunk/") and "ChunkRenderDispatcher" in new:
        return True
    if old.startswith("net/minecraft/client/model/") and new.startswith("net/minecraft/client/model/geom/ModelPart$"):
        return True
    return False


def read_classes(version):
    f = FWD / version / "mc-classes.tsv"
    out = {}
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if line and not line.startswith("#"):
                p = line.split("\t")
                if len(p) >= 2:
                    out[p[0]] = p[1]
    return out


def read_hand(path):
    keep = []
    if path.exists():
        for line in path.read_text(encoding="utf-8").splitlines():
            if line.startswith("#"):
                continue
            if line.endswith("\thand"):
                keep.append(line)
    return keep


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--mojang-a", required=True)
    ap.add_argument("--mcp-a", required=True)
    ap.add_argument("--mojang-b", required=True)
    ap.add_argument("--mcp-b", required=True)
    ap.add_argument("--review")
    args = ap.parse_args()
    a, b = d.Version(args.mojang_a, args.mcp_a), d.Version(args.mojang_b, args.mcp_b)
    cmap, renamed, removed, added, mren, mgone, mtype = d.delta(a, b)
    out_dir = FWD / "1.14.4"
    out_dir.mkdir(parents=True, exist_ok=True)

    classes, review = {}, []
    for old, new in sorted(renamed.items()):
        if accept(old, new):
            classes[old] = new
        else:
            review.append(f"class\t{old}\t{new}")
    # this stage's classes first, then the later stages' (a name a later stage renames moves on)
    chain = [classes] + [read_classes(v) for v in LATER]

    def host(name):
        for m in chain:
            name = m.get(name, name)
        return name

    def host_desc(desc):
        return re.sub(r"L([^;]+);", lambda m: "L" + host(m.group(1)) + ";", desc)

    class_lines = ["# 1.14.4 -> 1.15.2 (forward stage Z0): class renames and moves (old TAB new TAB provenance). Keys are Mojang 1.14.4 names (Mcp1165Names.get(\"1.14.4\") put them there), values Mojang 1.15.2",
                   "# names; the later stages' tables move them on. Provenance: gen = tools/gen_forward_1144.py (replaced on every run), hand = curated; a hand row wins."]
    hand_c = read_hand(out_dir / "mc-classes.tsv")
    hand_keys = {l.split("\t")[0] for l in hand_c}
    class_lines += hand_c + [f"{o}\t{n}\tgen" for o, n in sorted(classes.items()) if o not in hand_keys]
    (out_dir / "mc-classes.tsv").write_text("\n".join(class_lines) + "\n", encoding="utf-8")

    member_lines = ["# 1.14.4 -> 1.15.2 (forward stage Z0): renamed methods and fields (owner TAB name TAB descriptor (fields: ':' + descriptor) TAB new name TAB provenance). Owners and descriptors in the",
                    "# names after every class rename of the chain. gen rows: tools/gen_forward_1144.py (replaced on every run); hand rows win. GlStateManager.x -> _x: the 1.16.5 stage routes _x on."]
    hand_m = read_hand(out_dir / "mc-members.tsv")
    seen = {tuple(l.split("\t")[:3]) for l in hand_m}
    rows, hand_rows = [], []
    for srg, (c, n, tc, nn) in sorted(mren.items(), key=lambda x: (x[1][0], x[1][1])):
        a_m = a.members[srg]
        if "#" in srg and not srg.startswith("func_"):
            pass
        kind = a_m[3]
        owner = host(a_m[0])
        key = (owner, n, (":" if kind == "f" else "") + host_desc(a_m[2]))
        if key in seen or n == nn or n.startswith("lambda$"):
            continue
        # only renames the generator can vouch for: the same id carries another name (MCP ids are stable across the two versions), or the 1.15 underscore family
        # (GlStateManager.x -> _x); a pairing by signature alone is ambiguous (GLX.init, pollEvents -> _setupNvFogDistance) and goes to the review file
        if srg not in b.members and nn != "_" + n:
            if (a_m[0], n) in HAND_PICKED:
                hand_rows.append(f"{key[0]}\t{key[1]}\t{key[2]}\t{nn}\thand")
            else:
                review.append(f"member\t{key[0]}\t{n}\t{key[2]}\t{nn}")
            continue
        seen.add(key)
        rows.append(f"{key[0]}\t{key[1]}\t{key[2]}\t{nn}\tgen")
    for o, n, ds, nn in HAND_EXTRA:
        hand_rows.append(f"{host(o)}\t{n}\t{host_desc(ds)}\t{nn}\thand")
    hand_m = hand_m + [r for r in hand_rows if tuple(r.split("\t")[:3]) not in {tuple(l.split("\t")[:3]) for l in hand_m}]
    (out_dir / "mc-members.tsv").write_text("\n".join(member_lines + hand_m + rows) + "\n", encoding="utf-8")
    print(f"mc-classes.tsv: {len(classes)} gen rows, {len(hand_c)} hand rows; mc-members.tsv: {len(rows)} gen rows, {len(hand_m)} hand rows; for review: {len(review)} class renames")
    if args.review:
        pathlib.Path(args.review).write_text("\n".join(review) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
