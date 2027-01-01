package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * 1.7.10 mods turn vanilla ores off by denying Forge's {@code OreGenEvent.GenerateMinable} (CustomOreGen with
 * {@code vanillaOreGen = false}). The modern overworld's ores are placed features that never asked: before one of them is
 * placed, the event for its ore type is posted once for the chunk, after those that stood before it, and a denied type is not placed. Nothing is posted unless a
 * legacy mod listens for the event.
 */
public final class VanillaOreGate {
    private static final Map<PlacedFeature, Optional<OreGenEvent.GenerateMinable.EventType>> TYPES = new ConcurrentHashMap<>();

    static {
        // keyed by the placed features (and answered from the registry) of one world's data packs
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(TYPES::clear);
    }

    private VanillaOreGate() {}

    /** Whether the placed feature may run at {@code origin} (the event gets its own random: the feature's must not move). */
    public static boolean allow(PlacedFeature feature, WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.GenerateMinable.class)) return true;
        var type = TYPES.computeIfAbsent(feature, f -> level.registryAccess().registry(Registries.PLACED_FEATURE)
                .flatMap(r -> r.getResourceKey(f)).map(k -> k.location()).filter(id -> id.getNamespace().equals("minecraft"))
                .map(id -> typeOf(id.getPath())));
        if (type.isEmpty()) return true;
        Boolean denied = org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.denied(TerrainEvents1710.KINDS, level, origin.getX() >> 4, origin.getZ() >> 4, type.get());
        if (denied != null) return !denied;
        try { // a feature placed outside a chunk's decoration
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            return TerrainGen.generateOre(world, new java.util.Random(origin.asLong()), generator(type.get()), origin.getX() & ~15, origin.getZ() & ~15, type.get());
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static final Map<OreGenEvent.GenerateMinable.EventType, WorldGenerator> GENERATORS = new ConcurrentHashMap<>();

    /** The generator 1.7.10 asked with, which a handler may look at or run: of the same block and number of blocks. */
    static WorldGenerator generator(OreGenEvent.GenerateMinable.EventType type) {
        return GENERATORS.computeIfAbsent(type, t -> switch (t) {
            case COAL -> new WorldGenMinable(Blocks.coal_ore, 16);
            case IRON -> new WorldGenMinable(Blocks.iron_ore, 8);
            case GOLD -> new WorldGenMinable(Blocks.gold_ore, 8);
            case REDSTONE -> new WorldGenMinable(Blocks.redstone_ore, 7);
            case DIAMOND -> new WorldGenMinable(Blocks.diamond_ore, 7);
            case LAPIS -> new WorldGenMinable(Blocks.lapis_ore, 6);
            case DIRT -> new WorldGenMinable(Blocks.dirt, 32);
            case GRAVEL -> new WorldGenMinable(Blocks.gravel, 32);
            case QUARTZ -> new WorldGenMinable(Blocks.quartz_ore, 13, Blocks.netherrack);
            default -> null;
        });
    }

    static OreGenEvent.GenerateMinable.EventType typeOf(String path) {
        if (!path.startsWith("ore_")) return null;
        String ore = path.substring(4);
        if (ore.startsWith("coal")) return OreGenEvent.GenerateMinable.EventType.COAL;
        if (ore.startsWith("iron")) return OreGenEvent.GenerateMinable.EventType.IRON;
        if (ore.equals("gold_nether") || ore.equals("gold_deltas")) return null; // the old Nether had no gold and no question for it
        if (ore.startsWith("gold")) return OreGenEvent.GenerateMinable.EventType.GOLD;
        if (ore.startsWith("redstone")) return OreGenEvent.GenerateMinable.EventType.REDSTONE;
        if (ore.startsWith("diamond")) return OreGenEvent.GenerateMinable.EventType.DIAMOND;
        if (ore.startsWith("lapis")) return OreGenEvent.GenerateMinable.EventType.LAPIS;
        if (ore.equals("dirt")) return OreGenEvent.GenerateMinable.EventType.DIRT;
        if (ore.equals("gravel")) return OreGenEvent.GenerateMinable.EventType.GRAVEL;
        if (ore.equals("quartz_nether") || ore.equals("quartz_deltas")) return OreGenEvent.GenerateMinable.EventType.QUARTZ;
        return null;
    }
}
