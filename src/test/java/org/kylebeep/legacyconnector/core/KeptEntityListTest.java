package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Snowball;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * {@code loadedEntityList} kept by a mod through a loop: the original {@code World.removeEntity} only marks the entity dead, {@code updateEntities} takes it
 * out on the next tick.
 */
class KeptEntityListTest {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.entities();
    }

    /** With the field the entity mixin adds, which the 1.7.10 layer keeps its view in. */
    private static final class Ball extends Snowball implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Ball(BlocksLevel level) {
            super(EntityType.SNOWBALL, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static BlocksLevel level() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        for (int i = 0; i < 4; i++) level.entities.add(new Ball(level));
        return level;
    }

    private static void nextTick(BlocksLevel level) throws Exception {
        Allocated.set(level.getServer(), MinecraftServer.class, "tickCount", level.getServer().getTickCount() + 1);
    }

    @Test
    void aLoopThatRemovesMeetsEveryEntityIn1122() throws Exception {
        var level = level();
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var kept = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$loadedEntityList(world);
        var met = new IdentityHashMap<Object, Boolean>();
        int size = kept.size();
        assertEquals(4, size);
        for (int i = 0; i < size; i++) {
            var e = kept.get(i);
            met.put(e, true);
            world.removeEntity(e);
        }
        assertEquals(4, met.size());
        nextTick(level);
        assertEquals(0, kept.size());
    }

    @Test
    void aLoopThatRemovesMeetsEveryEntityIn1710() throws Exception {
        var level = level();
        var world = new legacyconnector.v1_7_10.net.minecraft.world.World(level) {};
        List<?> kept = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$loadedEntityList(world);
        var met = new IdentityHashMap<Object, Boolean>();
        int size = kept.size();
        assertEquals(4, size);
        for (int i = 0; i < size; i++) {
            var e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) kept.get(i);
            met.put(e, true);
            world.removeEntity(e);
        }
        assertEquals(4, met.size());
        nextTick(level);
        assertEquals(0, kept.size());
    }

    @Test
    void aListBuiltAgainInTheTickKeepsItsOrder() throws Exception {
        var level = level();
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var kept = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$loadedEntityList(world);
        var before = new ArrayList<>(kept);
        world.removeEntity(kept.get(0));
        level.entities.add(new Ball(level));
        world.mcc$invalidateLists(); // as a spawn does
        assertEquals(5, kept.size());
        for (int i = 0; i < 4; i++) assertSame(before.get(i), kept.get(i));
    }

    @Test
    void aDangerousRemovalIsAtOnce() throws Exception {
        var level = level();
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var kept = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$loadedEntityList(world);
        var first = kept.get(0);
        var second = kept.get(1);
        world.removeEntityDangerously(first);
        assertEquals(3, kept.size());
        assertSame(second, kept.get(0));
        world.mcc$invalidateLists();
        assertFalse(kept.contains(first));
        assertEquals(3, kept.size());
    }

    /** Threads that ask a world for its list first at the same time. */
    private static void sameForAll(java.util.function.Supplier<?> ask) throws Exception {
        int n = 4;
        var barrier = new CyclicBarrier(n);
        var got = java.util.Collections.synchronizedList(new ArrayList<Object>());
        var threads = new ArrayList<Thread>();
        for (int i = 0; i < n; i++) {
            var t = new Thread(() -> {
                try {
                    barrier.await();
                } catch (Exception e) {
                    return;
                }
                got.add(ask.get());
            });
            threads.add(t);
            t.start();
        }
        for (var t : threads) t.join();
        assertEquals(n, got.size());
        for (Object o : got) assertTrue(o == got.get(0), "one list for all");
    }

    @Test
    void firstAskersShareOneList() throws Exception {
        var level = level();
        for (int i = 0; i < 200; i++) {
            var newer = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
            sameForAll(() -> legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$loadedEntityList(newer));
            sameForAll(() -> legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$playerEntities(newer));
            var older = new legacyconnector.v1_7_10.net.minecraft.world.World(level) {};
            sameForAll(() -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$loadedEntityList(older));
            sameForAll(() -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$playerEntities(older));
        }
    }
}
