package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The helpers that run a 1.16 generator's steps in 1.21.1's shapes (GeneratorBridge1165). */
class GeneratorBridge1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A 1.16 mod's own column: stone below y 64 at (5, 7) only. */
    private static final class ModColumn implements BlockGetter {
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return pos.getX() == 5 && pos.getZ() == 7 && pos.getY() < 64 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 256;
        }

        @Override
        public int getMinY() {
            return 0;
        }
    }

    @Test
    void aColumnOfAnyBlockGetterIsReadOverTheLevelHeight() {
        LevelHeightAccessor height = LevelHeightAccessor.create(0, 256);
        NoiseColumn column = GeneratorBridge1165.baseColumn((GeneratorBridge1165.Column) (x, z) -> new ModColumn(), 5, 7, height, null);
        assertEquals(Blocks.STONE.defaultBlockState(), column.getBlock(63));
        assertEquals(Blocks.AIR.defaultBlockState(), column.getBlock(64));
        // a 1.16 NoiseColumn is 1.21.1's (made at y 0): handed through as it is
        NoiseColumn own = new NoiseColumn(0, new BlockState[] {Blocks.DIRT.defaultBlockState()});
        assertSame(own, GeneratorBridge1165.column(own, 0, 0, height));
    }

    @Test
    void aStepThatThrowsLeavesTheChunk() throws Exception {
        GeneratorBridge1165.Fill broken = (level, structures, chunk) -> { throw new IllegalStateException("mod bug"); };
        assertEquals(null, GeneratorBridge1165.fillFromNoise(broken, null, null, null, null).get(), "answers the chunk it got, never throws");
        NoiseColumn air = GeneratorBridge1165.baseColumn((GeneratorBridge1165.Column) (x, z) -> { throw new IllegalStateException(); }, 0, 0,
                LevelHeightAccessor.create(0, 16), null);
        assertEquals(Blocks.AIR.defaultBlockState(), air.getBlock(3));
    }

    @Test
    void theCarverStepKeepsItsArgumentsForTheSuperCall() {
        AtomicInteger ran = new AtomicInteger();
        GeneratorBridge1165.Carvers mod = (seed, biomes, chunk, step) -> {
            ran.incrementAndGet();
            assertEquals(42L, seed);
        };
        GeneratorBridge1165.applyCarvers(mod, null, 42L, null, null, null, null, legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving.AIR);
        assertEquals(1, ran.get());
        // outside a carver step a super call has no region: nothing is carved, nothing thrown
        GeneratorBridge1165.applyCarvers((net.minecraft.world.level.chunk.ChunkGenerator) null, 0L, null, (ChunkAccess) null,
                legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving.AIR);
    }

    @Test
    void spawnListsAndDefaults() {
        assertTrue(GeneratorBridge1165.spawners(null).isEmpty());
        assertEquals(0, GeneratorBridge1165.getMinY(new Object()));
        assertEquals(256, GeneratorBridge1165.getGenDepth(new Object()));
        assertEquals(63, GeneratorBridge1165.getSeaLevel(new Object()));
        GeneratorBridge1165.spawnOriginalMobs(new Object(), null);
        MobSpawnSettings.SpawnerData zombie = new MobSpawnSettings.SpawnerData(net.minecraft.world.entity.EntityType.ZOMBIE, 5, 1, 2);
        assertEquals(List.of(zombie), GeneratorBridge1165.spawners(List.of(zombie)).unwrap());
        assertEquals(null, GeneratorBridge1165.region(null));
        LevelAccessor none = GeneratorBridge1165.levelOf((StructureManager) null);
        assertEquals(null, none);
    }

    private abstract static class Carves extends net.minecraft.world.level.chunk.ChunkGenerator {
        Carves() {
            super(null);
        }

        @Override
        public void applyCarvers(net.minecraft.server.level.WorldGenRegion region, long seed, net.minecraft.world.level.levelgen.RandomState random,
                net.minecraft.world.level.biome.BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
                legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {}
    }

    private abstract static class CarvesOverNoise extends net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator {
        CarvesOverNoise() {
            super(null, null);
        }

        @Override
        public void applyCarvers(net.minecraft.server.level.WorldGenRegion region, long seed, net.minecraft.world.level.levelgen.RandomState random,
                net.minecraft.world.level.biome.BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
                legacyconnector.v1_21_1.net.minecraft.world.level.levelgen.Carving step) {}
    }

    /** super.applyCarvers of a generator directly over ChunkGenerator, whose method is abstract in 1.21.1, is 1.16's own carving; over the noise generator it is that one's. */
    @Test
    void theCarvingStepAboveAGenerator() {
        assertEquals(false, GeneratorBridge1165.carversAbove(Carves.class));
        assertTrue(GeneratorBridge1165.carversAbove(CarvesOverNoise.class));
    }
}
