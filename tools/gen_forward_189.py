#!/usr/bin/env python3
"""Generates loader/src/main/resources/legacyconnector/forward/1.8.9/class-renames.tsv: the classes of Minecraft/Forge 1.8.9 the 1.12.2 API moved or renamed.

usage: gen_forward_189.py <mcp-1.8.9-srg.zip> [--used report.json] [--write] [--members <mcp_stable-22-1.8.9.zip> <mcp_stable-39-1.12.zip>]

<mcp-1.8.9-srg.zip> is de.oceanlabs.mcp:mcp:1.8.9:srg from maven.minecraftforge.net (never committed): its joined.srg lists every class of 1.8.9 under the MCP
names mods were compiled against. Each class the 1.12.2 shim lacks is paired by, in order: the hand table below (renames MCP made), a rule (packets
`S35PacketUpdateTileEntity` -> `SPacketUpdateTileEntity`, `BiomeGenX` -> `BiomeX`, `EntityXFX` -> `ParticleX`), a unique simple name (package moves). What stays unpaired is
printed (with the number of corpus jars that use it when --used is given, the JSON of tools/compat/forward_delta.py --json): classes 1.12 removed, that the
layer synthesizes or needs a shim class for. The table is committed; this script is the way it was made.
"""
import argparse, collections, json, pathlib, re, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
HIER = ROOT / "loader/src/main/resources/legacyconnector/legacy/1.12.2/hierarchy.txt"
OUT = ROOT / "loader/src/main/resources/legacyconnector/forward/1.8.9/class-renames.tsv"
M = "net/minecraft/"

