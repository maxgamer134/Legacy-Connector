package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** An entity a generator spawned into a chunk its step may not write waits for that chunk. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class WaitingEntityTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void set(Class<?> owner, String field, Object object, Object value) throws Exception {
        Allocated.set(object, owner, field, value);
    }

    private static net.minecraft.server.level.ServerLevel serve(net.minecraft.server.level.ServerLevel level) throws Exception {
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        set(net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", server, new java.util.concurrent.ConcurrentLinkedQueue<>());
        set(net.minecraft.server.MinecraftServer.class, "serverThread", server, Thread.currentThread());
        set(net.minecraft.server.level.ServerLevel.class, "server", level, server);
        return level;
    }

    private static net.minecraft.nbt.CompoundTag pig(double x, double y, double z) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", "minecraft:pig");
        var pos = new net.minecraft.nbt.ListTag();
        for (double d : new double[] {x, y, z}) pos.add(net.minecraft.nbt.DoubleTag.valueOf(d));
        tag.put("Pos", pos);
        tag.putUUID("UUID", java.util.UUID.randomUUID());
        return tag;
    }

    /** It is saved with the other waiting writes, and a block written where it stands does not take it away. */
    @Test
    void aWaitingEntityIsSavedAndOutlivesALaterBlock() throws Exception {
        var first = serve(Allocated.of(net.minecraft.server.level.ServerLevel.class));
        var second = serve(Allocated.of(net.minecraft.server.level.ServerLevel.class));
        var at = new net.minecraft.core.BlockPos(70, 64, 80);
        assertTrue(DeferredGenWrites.entity(first, pig(70.5, 64, 80.5)));
        DeferredGenWrites.overwritten(first, at);
        var saved = DeferredGenWrites.entityList(first);
        assertEquals(1, saved.size());
        assertEquals(1, DeferredGenWrites.restoreEntities(second, saved));
        assertTrue(DeferredGenWrites.entityWaits(second, at));
    }

    /** The game keeps a tick when a block is set again: one that waits is not taken away by a later write either. */
    @Test
    void aWaitingTickOutlivesALaterBlock() throws Exception {
        var level = serve(org.kylebeep.legacyconnector.GenRegionForTests.empty().getLevel());
        var at = new net.minecraft.core.BlockPos(70, 64, 80);
        DeferredGenWrites.tick(level, at, net.minecraft.world.level.block.Blocks.STONE, 5, net.minecraft.world.ticks.TickPriority.NORMAL);
        DeferredGenWrites.overwritten(level, at);
        assertTrue(DeferredGenWrites.tickWaits(level, at));
    }

    /** A tick asked for two chunks off waits like the block there: that chunk may be finished, and its stand-in takes no tick. */
    @Test
    void aTickPastTheStepsChunksWaits() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.readable();
        serve(region.getLevel());
        var at = new net.minecraft.core.BlockPos(40, 70, 5);
        DeferredGenWrites.schedule(region, at, net.minecraft.world.level.block.Blocks.STONE, 5, net.minecraft.world.ticks.TickPriority.NORMAL);
        assertTrue(DeferredGenWrites.tickWaits(region.getLevel(), at));
    }

    /** A chunk that is generated later gets it in its own step, as if it had been spawned there. */
    @Test
    void aWaitingEntityGoesIntoTheChunkThatIsGenerated() throws Exception {
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty();
        serve(region.getLevel());
        assertTrue(DeferredGenWrites.entity(region.getLevel(), pig(8.5, 70, 8.5)));
        DeferredGenWrites.applyDuringGeneration(region, 0, 0);
        assertEquals(1, ((net.minecraft.world.level.chunk.ProtoChunk) region.getChunk(0, 0)).getEntities().size());
        assertFalse(DeferredGenWrites.entityWaits(region.getLevel(), new net.minecraft.core.BlockPos(8, 70, 8)));
    }
}
