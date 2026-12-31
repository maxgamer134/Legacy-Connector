package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The chunk list the put-back {@code ChunkStatus.generate} hands a mod's hook: 1.20.1's square of chunks with the chunk itself in the middle. */
class LegacyChunkStatus1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ChunkAccess chunk() throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (ChunkAccess) ((sun.misc.Unsafe) f.get(null)).allocateInstance(ProtoChunk.class);
    }

    @Test
    void theChunkIsInTheMiddleOfTheOnesItsStageReads() throws Exception {
        ChunkPos pos = new ChunkPos(10, -20);
        ChunkAccess self = chunk(), neighbour = chunk();
        List<String> asked = new ArrayList<>();
        var cache = StaticCache2D.<GenerationChunkHolder>create(pos.x, pos.z, 12, (x, z) -> new GenerationChunkHolder(new ChunkPos(x, z)) {
            @Override
            public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
                asked.add(getPos() + " " + status);
                return neighbour;
            }

            @Override
            public int getTicketLevel() {
                return 0;
            }

            @Override
            public int getQueueLevel() {
                return 0;
            }
        });
        List<ChunkAccess> surface = LegacyChunkStatus1201.chunks(ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SURFACE), cache, self, pos);
        assertEquals(17 * 17, surface.size(), "1.20.1's range of the surface stage is 8");
        assertSame(self, surface.get(surface.size() / 2));
        assertEquals(List.of(), asked);
        assertSame(neighbour, surface.get(0));
        assertSame(neighbour, surface.get(surface.size() / 2 + 1));
        assertEquals(List.of("[2, -28] minecraft:structure_starts", "[11, -20] minecraft:biomes"), asked);

        List<ChunkAccess> starts = LegacyChunkStatus1201.chunks(ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.STRUCTURE_STARTS), cache, self, pos);
        assertSame(self, starts.get(starts.size() / 2));
    }

    /** A stage with a hook calls its task again: that call goes past the hooks once, for its own chunk and stage only, on whatever thread it comes to its head. */
    @Test
    void theStageRunAgainFromItsHeadIsNotAskedTwice() throws Exception {
        ChunkAccess self = chunk(), other = chunk();
        ChunkStatus stage = ChunkStatus.FEATURES;
        assertEquals(false, LegacyChunkStatus1201.again(self, stage));
        List<Boolean> seen = new ArrayList<>();
        LegacyChunkStatus1201.rerun(self, stage, () -> {
            seen.add(LegacyChunkStatus1201.again(other, stage));
            seen.add(LegacyChunkStatus1201.again(self, ChunkStatus.LIGHT));
            seen.add(LegacyChunkStatus1201.again(self, stage));
            seen.add(LegacyChunkStatus1201.again(self, stage));
            return java.util.concurrent.CompletableFuture.completedFuture(self);
        });
        assertEquals(List.of(false, false, true, false), seen);
        // taken to another thread, where it begins after the call here is over
        var later = new java.util.concurrent.CompletableFuture<ChunkAccess>();
        LegacyChunkStatus1201.rerun(self, stage, () -> later);
        assertEquals(true, java.util.concurrent.CompletableFuture.supplyAsync(() -> LegacyChunkStatus1201.again(self, stage)).join());
        later.complete(self);
        // a task that never came to its head leaves nothing behind
        LegacyChunkStatus1201.rerun(self, stage, () -> null);
        assertEquals(false, LegacyChunkStatus1201.again(self, stage));
        var fails = new java.util.concurrent.CompletableFuture<ChunkAccess>();
        LegacyChunkStatus1201.rerun(self, stage, () -> fails);
        fails.completeExceptionally(new IllegalStateException());
        assertEquals(false, LegacyChunkStatus1201.again(self, stage));
    }

    /** The list a put-back lambda gets carries the 1.21.1 task: run by the lambda's body, left out when a hook cancelled it. */
    @Test
    void aStageRunsItsTaskFromThePutBack() throws Exception {
        ChunkAccess self = chunk(), other = chunk();
        int[] runs = {0};
        var stage = new LegacyChunkStatus1201.Stage(List.of(self), () -> {
            runs[0]++;
            return java.util.concurrent.CompletableFuture.completedFuture(self);
        });
        assertSame(self, stage.get(stage.size() / 2));
        assertEquals(0, runs[0]);
        var answer = LegacyChunkStatus1201.either(LegacyChunkStatus1201.run(stage)).join();
        assertEquals(1, runs[0]);
        assertSame(self, LegacyChunkStatus1201.chunkOf(answer, other));
        assertSame(other, LegacyChunkStatus1201.chunkOf(com.mojang.datafixers.util.Either.right("unloaded"), other));
        assertSame(other, LegacyChunkStatus1201.chunkOf(null, other));
    }
}