# renames MCP made between 1.8.9 and 1.12.2 (and moves a simple name cannot find)
MANUAL = {
    M + "util/IChatComponent": M + "util/text/ITextComponent",
    M + "util/IChatComponent$Serializer": M + "util/text/ITextComponent$Serializer",
    M + "util/ChatComponentText": M + "util/text/TextComponentString",
    M + "util/ChatComponentTranslation": M + "util/text/TextComponentTranslation",
    M + "util/ChatComponentStyle": M + "util/text/TextComponentBase",
    M + "util/ChatComponentScore": M + "util/text/TextComponentScore",
    M + "util/ChatComponentSelector": M + "util/text/TextComponentSelector",
    M + "util/ChatStyle": M + "util/text/Style",
    M + "util/EnumChatFormatting": M + "util/text/TextFormatting",
    M + "util/StatCollector": M + "util/text/translation/I18n",
    M + "util/MovingObjectPosition": M + "util/math/RayTraceResult",
    M + "util/MovingObjectPosition$MovingObjectType": M + "util/math/RayTraceResult$Type",
    M + "util/Vec3": M + "util/math/Vec3d",
    M + "util/EnumWorldBlockLayer": M + "util/BlockRenderLayer",
    M + "block/state/BlockState": M + "block/state/BlockStateContainer",
    M + "block/state/BlockState$StateImplementation": M + "block/state/BlockStateContainer$StateImplementation",
    M + "client/renderer/WorldRenderer": M + "client/renderer/BufferBuilder",
    M + "server/management/ServerConfigurationManager": M + "server/management/PlayerList",
    M + "server/dedicated/DedicatedPlayerList": M + "server/dedicated/DedicatedPlayerList",
    M + "world/biome/BiomeGenBase": M + "world/biome/Biome",
    M + "world/IWorldAccess": M + "world/IWorldEventListener",
    M + "client/gui/GuiSelectWorld": M + "client/gui/GuiWorldSelection",
    M + "world/biome/BiomeGenBase$SpawnListEntry": M + "world/biome/Biome$SpawnListEntry",
    M + "world/biome/BiomeGenBase$TempCategory": M + "world/biome/Biome$TempCategory",
    M + "world/biome/BiomeGenBase$Height": M + "world/biome/Biome$BiomeProperties",
    M + "world/biome/WorldChunkManager": M + "world/biome/BiomeProvider",
    M + "world/biome/WorldChunkManagerHell": M + "world/biome/BiomeProviderSingle",
    M + "world/ChunkCoordIntPair": M + "util/math/ChunkPos",
    M + "world/gen/ChunkProviderGenerate": M + "world/gen/ChunkGeneratorOverworld",
    M + "world/gen/ChunkProviderHell": M + "world/gen/ChunkGeneratorHell",
    M + "world/gen/ChunkProviderEnd": M + "world/gen/ChunkGeneratorEnd",
    M + "world/gen/ChunkProviderFlat": M + "world/gen/ChunkGeneratorFlat",
    M + "world/gen/ChunkProviderSettings": M + "world/gen/ChunkGeneratorSettings",
    M + "world/gen/ChunkProviderSettings$Factory": M + "world/gen/ChunkGeneratorSettings$Factory",
    M + "world/gen/ChunkProviderDebug": M + "world/gen/ChunkGeneratorDebug",
    # the birch generator was named for the forest biome until 1.9
    M + "world/gen/feature/WorldGenForest": M + "world/gen/feature/WorldGenBirchTree",
    M + "client/particle/EffectRenderer": M + "client/particle/ParticleManager",
    M + "client/particle/EntityFX": M + "client/particle/Particle",
    M + "block/Block$SoundType": M + "block/SoundType",
    # 1.9 gave the name to a new class for all six sides
    M + "block/BlockDirectional": M + "block/BlockHorizontal",
    M + "item/ItemEditableBook": M + "item/ItemWrittenBook",
    M + "entity/ai/attributes/ServersideAttributeMap": M + "entity/ai/attributes/AttributeMap",
    M + "client/renderer/entity/RendererLivingEntity": M + "client/renderer/entity/RenderLivingBase",
    M + "inventory/IInvBasic": M + "inventory/IInventoryChangedListener",
    M + "inventory/ICrafting": M + "inventory/IContainerListener",
    M + "server/management/ItemInWorldManager": M + "server/management/PlayerInteractionManager",
    M + "entity/ai/attributes/BaseAttributeMap": M + "entity/ai/attributes/AbstractAttributeMap",
    M + "entity/ai/EntityAIAttackOnCollide": M + "entity/ai/EntityAIAttackMelee",
    M + "entity/ai/EntityAIArrowAttack": M + "entity/ai/EntityAIAttackRanged",
    M + "entity/ai/EntityAIFollowOwner": M + "entity/ai/EntityAIFollowOwner",
    M + "pathfinding/PathEntity": M + "pathfinding/Path",
    M + "client/audio/SoundEventAccessorComposite": M + "client/audio/SoundEventAccessor",
    M + "client/resources/model/IBakedModel": M + "client/renderer/block/model/IBakedModel",
    M + "client/renderer/entity/RenderItem": M + "client/renderer/RenderItem",
    M + "client/gui/achievement/GuiAchievement": M + "client/gui/toasts/GuiToast",
    M + "scoreboard/GoalColor": M + "scoreboard/ScoreCriteriaColored",
    M + "scoreboard/IScoreObjectiveCriteria": M + "scoreboard/IScoreCriteria",
    M + "scoreboard/IScoreObjectiveCriteria$EnumRenderType": M + "scoreboard/IScoreCriteria$EnumRenderType",
    M + "scoreboard/ScoreDummyCriteria": M + "scoreboard/ScoreCriteria",
    M + "scoreboard/ScoreHealthCriteria": M + "scoreboard/ScoreCriteriaHealth",
    M + "stats/StatFileWriter": M + "stats/StatisticsManager",
    M + "stats/StatisticsFile": M + "stats/StatisticsManagerServer",
    M + "command/server/CommandBlockLogic": M + "tileentity/CommandBlockBaseLogic",
    M + "command/PlayerSelector": M + "command/EntitySelector",
    M + "util/WeightedRandomChestContent": M + "util/WeightedRandomChestContent",
    M + "util/LongHashMap": M + "util/LongHashMap",
    M + "entity/boss/BossStatus": M + "entity/boss/BossStatus",
    M + "block/state/pattern/BlockHelper": M + "block/state/pattern/BlockMatcher",
    M + "block/state/pattern/BlockStateHelper": M + "block/state/pattern/BlockStateMatcher",
    M + "client/entity/EntityClientPlayerMP": M + "client/entity/EntityPlayerSP",
    M + "item/ItemReed": M + "item/ItemBlockSpecial",
    M + "client/stream/ChatController": M + "client/stream/IStream",
    M + "client/network/OldServerPinger": M + "client/network/ServerPinger",
    M + "world/storage/SaveFormatComparator": M + "world/storage/WorldSummary",
    M + "world/SpawnerAnimals": M + "world/WorldEntitySpawner",
    M + "client/renderer/texture/IIconRegister": M + "client/renderer/texture/TextureMap",
    M + "network/play/client/C08PacketPlayerBlockPlacement": M + "network/play/client/CPacketPlayerTryUseItemOnBlock",
    M + "network/play/server/S29PacketSoundEffect": M + "network/play/server/SPacketCustomSound",
    M + "network/play/server/S3FPacketCustomPayload": M + "network/play/server/SPacketCustomPayload",
    M + "network/play/client/C17PacketCustomPayload": M + "network/play/client/CPacketCustomPayload",
    # 1.8 numbered the inner packets too, and called the state of the status packet EnumState
    M + "network/play/client/C03PacketPlayer$C04PacketPlayerPosition": M + "network/play/client/CPacketPlayer$Position",
    M + "network/play/client/C03PacketPlayer$C05PacketPlayerLook": M + "network/play/client/CPacketPlayer$Rotation",
    M + "network/play/client/C03PacketPlayer$C06PacketPlayerPosLook": M + "network/play/client/CPacketPlayer$PositionRotation",
    M + "network/play/client/C16PacketClientStatus$EnumState": M + "network/play/client/CPacketClientStatus$State",
    # an icon on a map: type, x, z, rotation
    M + "util/Vec4b": M + "world/storage/MapDecoration",
    "net/minecraftforge/common/ChestGenHooks": "net/minecraftforge/common/ChestGenHooks",
    "net/minecraftforge/fluids/FluidContainerRegistry": "net/minecraftforge/fluids/FluidContainerRegistry",
    "net/minecraftforge/client/ClientCommandHandler": "net/minecraftforge/client/ClientCommandHandler",
    "net/minecraftforge/client/model/IPerspectiveAwareModel": M + "client/renderer/block/model/IBakedModel",
    "net/minecraftforge/client/model/IPerspectiveAwareModel$MapWrapper": "net/minecraftforge/client/model/PerspectiveMapWrapper",
    "net/minecraftforge/fml/common/registry/FMLControlledNamespacedRegistry": "net/minecraftforge/fml/common/registry/FMLControlledNamespacedRegistry",
    "net/minecraftforge/fml/common/registry/RegistryDelegate": "net/minecraftforge/registries/IRegistryDelegate",
    "net/minecraftforge/fml/common/registry/IForgeRegistryEntry": "net/minecraftforge/registries/IForgeRegistryEntry",
    "net/minecraftforge/fml/common/registry/IForgeRegistryEntry$Impl": "net/minecraftforge/registries/IForgeRegistryEntry$Impl",
    "net/minecraftforge/fml/common/gameevent/PlayerEvent": "net/minecraftforge/fml/common/gameevent/PlayerEvent",
}
# Forge's own classes are not in the SRG list (only Minecraft's are): these rows are written as they stand
FORGE = {"net/minecraftforge/client/model/IFlexibleBakedModel": M + "client/renderer/block/model/IBakedModel"}
# renamed between 1.8.9 and 1.9 under another SRG name, so the class list does not pair them
FORGE.update({M + "entity/player/EntityPlayer$EnumStatus": M + "entity/player/EntityPlayer$SleepResult",
              M + "server/management/PlayerManager": M + "server/management/PlayerChunkMap",
              M + "server/management/PlayerManager$PlayerInstance": M + "server/management/PlayerChunkMapEntry"})
