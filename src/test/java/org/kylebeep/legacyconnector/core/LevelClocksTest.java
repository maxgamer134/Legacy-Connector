package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The overworld of a mod's provider that keeps the time: the level counts itself, and must neither stop that clock nor count it twice. */
class LevelClocksTest {
    private static long told;

    /** A time of its own. */
    public static class Own1122 extends legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface {
        static long time;

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public void setWorldTime(long t) {
            time = t;
        }
    }

    /** Hears of the time, and leaves it to the world. */
    public static class Hears1122 extends legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface {
        @Override
        public void setWorldTime(long t) {
            told = t;
            super.setWorldTime(t);
        }
    }

    public static class Own1710 extends legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface {
        static long time;

        @Override
        public long getWorldTime() {
            return time;
        }

        @Override
        public void setWorldTime(long t) {
            time = t;
        }
    }

    public static class Hears1710 extends legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface {
        @Override
        public void setWorldTime(long t) {
            told = t;
            super.setWorldTime(t);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void theGamesAgain() {
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.unregisterDimension(0);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.registerDimension(0, DimensionType.OVERWORLD);
        swap1710(legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface.class);
        told = Own1122.time = Own1710.time = 0;
    }

    private static void swap1122(String name, int id, Class<?> provider) {
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.unregisterDimension(0);
        legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.registerDimension(0, DimensionType.register(name, "_" + name, id, provider, false));
    }

    private static void swap1710(Class<?> provider) {
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.unregisterProviderType(0);
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.registerProviderType(0, provider, true);
    }

    private static BlocksLevel overworld(long time) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var data = Allocated.of(PrimaryLevelData.class);
        data.setDayTime(time);
        Allocated.set(level, Level.class, "levelData", data);
        Allocated.set(level, ServerLevel.class, "serverLevelData", data);
        return level;
    }

    /** {@code setDayTime} with the hook of the game in front of it. */
    private static void set(ServerLevel level, long time) {
        if (!LevelClocks.set(level, time)) level.setDayTime(time);
    }

    private static void tick(ServerLevel level) {
        LevelClocks.tick(level, level.getLevelData().getDayTime() + 1L, t -> set(level, t));
    }

    private static void night(ServerLevel level) {
        long j = level.getLevelData().getDayTime() + 24000L;
        LevelClocks.slept(level, j - j % 24000L, true, t -> set(level, t));
    }

    @Test
    void aClockOf1122RunsAndSleeps() throws ReflectiveOperationException {
        swap1122("lcownclock", 7711, Own1122.class);
        Own1122.time = 500L;
        var level = overworld(100L);
        tick(level);
        tick(level);
        assertEquals(502L, Own1122.time);
        assertEquals(100L, level.getLevelData().getDayTime(), "the world info stands still, as in 1.12.2");
        night(level);
        assertEquals(24000L, Own1122.time);
    }

    @Test
    void aProviderOf1122ThatPassesItOnCountsOnce() throws ReflectiveOperationException {
        swap1122("lchearsclock", 7712, Hears1122.class);
        var level = overworld(100L);
        tick(level);
        assertEquals(101L, level.getLevelData().getDayTime());
        assertEquals(101L, told);
        night(level);
        assertEquals(24000L, level.getLevelData().getDayTime());
    }

    @Test
    void theTickOf1710LeavesTheProvider() throws ReflectiveOperationException {
        swap1710(Own1710.class);
        Own1710.time = 500L;
        var level = overworld(100L);
        tick(level);
        assertEquals(500L, Own1710.time, "such a provider counts by itself");
        assertEquals(101L, level.getLevelData().getDayTime());
        set(level, 7L);
        assertEquals(7L, Own1710.time, "a command reaches it");
    }

    @Test
    void theNightOf1710Passes() throws ReflectiveOperationException {
        swap1710(Hears1710.class);
        var level = overworld(100L);
        night(level);
        assertEquals(24000L, level.getLevelData().getDayTime());
        set(level, 9L);
        assertEquals(9L, told);
        assertEquals(9L, level.getLevelData().getDayTime());
    }

    @Test
    void anotherDimensionOf1710KeepsItsNight() throws ReflectiveOperationException {
        swap1710(Own1710.class);
        var moved = new java.util.concurrent.atomic.AtomicBoolean();
        LevelClocks.slept(overworld(100L), 24000L, false, t -> moved.set(true));
        assertEquals(false, moved.get(), "a level that does not count itself");
    }

    @Test
    void theGamesOverworldCountsAsBefore() throws ReflectiveOperationException {
        var level = overworld(100L);
        tick(level);
        assertEquals(101L, level.getLevelData().getDayTime());
        night(level);
        assertEquals(24000L, level.getLevelData().getDayTime());
    }

    /** The places in the game the hooks need; both are optional there. */
    @Test
    void theTickSetsTheTime() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = ServerLevel.class.getResourceAsStream("ServerLevel.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (var m : node.methods) {
            if (!m.name.equals("tickTime")) continue;
            for (var insn : m.instructions) if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("setDayTime")) calls++;
        }
        assertEquals(1, calls);
        assertTrue(java.lang.reflect.Modifier.isFinal(ServerLevel.class.getDeclaredField("tickTime").getModifiers()));
    }
}
