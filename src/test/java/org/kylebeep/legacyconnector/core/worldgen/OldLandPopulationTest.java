package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.levelgen.BelowZeroRetrogen;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** Land the old game made and populated is not populated again when the game gives it its new depths. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OldLandPopulationTest {
    private static final AtomicInteger RUNS = new AtomicInteger();
    private static final Object GENERATOR = new Object();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (Block b : new Block[] {Blocks.BRICKS, Blocks.GRASS_BLOCK, Blocks.STONE}) {
            if (Block.BLOCK_STATE_REGISTRY.getId(b.defaultBlockState()) < 0) Block.BLOCK_STATE_REGISTRY.add(b.defaultBlockState());
        }
    }

    /** An overworld chunk of 1.7.10 with its bedrock, through the game's own upgrade. */
    private static BelowZeroRetrogen upgraded(boolean populated, boolean lit) {
        byte[] blocks = new byte[4096];
        Arrays.fill(blocks, 0, 256, (byte) 7);
        Arrays.fill(blocks, 256, 1024, (byte) 1);
        blocks[1024] = 98;
        CompoundTag section = new CompoundTag(), level = new CompoundTag(), root = new CompoundTag();
        section.putByte("Y", (byte) 0);
        section.putByteArray("Blocks", blocks);
        for (String light : List.of("Data", "BlockLight", "SkyLight")) section.putByteArray(light, new byte[2048]);
        ListTag sections = new ListTag();
        sections.add(section);
        level.putBoolean("TerrainPopulated", populated);
        level.putBoolean("LightPopulated", lit);
        level.put("Sections", sections);
        level.put("Entities", new ListTag());
        level.put("TileEntities", new ListTag());
        level.putByteArray("Biomes", new byte[256]);
        level.putIntArray("HeightMap", new int[256]);
        root.put("Level", level);
        // what ChunkStorage.upgradeChunkTag does
        root = DataFixTypes.CHUNK.update(DataFixers.getDataFixer(), root, -1, 1493);
        ChunkStorage.injectDatafixingContext(root, Level.OVERWORLD, Optional.of(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.CHUNK_GENERATOR, Identifier.withDefaultNamespace("noise"))));
        root = DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), root, 1493);
        assertEquals("minecraft:empty", root.getStringOr("Status", ""), "it is generated again");
        return BelowZeroRetrogen.read(root.getCompoundOrEmpty("below_zero_retrogen"));
    }

    private static GenRegionForTests region(BelowZeroRetrogen retrogen) throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        ((ProtoChunk) region.getChunk(0, 0)).setBelowZeroRetrogen(retrogen);
        ((ProtoChunk) region.getChunk(0, 0)).setPersistedStatus(ChunkStatus.CARVERS); // what the features step finds
        return region;
    }

    private static LegacyGeneratorFeature feature() throws ReflectiveOperationException {
        Identifier id = Identifier.parse("a:legacy_worldgen/old_land_test");
        var byId = LegacyGenerators.class.getDeclaredField("BY_ID");
        byId.setAccessible(true);
        @SuppressWarnings("unchecked")
        var map = (java.util.Map<Identifier, LegacyGenerators.Generator>) byId.get(null);
        map.put(id, new LegacyGenerators.Generator(GENERATOR, "a", (level, x, z) -> RUNS.incrementAndGet()));
        return new LegacyGeneratorFeature();
    }

    private static int runs(WorldGenRegion region) throws ReflectiveOperationException {
        RUNS.set(0);
        feature().place(new FeaturePlaceContext<>(Optional.empty(), region, null, null, BlockPos.ZERO,
                new LegacyGeneratorFeature.Config(Identifier.parse("a:legacy_worldgen/old_land_test"))));
        return RUNS.get();
    }

    /** 1.7.10 saved a chunk populated and not lit yet as well: its mark is gone once its features step is over, so nothing may wait for a later step. */
    @Test
    void aModsGeneratorRunsOnlyWhereTheOldGameHadNotRunIt() throws Exception {
        assertEquals(ChunkStatus.SPAWN, upgraded(true, true).targetStatus());
        assertEquals(ChunkStatus.FEATURES, upgraded(true, false).targetStatus());
        assertEquals(ChunkStatus.CARVERS, upgraded(false, false).targetStatus());
        assertEquals(0, runs(region(upgraded(true, true))), "populated");
        assertEquals(0, runs(region(upgraded(true, false))), "populated, light unfinished");
        assertEquals(1, runs(region(upgraded(false, false))), "not populated by the old game");
        assertEquals(1, runs(region(null)), "new land");
    }

    /** What any legacy code writes past the region of old land is refused above the old floor, as inside the region. */
    @Test
    void aBlockPastTheRegionOfOldLandDoesNotWaitForItsChunk() throws Exception {
        for (boolean old : new boolean[] {true, false}) {
            var region = region(old ? upgraded(true, true) : null);
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            var world1122 = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
            BlockPos above = new BlockPos(40, 70, 5), other = new BlockPos(41, 70, 5);
            DeferredGenWrites.dropped(() -> {
                world.setBlock(40, 70, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass, 0, 2);
                world1122.setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(41, 70, 5),
                        legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS.getDefaultState(), 2);
                for (BlockPos at : List.of(above, other)) {
                    var waits = DeferredGenWrites.pendingState(region.getLevel(), at);
                    if (old) assertNull(waits, "1.7.10 and 1.12.2: " + at);
                    else assertNotNull(waits, "1.7.10 and 1.12.2: " + at);
                }
            });
            assertEquals(old, RegionChunks.oldLand(region, 70));
            assertFalse(RegionChunks.oldLand(region, -20), "the new depths are generated");
        }
    }

    /** The feature that runs the rest (terrain events, the deep layer) still runs there, in the chunk's own step. */
    @Test
    void theCatchAllIsNotPutOff() throws Exception {
        List<Integer> seen = new ArrayList<>();
        LegacyWorldGenFeature.addDecorator((level, x, z, seed) -> seen.add(x));
        var feature = new LegacyWorldGenFeature(Codec.unit(NoneFeatureConfiguration.INSTANCE));
        var region = region(upgraded(true, false));
        Allocated.set(region, WorldGenRegion.class, "level", region.getLevel());
        assertTrue(RegionChunks.populatedBefore(region));
        feature.place(new FeaturePlaceContext<>(Optional.empty(), region, null, null, BlockPos.ZERO, NoneFeatureConfiguration.INSTANCE));
        assertEquals(List.of(0), seen);
    }
}