FORGE.update({"net/minecraftforge/client/model/" + c: "net/minecraftforge/common/model/" + c for c in ("IModelPart", "IModelState", "ITransformation", "TRSRTransformation")})
FORGE.update({"net/minecraftforge/event/terraingen/ChunkProviderEvent" + c: "net/minecraftforge/event/terraingen/ChunkGeneratorEvent" + c for c in ("", "$InitNoiseField", "$ReplaceBiomeBlocks")})
# particles whose 1.9 name is not Entity<X>FX -> Particle<X> (their inner factories follow the outer class)
P = M + "client/particle/"
PARTICLES = {P + a: P + b for a, b in {
    "EntityAuraFX": "ParticleSuspendedTown", "EntityCrit2FX": "ParticleCrit", "EntityDropParticleFX": "ParticleDrip",
    "EntityEnchantmentTableParticleFX": "ParticleEnchantmentTable", "EntityExplodeFX": "ParticleExplosion", "EntityFirework": "ParticleFirework",
    "EntityFishWakeFX": "ParticleWaterWake", "EntityHugeExplodeFX": "ParticleExplosionHuge", "EntityLargeExplodeFX": "ParticleExplosionLarge",
    "EntityParticleEmitter": "ParticleEmitter", "EntityPickupFX": "ParticleItemPickup", "EntityReddustFX": "ParticleRedstone",
    "EntitySmokeFX": "ParticleSmokeNormal", "EntitySpellParticleFX": "ParticleSpell", "MobAppearance": "ParticleMobAppearance"}.items()}
