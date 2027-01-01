package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;

/** 1.12.2 told a tile entity {@code onChunkUnload} when its chunk went, and {@code invalidate} only when the tile entity itself was taken out. */
class ChunkUnload1122Test {
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static class Tile extends TileEntity {
        int unloaded;
        int invalidated;
        int told;

        @Override
        public void updateContainingBlockInfo() {
            super.updateContainingBlockInfo();
            told++;
        }

        @Override
        public void onChunkUnload() {
            unloaded++;
        }

        @Override
        public void invalidate() {
            super.invalidate();
            invalidated++;
        }
    }

    private static Legacy1122BlockEntity host(TileEntity te) {
        Legacy1122BlockEntity host = new Legacy1122BlockEntity(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        host.mcc$setLegacy(te);
        return host;
    }

    @Test
    void anUnloadedChunkDoesNotInvalidateItsTileEntities() {
        Tile te = new Tile();
        Legacy1122BlockEntity host = host(te);
        host.onChunkUnloaded();
        host.setRemoved();
        assertEquals(1, te.unloaded);
        assertEquals(0, te.invalidated);
        assertFalse(te.isInvalid());
        assertTrue(host.isRemoved());
    }

    /** What a tile entity read about its block too early is cleared when the block stands. */
    @Test
    void aPlacedTileEntityIsToldItsBlock() {
        Tile te = new Tile();
        Legacy1122BlockEntity host = host(te);
        int told = te.told;
        host.mcc$toldItsBlock(false);
        assertEquals(told + 1, te.told);
    }

    /** The other half of a machine may stand in the same chunk; without the chunk in reach the server loaded it again, which unloaded again. */
    @Test
    void aTileEntityThatLooksAroundWhileItsChunkGoesFindsTheChunk() throws Exception {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withServer();
        var chunk = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.chunk.LevelChunk.class);
        var at = new net.minecraft.world.level.ChunkPos(0, 0);
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", at);
        Object[] found = new Object[2];
        var host = host(new TileEntity() {
            @Override
            public void onChunkUnload() {
                found[0] = org.kylebeep.legacyconnector.core.UnloadingChunk.at(level, at.toLong());
                found[1] = org.kylebeep.legacyconnector.core.UnloadingChunk.at(level, new net.minecraft.world.level.ChunkPos(1, 0).toLong());
            }
        });
        org.kylebeep.legacyconnector.core.UnloadingChunk.tiles(level, chunk, host::onChunkUnloaded);
        org.junit.jupiter.api.Assertions.assertSame(chunk, found[0]);
        org.junit.jupiter.api.Assertions.assertNull(found[1], "only the chunk that goes");
    }

    /** A mod that draws from the server's world asks on the drawing thread. */
    @Test
    void anotherThreadMakesNoTileEntity() throws Exception {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()).withServer();
        var chunk = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.chunk.LevelChunk.class);
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", new net.minecraft.world.level.ChunkPos(0, 0));
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.LevelChunk.class, "level", level);
        var tiles = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.entity.BlockEntity>();
        org.kylebeep.legacyconnector.Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", tiles);
        int[] made = {0};
        Tile te = new Tile();
        BlockPos at = new BlockPos(3, 70, 5);
        var host = new Legacy1122BlockEntity(at, Blocks.STONE.defaultBlockState()) {
            @Override
            public TileEntity legacy() {
                made[0]++;
                if (mcc$legacyIfPresent() == null) mcc$setLegacy(te);
                return mcc$legacyIfPresent();
            }
        };
        tiles.put(at, host);
        var view = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(null, chunk);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, 5);
        java.util.function.Supplier<TileEntity> ask = () -> view.getTileEntity(pos, legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.EnumCreateEntityType.CHECK);
        org.junit.jupiter.api.Assertions.assertNull(java.util.concurrent.CompletableFuture.supplyAsync(ask).get(20, java.util.concurrent.TimeUnit.SECONDS));
        org.junit.jupiter.api.Assertions.assertNull(Legacy1122BlockEntity.mcc$seenFromElsewhere(chunk, at));
        assertEquals(0, made[0]);
        org.junit.jupiter.api.Assertions.assertSame(te, ask.get(), "the server's own thread makes it");
        org.junit.jupiter.api.Assertions.assertSame(te, java.util.concurrent.CompletableFuture.supplyAsync(ask).get(20, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(1, made[0]);
    }

    @Test
    void aTileEntityTakenOutIsInvalidated() {
        Tile te = new Tile();
        host(te).setRemoved();
        assertEquals(0, te.unloaded);
        assertEquals(1, te.invalidated);
        assertTrue(te.isInvalid());
    }
}
