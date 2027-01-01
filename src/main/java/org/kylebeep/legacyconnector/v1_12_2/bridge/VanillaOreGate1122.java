package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.block.BlockStone;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.block.state.pattern.BlockMatcher;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * 1.12.2 mods turn vanilla ores off by denying Forge's {@code OreGenEvent.GenerateMinable} (CustomOreGen with
 * {@code vanillaOreGen = false}). The modern ores are placed features that never asked: before one is placed, the event for its
 * ore type is posted and a denied type is not placed (like {@code VanillaOreGate} for 1.7.10). Nothing is posted unless a
 * legacy mod listens for the event. The question goes out once for a chunk, after the events that stood before it.
 */
public final class VanillaOreGate1122 {
    private static final Map<PlacedFeature, Optional<OreGenEvent.GenerateMinable.EventType>> TYPES = new ConcurrentHashMap<>();

    /** The badlands' gold, which has a question of its own. */
    private static final java.util.Set<PlacedFeature> MORE_GOLD = ConcurrentHashMap.newKeySet();

    static {
        // keyed by the placed features (and answered from the registry) of one world's data packs
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            TYPES.clear();
            MORE_GOLD.clear();
        });
    }

    private VanillaOreGate1122() {}

    public static boolean allow(PlacedFeature feature, WorldGenLevel level, RandomSource random, BlockPos origin) {
        if (!MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.GenerateMinable.class)) return true;
        var type = TYPES.computeIfAbsent(feature, f -> level.registryAccess().registry(Registries.PLACED_FEATURE)
                .flatMap(r -> r.getResourceKey(f)).map(k -> k.location()).filter(id -> id.getNamespace().equals("minecraft"))
                .map(id -> {
                    if (id.getPath().equals("ore_gold_extra")) MORE_GOLD.add(f);
                    return typeOf(id.getPath());
                }));
        if (type.isEmpty()) return true;
        Object question = MORE_GOLD.contains(feature) ? org.kylebeep.legacyconnector.core.worldgen.EventOrder.Step.MORE_GOLD : type.get();
        Boolean denied = org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.denied(TerrainEvents1122.KINDS, level, origin.getX() >> 4, origin.getZ() >> 4, question);
        if (denied != null) return !denied;
        try { // a feature placed outside a chunk's decoration
            try (var step = WorldBridge1122.generation(level)) {
                return TerrainGen.generateOre(step.world(), new java.util.Random(origin.asLong()), generator(type.get()),
                        new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(origin.getX() & ~15, 0, origin.getZ() & ~15), type.get());
            }
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static final Map<OreGenEvent.GenerateMinable.EventType, WorldGenerator> GENERATORS = new ConcurrentHashMap<>();

    /** The generator 1.12.2 asked with, which a handler may look at or run: of the same block and number of blocks (the emerald's own class put one). */
    static WorldGenerator generator(OreGenEvent.GenerateMinable.EventType type) {
        return GENERATORS.computeIfAbsent(type, t -> switch (t) {
            case COAL -> new WorldGenMinable(Blocks.COAL_ORE.getDefaultState(), 17);
            case IRON -> new WorldGenMinable(Blocks.IRON_ORE.getDefaultState(), 9);
            case GOLD -> new WorldGenMinable(Blocks.GOLD_ORE.getDefaultState(), 9);
            case REDSTONE -> new WorldGenMinable(Blocks.REDSTONE_ORE.getDefaultState(), 8);
            case DIAMOND -> new WorldGenMinable(Blocks.DIAMOND_ORE.getDefaultState(), 8);
            case LAPIS -> new WorldGenMinable(Blocks.LAPIS_ORE.getDefaultState(), 7);
            case EMERALD -> new WorldGenMinable(Blocks.EMERALD_ORE.getDefaultState(), 1);
            case SILVERFISH -> new WorldGenMinable(Blocks.MONSTER_EGG.getDefaultState(), 9);
            case GRANITE -> new WorldGenMinable(stone(BlockStone.EnumType.GRANITE), 33);
            case DIORITE -> new WorldGenMinable(stone(BlockStone.EnumType.DIORITE), 33);
            case ANDESITE -> new WorldGenMinable(stone(BlockStone.EnumType.ANDESITE), 33);
            case DIRT -> new WorldGenMinable(Blocks.DIRT.getDefaultState(), 33);
            case GRAVEL -> new WorldGenMinable(Blocks.GRAVEL.getDefaultState(), 33);
            case QUARTZ -> new WorldGenMinable(Blocks.QUARTZ_ORE.getDefaultState(), 14, BlockMatcher.forBlock(Blocks.NETHERRACK));
            default -> null;
        });
    }

    private static IBlockState stone(BlockStone.EnumType kind) {
        return Blocks.STONE.getDefaultState().withProperty(BlockStone.VARIANT, kind);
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
        if (ore.startsWith("emerald")) return OreGenEvent.GenerateMinable.EventType.EMERALD;
        if (ore.startsWith("granite")) return OreGenEvent.GenerateMinable.EventType.GRANITE;
        if (ore.startsWith("diorite")) return OreGenEvent.GenerateMinable.EventType.DIORITE;
        if (ore.startsWith("andesite")) return OreGenEvent.GenerateMinable.EventType.ANDESITE;
        if (ore.equals("infested")) return OreGenEvent.GenerateMinable.EventType.SILVERFISH;
        if (ore.equals("dirt")) return OreGenEvent.GenerateMinable.EventType.DIRT;
        if (ore.equals("gravel")) return OreGenEvent.GenerateMinable.EventType.GRAVEL;
        if (ore.equals("quartz_nether") || ore.equals("quartz_deltas")) return OreGenEvent.GenerateMinable.EventType.QUARTZ;
        return null;
    }
}