MANUAL.update({P + "EntityFirework$SparkFX": P + "ParticleFirework$Spark", P + "EntityFirework$OverlayFX": P + "ParticleFirework$Overlay",
               P + "EntityFirework$StarterFX": P + "ParticleFirework$Starter"})
# client classes 1.9 renamed under another simple name (a sound event's entry, the two halves of a block definition)
MANUAL.update({M + "client/" + a: M + "client/" + b for a, b in {
    "resources/data/IMetadataSerializer": "resources/data/MetadataSerializer",
    "audio/SoundPoolEntry": "audio/Sound",
    "renderer/entity/ArmorStandRenderer": "renderer/entity/RenderArmorStand",
    "renderer/block/model/ModelBlockDefinition$Variants": "renderer/block/model/VariantList",
    "renderer/block/model/ModelBlockDefinition$Variant": "renderer/block/model/Variant",
    "renderer/block/model/ModelBlockDefinition$Variant$Deserializer": "renderer/block/model/Variant$Deserializer"}.items()})
# 1.8.9 classes whose 1.12.2 equivalents do not exist (removed or reshaped): never paired by simple name, left to the shim and the synthesizer
NO_PAIR = {M + "util/MathHelper$1", "net/minecraftforge/fml/common/event/FMLMissingMappingsEvent"}

PACKET = re.compile(r"^(net/minecraft/network/(?:play|login|handshake|status)/(?:server|client))/([SC])[0-9A-F]{2}Packet(\w+?)(\$.*)?$")
BIOME = re.compile(r"^(net/minecraft/world/biome)/BiomeGen(\w+)$")
FX = re.compile(r"^(net/minecraft/client/particle)/Entity(\w+?)FX(\$.*)?$")
PREFIXES = ("net/minecraft/", "net/minecraftforge/")


