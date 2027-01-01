package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * The view of a generation region a mod keeps and never uses again: nobody tells it that the server has stopped ({@link StoppedServerViews}), so what it read
 * and spawned during the step, which leads to the level, must not stay in it.
 */
class RegionViewKeepsNothingTest {
    private static LevelStorageSource.LevelStorageAccess access;

    @AfterAll
    static void close() throws Exception {
        access.close();
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        access = LevelStorageSource.createDefault(saves).createAccess("world");
    }

    private static boolean collected(WeakReference<?> ref) throws InterruptedException {
        for (int i = 0; i < 50 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        return ref.get() == null;
    }

    private static WeakReference<?> readChunk(legacyconnector.v1_7_10.net.minecraft.world.World[] view) throws Exception {
        var region = region(GenRegionForTests.readable());
        view[0] = new legacyconnector.v1_7_10.net.minecraft.world.World(region) {};
        for (int i = 0; i < 3; i++) {
            assertFalse(view[0].getChunkFromBlockCoords(5 + 16 * (i & 1), 5) instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk, "the region has the chunk");
        }
        return new WeakReference<>(region.getChunk(0, 0));
    }

    @Test
    void aChunkReadIn1710() throws Exception {
        var view = new legacyconnector.v1_7_10.net.minecraft.world.World[1];
        assertTrue(collected(readChunk(view)), "the view holds a chunk of its region");
        java.lang.ref.Reference.reachabilityFence(view);
    }

    @TempDir static Path saves;

    /** A region over a level whose server has a save folder; the test's thread is one that generates, not the server's. */
    private static GenRegionForTests region(GenRegionForTests region) throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END);
        Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", null);
        Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
        Allocated.set(region, GenRegionForTests.class, "level", level);
        Allocated.set(region, WorldGenRegion.class, "level", level);
        return region;
    }

    private static WeakReference<?> readChunk(legacyconnector.v1_12_2.net.minecraft.world.World[] view) throws Exception {
        var region = region(GenRegionForTests.readable());
        view[0] = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        assertFalse(view[0].getChunk(0, 0) instanceof legacyconnector.v1_12_2.net.minecraft.world.chunk.EmptyChunk, "the region has the chunk");
        return new WeakReference<>(region.getChunk(0, 0));
    }

    @Test
    void aChunkReadIn1122() throws Exception {
        var view = new legacyconnector.v1_12_2.net.minecraft.world.World[1];
        assertTrue(collected(readChunk(view)), "the view holds a chunk of its region");
        java.lang.ref.Reference.reachabilityFence(view);
    }

    private static WeakReference<?> spawn(legacyconnector.v1_12_2.net.minecraft.world.World[] view, GenRegionForTests[] step) throws Exception {
        var region = step[0] = region(GenRegionForTests.readable());
        view[0] = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        assertTrue(view[0].spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(view[0], 1, 70, 1,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND, 1))));
        assertEquals(1, region.entities.size());
        return new WeakReference<>(region.entities.get(0));
    }

    @Test
    void anEntitySpawnedIn1122() throws Exception {
        var view = new legacyconnector.v1_12_2.net.minecraft.world.World[1];
        var step = new GenRegionForTests[1];
        WeakReference<?> entity = spawn(view, step);
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertEquals(1, legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$loadedEntityList(view[0]).size(), "listed until its chunk joins the level");
        // what the end of the server does: the thread lets its last region go, and nobody waits for the entities any more
        var release = org.kylebeep.legacyconnector.core.worldgen.ThreadRegion.class.getDeclaredMethod("release", MinecraftServer.class);
        release.setAccessible(true);
        release.invoke(null, step[0].getLevel().getServer());
        step[0] = null;
        var pending = legacyconnector.v1_12_2.net.minecraft.world.World.class.getDeclaredField("PENDING");
        pending.setAccessible(true);
        ((Map<?, ?>) pending.get(null)).clear();
        // an entity that never joined a level loses its legacy view at the second round
        ViewSweeper.sweepNow();
        ViewSweeper.sweepNow();
        // and its stack is forgotten when nobody read it for forty ticks
        var tick = org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.class.getDeclaredMethod("endServerTick");
        tick.setAccessible(true);
        for (int i = 0; i < 80; i++) {
            tick.invoke(null);
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
        }
        // in the game a stack has its view itself (LegacyViewHolder, a mixin); here a map has it
        var views = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<?, ?>) views.get(null)).clear();
        assertTrue(collected(entity), "the view holds an entity, and with it the level");
        assertNull(entity.get());
        java.lang.ref.Reference.reachabilityFence(view);
    }
}
