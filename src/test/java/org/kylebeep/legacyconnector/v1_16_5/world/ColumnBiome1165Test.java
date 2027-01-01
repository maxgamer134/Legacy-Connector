package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16 asked for the biome of a column once, one block above the ground, and that biome laid the whole column: run through the game's own surface step. */
class ColumnBiome1165Test {
    private static final int TOP = 195;
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
    }

    /** A nether-like column with a floor every 20 blocks, the highest ground at {@link #TOP}. */
    private static ProtoChunk floors() {
        // an empty chunk is filled with the plains of its registry
        MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(biomes, Biomes.PLAINS, lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value());
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        for (int y = 0; y <= TOP; y++) {
            if (y % 20 < 16) chunk.setBlockState(new BlockPos(3, y, 5), Blocks.NETHERRACK.defaultBlockState(), false);
        }
        return chunk;
    }

    /** The game's surface step on that column: {@code above} is the biome from {@code from} up, {@code below} the one under it. */
    private static ProtoChunk build(SurfaceRules.RuleSource rules, ResourceKey<Biome> above, ResourceKey<Biome> below, int from) {
        Holder<Biome> high = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(above);
        Holder<Biome> low = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(below);
        ProtoChunk chunk = floors();
        RandomState random = RandomState.create(lookup.asGetterLookup(), NoiseGeneratorSettings.NETHER, 1711L);
        random.surfaceSystem().buildSurface(random, new BiomeManager((x, y, z) -> low, 1711L) {
            @Override
            public Holder<Biome> getBiome(BlockPos pos) {
                return pos.getY() >= from ? high : low;
            }
        }, null, false, null, chunk, null, rules);
        return chunk;
    }

    private static int count(ProtoChunk chunk, java.util.function.Predicate<BlockState> of) {
        int n = 0;
        for (int y = 0; y < 256; y++) if (of.test(chunk.getBlockState(new BlockPos(3, y, 5)))) n++;
        return n;
    }

    private static SurfaceRules.RuleSource when(ResourceKey<Biome> biome, SurfaceRules.RuleSource then) {
        return SurfaceRules.ifTrue(new ColumnBiomeCondition1165(List.of(biome)), then);
    }

    private static SurfaceRules.RuleSource gold() {
        return SurfaceRules.state(Blocks.GOLD_BLOCK.defaultBlockState());
    }

    private static SurfaceRules.RuleSource iron() {
        return SurfaceRules.state(Blocks.IRON_BLOCK.defaultBlockState());
    }

    @Test
    void oneBiomeLaysTheWholeColumn() {
        int rock = count(floors(), s -> s.is(Blocks.NETHERRACK));
        ProtoChunk today = build(SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.isBiome(Biomes.NETHER_WASTES), iron()),
                SurfaceRules.ifTrue(SurfaceRules.isBiome(Biomes.BADLANDS), gold())), Biomes.BADLANDS, Biomes.NETHER_WASTES, 100);
        assertTrue(count(today, s -> s.is(Blocks.IRON_BLOCK)) > 0 && count(today, s -> s.is(Blocks.GOLD_BLOCK)) > 0, "the game's own condition asks at every height");

        ProtoChunk column = build(SurfaceRules.sequence(when(Biomes.NETHER_WASTES, iron()), when(Biomes.BADLANDS, gold())),
                Biomes.BADLANDS, Biomes.NETHER_WASTES, 100);
        assertEquals(rock, count(column, s -> s.is(Blocks.GOLD_BLOCK)));
        assertEquals(0, count(column, s -> s.is(Blocks.IRON_BLOCK)));
    }

    @Test
    void theBiomeIsAskedOneBlockAboveTheGround() {
        int rock = count(floors(), s -> s.is(Blocks.NETHERRACK));
        SurfaceRules.RuleSource rules = SurfaceRules.sequence(when(Biomes.NETHER_WASTES, iron()), when(Biomes.BADLANDS, gold()));
        assertEquals(rock, count(build(rules, Biomes.BADLANDS, Biomes.NETHER_WASTES, TOP + 1), s -> s.is(Blocks.GOLD_BLOCK)));
        assertEquals(rock, count(build(rules, Biomes.BADLANDS, Biomes.NETHER_WASTES, TOP + 2), s -> s.is(Blocks.IRON_BLOCK)));
    }

    private static LegacySurfaceRule1165 badlands() {
        return new LegacySurfaceRule1165(Optional.of("minecraft:badlands"), Optional.of(Blocks.RED_SAND.defaultBlockState()),
                Optional.of(Blocks.WHITE_TERRACOTTA.defaultBlockState()), Optional.of(Blocks.GRAVEL.defaultBlockState()),
                Blocks.NETHERRACK.defaultBlockState(), Blocks.LAVA.defaultBlockState(), 32);
    }

    private static boolean clay(BlockState state) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("terracotta") || state.is(Blocks.RED_SAND);
    }

    /** A builder runs in the columns of its biome only, not under the ground of its neighbour. */
    @Test
    void aBuilderStaysInItsOwnColumns() {
        SurfaceRules.RuleSource rules = SurfaceRules.sequence(when(Biomes.BADLANDS, badlands()));
        assertEquals(0, count(build(rules, Biomes.NETHER_WASTES, Biomes.BADLANDS, TOP - 30), ColumnBiome1165Test::clay));
        assertTrue(count(build(rules, Biomes.BADLANDS, Biomes.NETHER_WASTES, TOP - 1), ColumnBiome1165Test::clay) > 0);
    }

    /** Columns beside each other are asked each for themselves, and the next chunk begins anew. */
    @Test
    void everyColumnIsAskedItself() {
        SurfaceRules.RuleSource rules = SurfaceRules.sequence(when(Biomes.BADLANDS, gold()), when(Biomes.NETHER_WASTES, iron()));
        Holder<Biome> red = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.BADLANDS);
        Holder<Biome> nether = lookup.lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.NETHER_WASTES);
        RandomState random = RandomState.create(lookup.asGetterLookup(), NoiseGeneratorSettings.NETHER, 1711L);
        for (int chunks = 0; chunks < 2; chunks++) {
            boolean swapped = chunks == 1;
            ProtoChunk chunk = floors();
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) chunk.setBlockState(new BlockPos(x, 40, z), Blocks.NETHERRACK.defaultBlockState(), false);
            random.surfaceSystem().buildSurface(random, new BiomeManager((x, y, z) -> red, 1711L) {
                @Override
                public Holder<Biome> getBiome(BlockPos pos) {
                    return (pos.getX() + pos.getZ()) % 2 == 0 != swapped ? red : nether;
                }
            }, null, false, null, chunk, null, rules);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                assertEquals((x + z) % 2 == 0 != swapped ? Blocks.GOLD_BLOCK : Blocks.IRON_BLOCK, chunk.getBlockState(new BlockPos(x, 40, z)).getBlock(), x + " " + z);
            }
        }
    }
}