def load(srg):
    with zipfile.ZipFile(srg) as z:
        text = z.read("joined.srg").decode("utf-8")
    return sorted({line.split()[2] for line in text.splitlines() if line.startswith("CL:")})


def csv_names(zpath):
    import csv, io
    names = {}
    with zipfile.ZipFile(zpath) as z:
        for row in csv.reader(io.StringIO(z.read("methods.csv").decode("utf-8", "replace"))):
            if row and row[0] != "searge":
                names[row[0]] = row[1]
    return names


def words(n):
    return {w.lower() for w in re.findall(r"[A-Z]?[a-z0-9]+|[A-Z]+(?![a-z])", n) if len(w) >= 3 and w.lower() not in ("get", "set", "has", "can", "does", "add", "the")}


def similar(a, b):
    """Two names that share a word (provideChunk / generateChunk): a bijection of one vanished and one new method is only a rename when the names say so."""
    return bool(words(a) & words(b)) or a.lower() in b.lower() or b.lower() in a.lower()


def members(a, renames, old):
    """member-renames.tsv: `M owner name desc newName` (owner and desc as the 1.12.2 shim names them, name as the loader's chain yields it for the jar)."""
    shim = {}
    supers = {}
    for line in HIER.read_text(encoding="utf-8").splitlines():
        p = line.split()
        if len(p) >= 4:
            supers[p[0]] = [p[1]] + ([] if p[2] == "-" else p[2].split(","))
    meth = collections.defaultdict(set)
    for line in (HIER.parent / "methods.txt").read_text(encoding="utf-8").splitlines():
        p = line.split()
        if len(p) >= 3:
            meth[p[0]].add((p[1], p[2]))
    n8, n12 = csv_names(a.members[0]), csv_names(a.members[1])
    with zipfile.ZipFile(a.srg) as z:
        srg = z.read("joined.srg").decode("utf-8").splitlines()

    def fin(c):
        return renames.get(c, c)

    def find_desc(d):
        return re.sub(r"L([^;]+);", lambda m: "L" + fin(m.group(1)) + ";", d)

    def chain(c):
        seen, todo, out = set(), [c], []
        while todo:
            x = todo.pop()
            if x in seen:
                continue
            seen.add(x)
            out.append(x)
            todo.extend(supers.get(x, []))
        return out

    old_by_class = collections.defaultdict(set)
    entries = []
    for line in srg:
        if not line.startswith("MD:"):
            continue
        parts = line.split()
        owner, sid = parts[3].rsplit("/", 1)
        if not owner.startswith(PREFIXES):
            continue
        fo, fd = fin(owner), find_desc(parts[4])
        name = n8.get(sid, sid)
        old_by_class[fo].add((name, fd))
        if sid.startswith("func_") and sid not in n12:
            entries.append((fo, name, fd))
    rows, ambiguous = [], 0
    for fo, name, fd in entries:
        if fo not in supers:
            continue
        hier = chain(fo)
        have = {(n, d) for h in hier for (n, d) in meth.get(h, ()) if d == fd}
        old = {(n, d) for h in hier for (n, d) in old_by_class.get(h, ()) if d == fd}
        removed = {n for (n, d) in old if (n, d) not in have}
        new = {n for (n, d) in have if (n, d) not in old and not n.startswith("<")}
        # a bijection: exactly one method with this descriptor vanished from the owner's hierarchy and exactly one appeared
        if len(removed) == 1 and len(new) == 1 and name in removed and similar(name, next(iter(new))):
            rows.append(f"M\t{fo}\t{name}\t{fd}\t{next(iter(new))}")
        elif name in removed and new:
            ambiguous += 1
    out = ROOT / "loader/src/main/resources/legacyconnector/forward/1.8.9/member-renames.tsv"
    out.write_text("# Generated by tools/gen_forward_189.py --members (do not edit; manual rules go to member-manual.tsv)\n# M owner name desc newName: SRG ids 1.12.2 lacks, paired with the one same-descriptor method of the shim's owner hierarchy; owner and desc in 1.12.2 class names\n"
                   + "\n".join(sorted(set(rows))) + "\n", encoding="utf-8")
    print(f"member renames: {len(set(rows))} written, {ambiguous} ambiguous (several same-descriptor candidates) -> {out}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("srg")
    ap.add_argument("--used")
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--members", nargs=2, metavar=("MCP189", "MCP112"), help="also write forward/1.8.9/member-renames.tsv: methods whose SRG id 1.12.2 lacks, paired with the one same-descriptor method of the shim's owner hierarchy")
    a = ap.parse_args()
    shim = {line.split()[0] for line in HIER.read_text(encoding="utf-8").splitlines() if line.strip()}
    old = [c for c in load(a.srg) if c.startswith(PREFIXES) and not re.search(r"\$\d+$", c)]
    by_simple = collections.defaultdict(list)
    for c in shim:
        if c.startswith(PREFIXES) and "$" not in c:
            by_simple[c.rsplit("/", 1)[-1]].append(c)
    out, unpaired = {}, []
    for c in old:
        if c in MANUAL:
            t = MANUAL[c]
        elif c in shim:
            continue
        else:
            t = None
            m = PACKET.match(c)
            if m:
                t = f"{m.group(1)}/{m.group(2)}Packet{m.group(3)}{m.group(4) or ''}"
            elif BIOME.match(c):
                m = BIOME.match(c)
                t = f"{m.group(1)}/Biome{m.group(2)}"
            elif c.partition("$")[0] in PARTICLES:
                outer, sep, inner = c.partition("$")
                t = PARTICLES[outer] + sep + inner
            elif FX.match(c):
                m = FX.match(c)
                t = f"{m.group(1)}/Particle{m.group(2)}{m.group(3) or ''}"
            if t is None or t not in shim:
                outer, _, inner = c.partition("$")
                cands = by_simple.get(outer.rsplit("/", 1)[-1], [])
                t = (cands[0] + ("$" + inner if inner else "")) if len(cands) == 1 and c not in NO_PAIR else None
        if t is None or t not in shim or t == c:
            if c not in shim:
                unpaired.append(c)
            continue
        out[c] = t
    if a.members:
        members(a, out, old)
    used = {}
    if a.used:
        data = json.load(open(a.used, encoding="utf-8"))
        used = {k: len(v) for k, v in data.get("class", {}).items()}
    print(f"1.8.9 classes: {len(old)}, paired: {len(out)}, unpaired (not in the 1.12.2 shim, no pairing): {len(unpaired)}")
    for c in sorted(unpaired, key=lambda x: (-used.get(x, 0), x)):
        if used.get(c) or not a.used:
            print(f"  {used.get(c, 0):3d} {c}")
    if a.write:
        lines = ["# Forge 1.8.9 -> 1.12.2 class renames (old<TAB>new, internal names): classes MCP renamed or moved between 1.8.9 and 1.12.2, generated by tools/gen_forward_189.py from the 1.8.9 SRG class list",
                 "# (hand table + packet / BiomeGen / FX rules + unique simple names). Targets are checked against legacy/1.12.2/hierarchy.txt by Mc189JarsTest. Classes 1.12 removed are not listed:",
                 "# the shim (ChestGenHooks, FluidContainerRegistry, DataWatcher facade, ...) or the synthesizer stands in for them. Applied after the 1.11.2/1.10.2/1.9.4 tables, which map the older names they know."]
        lines += [f"{k}\t{v}" for k, v in sorted(out.items())]
        lines.append("# Forge's own classes are not in the SRG list; these are the hand rows of tools/gen_forward_189.py (FORGE)")
        lines += [f"{k}\t{v}" for k, v in sorted(FORGE.items())]
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"wrote {OUT} ({len(out)} rows)")


if __name__ == "__main__":
    main()
