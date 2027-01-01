package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches;
import org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.kylebeep.legacyconnector.v1_7_10.Platform1710;

/** A mod that reads or writes land nobody has loaded in one of FML's server start events gets the land, as in 1.7.10 and 1.12.2; at any other time it does not. */
class StartEventLandTest {
    private static final int CHUNKS = 700;

    /** The game's chunk store: every chunk can be loaded, and is there from then on. */
    private static final class Land extends ServerChunkCache {
        Set<Long> there;
        List<String> loads;
        BlocksLevel of;
        Map<Long, LevelChunk> chunks;
        Runnable meanwhile;

        private Land() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override public ChunkHolder getVisibleChunkIfPresent(long pos) { return null; }
        @Override public LevelChunk getChunkNow(int x, int z) { return there.contains(ChunkPos.asLong(x, z)) ? chunks.computeIfAbsent(ChunkPos.asLong(x, z), p -> of.chunkAt(x, z)) : null; }
        @Override public boolean hasChunk(int x, int z) { return there.contains(ChunkPos.asLong(x, z)); }
        @Override public void blockChanged(BlockPos pos) {}

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
            if (required && there.add(ChunkPos.asLong(x, z))) {
                loads.add(x + "," + z);
                if (meanwhile != null) meanwhile.run();
            }
            return getChunkNow(x, z);
        }
    }

    /** What the mod of this id does when it hears one of the server's events. */
    private static final Map<String, Consumer<String>> DOES = new HashMap<>();

    public static final class Mod1710 {
        final String id;

        Mod1710(String id) {
            this.id = id;
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.Mod.EventHandler
        public void any(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLStateEvent event) {
            DOES.getOrDefault(id, e -> {}).accept(event.getClass().getSimpleName());
        }
    }

    public static final class Core1710 extends legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer {
        Core1710() {
            super(new legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata());
            getMetadata().modId = "landcore";
        }

        @Override
        public boolean registerBus(EventBus bus, legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController controller) {
            bus.register(this);
            return true;
        }

        @Subscribe
        public void started(legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartedEvent event) {
            DOES.getOrDefault("landcore", e -> {}).accept("");
        }
    }

    public static final class Core1122 extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.DummyModContainer {
        Core1122() {
            super(new legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata());
            getMetadata().modId = "landcore";
        }

        @Override
        public boolean registerBus(EventBus bus, legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoadController controller) {
            bus.register(this);
            return true;
        }

        @Subscribe
        public void started(legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLServerStartedEvent event) {
            DOES.getOrDefault("landcore", e -> {}).accept("");
        }
    }

    private final List<LegacyModRecord> kept = new ArrayList<>();
    private final Map<String, LegacyModRecord> keptIds = new HashMap<>();
    private Object keptList, keptListed;
    private BlocksLevel level;
    private Land land;

    @SuppressWarnings("unchecked")
    private static <T> T field(Class<?> of, String name, Object on) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(on);
    }

    private static void set(Class<?> of, String name, Object on, Object value) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        f.set(on, value);
    }

    private static Object controller1710() throws ReflectiveOperationException {
        return field(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.class, "modController", legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance());
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private void tickBegan(long nanos) throws ReflectiveOperationException {
        set(MinecraftServer.class, "nextTickTimeNanos", level.getServer(), nanos);
    }

    @BeforeEach
    void aWorldAndTwoModsOfEachVersion() throws Exception {
        // commands another test gave a handler without a server wait for the next server, and this one has none
        new org.kylebeep.legacyconnector.EmptiedForTest().and(legacyconnector.v1_7_10.net.minecraft.command.CommandHandler.class, "PENDING");
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().writable();
        Allocated.set(level.getServer(), MinecraftServer.class, "running", true);
        land = Allocated.of(Land.class);
        Allocated.set(land, ServerChunkCache.class, "level", level);
        land.of = level;
        land.chunks = new HashMap<>();
        land.there = new HashSet<>();
        land.loads = new ArrayList<>();
        Allocated.set(level, BlocksLevel.class, "chunks", land);

        List<LegacyModRecord> all = field(LegacyMods.class, "MODS", null);
        Map<String, LegacyModRecord> ids = field(LegacyMods.class, "BY_LEGACY_ID", null);
        kept.addAll(all);
        keptIds.putAll(ids);
        all.clear();
        ids.clear();
        keptList = field(legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.class, "activeModList", controller1710());
        keptListed = field(legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.class, "mcc$listed", controller1710());
        for (String id : List.of("landfirst", "landsecond")) {
            for (String version : List.of("1.7.10", "1.12.2")) {
                boolean old = version.equals("1.7.10");
                var meta = new JsonObject();
                meta.addProperty("modernId", id + (old ? "a" : "b"));
                meta.addProperty("version", "1.0");
                meta.addProperty("dependencies", "");
                var mod = new LegacyModRecord(version, id + (old ? "a" : "b"), "example.Main", null, null, meta);
                if (old) {
                    mod.mainClass = Mod1710.class;
                    mod.instance = new Mod1710(id);
                }
                mod.platformData = old ? new LegacyModContainer1710(mod) : new LegacyModContainer1122(mod);
                LegacyMods.add(mod);
            }
        }
    }

    @AfterEach
    void back() throws ReflectiveOperationException {
        DOES.clear();
        List<LegacyModRecord> all = field(LegacyMods.class, "MODS", null);
        Map<String, LegacyModRecord> ids = field(LegacyMods.class, "BY_LEGACY_ID", null);
        all.clear();
        all.addAll(kept);
        ids.clear();
        ids.putAll(keptIds);
        ModOrderForTests.forget();
        set(legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.class, "activeModList", controller1710(), keptList);
        set(legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController.class, "mcc$listed", controller1710(), keptListed);
        assertFalse(LegacySearches.inAction());
        assertFalse(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$inLoadScope());
    }

    // ---- one server step of either version, as the platforms make it

    private static void step1710(String state) {
        var loader = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance().getLoaderState();
        try {
            Supplier<legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLEvent> event = switch (state) {
                case "SERVER_ABOUT_TO_START" -> () -> new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerAboutToStartEvent(null);
                case "SERVER_STARTING" -> () -> new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartingEvent(null);
                case "SERVER_STARTED" -> legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStartedEvent::new;
                default -> legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLServerStoppingEvent::new;
            };
            Platform1710.dispatchServer(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.valueOf(state), event);
        } finally {
            legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(loader);
        }
    }

    private static void step1122(String state) {
        var loader = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getLoaderState();
        try {
            // as Platform1122.dispatchAll calls it; the platform's own class needs a loaded game
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$serverStep(legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderState.valueOf(state),
                    LegacyMods.ordered(), mod -> {
                        if (!mod.version.equals("1.12.2")) return;
                        try {
                            DOES.getOrDefault(mod.legacyId.substring(0, mod.legacyId.length() - 1), e -> {}).accept(state);
                        } catch (IllegalStateException failed) {
                            assertEquals("and it fails", failed.getMessage());
                        }
                    });
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$setState(loader);
        }
    }

    // ---- what a mod of either version does; the block lies in the middle of the chunk

    private boolean stone1710(int cx, int cz) {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).getBlock(cx * 16 + 8, 70, cz * 16 + 8) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone;
    }

    private boolean stone1122(int cx, int cz) {
        return WorldBridge1122.wrap(level).getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(cx * 16 + 8, 70, cz * 16 + 8)).getBlock()
                == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
    }

    private void write1710(int cx, int cz) {
        legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).setBlock(cx * 16 + 8, 70, cz * 16 + 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2);
    }

    private void write1122(int cx, int cz) {
        WorldBridge1122.wrap(level).setBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(cx * 16 + 8, 70, cz * 16 + 8),
                legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
    }

    private interface Reads {
        boolean stone(int cx, int cz);
    }

    private void stone(int cx, int cz) {
        level.put(new BlockPos(cx * 16 + 8, 70, cz * 16 + 8), Blocks.STONE.defaultBlockState());
    }

    private void everyStartEventReadsFarLand(Consumer<String> step, Reads world) {
        int cx = 1000;
        for (String state : List.of("SERVER_ABOUT_TO_START", "SERVER_STARTING", "SERVER_STARTED")) {
            int at = cx++;
            stone(at, 5);
            var found = new ArrayList<Boolean>();
            DOES.put("landfirst", e -> found.add(world.stone(at, 5)));
            land.loads.clear();
            step.accept(state);
            assertEquals(List.of(true), found, state);
            assertEquals(List.of(at + ",5"), land.loads, state);
        }
        stone(2000, 5);
        var found = new ArrayList<Boolean>();
        DOES.put("landfirst", e -> found.add(world.stone(2000, 5)));
        land.loads.clear();
        step.accept("SERVER_STOPPING");
        assertEquals(List.of(false), found, "no start event");
        assertFalse(world.stone(2000, 5), "in a tick");
        assertEquals(List.of(), land.loads);
    }

    @Test
    void everyStartEventOf1710ReadsFarLand() {
        everyStartEventReadsFarLand(StartEventLandTest::step1710, this::stone1710);
    }

    @Test
    void everyStartEventOf1122ReadsFarLand() {
        everyStartEventReadsFarLand(StartEventLandTest::step1122, this::stone1122);
    }

    private void aModThatUsesUpItsNumberTakesNothingFromTheNext(Consumer<String> step, Reads world) {
        stone(-5, -5);
        var second = new ArrayList<Boolean>();
        DOES.put("landfirst", e -> {
            for (int i = 0; i < 2 * CHUNKS; i++) world.stone(i, 9);
            throw new IllegalStateException("and it fails");
        });
        DOES.put("landsecond", e -> second.add(world.stone(-5, -5)));
        step.accept("SERVER_STARTED");
        assertEquals(CHUNKS + 1, land.loads.size());
        assertEquals("-5,-5", land.loads.get(CHUNKS));
        assertEquals(List.of(true), second);
    }

    @Test
    void aModOf1710ThatUsesUpItsNumberTakesNothingFromTheNext() {
        aModThatUsesUpItsNumberTakesNothingFromTheNext(StartEventLandTest::step1710, this::stone1710);
    }

    @Test
    void aModOf1122ThatUsesUpItsNumberTakesNothingFromTheNext() {
        aModThatUsesUpItsNumberTakesNothingFromTheNext(StartEventLandTest::step1122, this::stone1122);
    }

    /** What runs while the server waits for the chunk, its load event above all, finds only what is loaded: else each chunk would load the next. */
    private void whatRunsMeanwhileLoadsNothing(Consumer<String> step, Reads world, Runnable access) {
        stone(31, 30);
        var meanwhile = new ArrayList<Boolean>();
        land.meanwhile = () -> meanwhile.add(world.stone(31, 30));
        land.there.clear();
        land.loads.clear();
        DOES.put("landfirst", e -> access.run());
        step.accept("SERVER_STARTED");
        assertEquals(List.of("30,30"), land.loads);
        assertEquals(List.of(false), meanwhile);
        assertTrue(level.getBlockState(new BlockPos(30 * 16 + 8, 70, 30 * 16 + 8)).is(Blocks.STONE));
    }

    @Test
    void whatRunsWhileAWriteWaitsLoadsNothing() {
        whatRunsMeanwhileLoadsNothing(StartEventLandTest::step1710, this::stone1710, () -> write1710(30, 30));
        level.put(new BlockPos(30 * 16 + 8, 70, 30 * 16 + 8), Blocks.AIR.defaultBlockState());
        whatRunsMeanwhileLoadsNothing(StartEventLandTest::step1122, this::stone1122, () -> write1122(30, 30));
    }

    @Test
    void whatRunsWhileAReadWaitsLoadsNothing() {
        var tops = new ArrayList<Integer>();
        stone(30, 30);
        whatRunsMeanwhileLoadsNothing(StartEventLandTest::step1710, this::stone1710, () -> stone1710(30, 30));
        whatRunsMeanwhileLoadsNothing(StartEventLandTest::step1710, this::stone1710,
                () -> tops.add(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).getTopSolidOrLiquidBlock(30 * 16 + 8, 30 * 16 + 8)));
        assertEquals(List.of(71), tops, "of the chunk that was waited for");
        whatRunsMeanwhileLoadsNothing(StartEventLandTest::step1122, this::stone1122, () -> stone1122(30, 30));
    }

    /** A dedicated server's watchdog takes everything from the end of the world's loading to the first tick as one tick. */
    @Test
    void theWatchdogCountsFromTheLastChunk() throws Exception {
        for (boolean old : new boolean[] {true, false}) {
            Reads world = old ? this::stone1710 : this::stone1122;
            Consumer<String> step = old ? StartEventLandTest::step1710 : StartEventLandTest::step1122;
            tickBegan(1L);
            DOES.put("landfirst", e -> {});
            step.accept("SERVER_STARTED");
            assertEquals(1L, level.getServer().getNextTickTime(), "a handler that loads nothing");
            DOES.put("landfirst", e -> world.stone(old ? 50 : 51, 50));
            step.accept("SERVER_STARTED");
            assertNotEquals(1L, level.getServer().getNextTickTime());
        }
        tickBegan(1L);
        LegacySearches.action(LegacySearches.Action.REQUEST, () -> assertFalse(stone1122(52, 50)));
        assertEquals(List.of("50,50", "51,50", "52,50"), land.loads);
        assertEquals(1L, level.getServer().getNextTickTime(), "a command in a tick");
    }

    /** While it goes on, not only afterwards: whoever waits for the server can see which mod makes the land. */
    @Test
    void theLogNamesAModThatMakesMuchLand() {
        var log = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/Structures");
        var before = log.getLevel();
        var lines = new ArrayList<String>();
        var appender = new org.apache.logging.log4j.core.appender.AbstractAppender("startland", null, null, false,
                org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent event) {
                String line = event.getMessage().getFormattedMessage();
                if (line.contains(" uses much land ")) lines.add(line.substring(0, line.indexOf(" loaded or made")));
            }
        };
        appender.start();
        log.addAppender(appender);
        log.setLevel(org.apache.logging.log4j.Level.INFO);
        try {
            var during = new ArrayList<Integer>();
            DOES.put("landfirst", e -> {
                for (int i = 0; i < 50; i++) stone1710(i, 70);
                for (int i = 0; i < 49; i++) write1710(i, 71);
                during.add(lines.size());
                write1710(49, 71);
                during.add(lines.size());
                for (int i = 0; i < 150; i++) stone1710(i, 72);
            });
            step1710("SERVER_STARTED");
            assertEquals(250, land.loads.size());
            assertEquals(List.of(0, 1), during);
            assertEquals(List.of("landfirsta uses much land nobody had loaded while the server starts: 100 chunks"), lines, "once");
        } finally {
            log.removeAppender(appender);
            log.setLevel(before);
            appender.stop();
        }
    }

    @Test
    void aCoremodsContainerReadsFarLandToo() throws Exception {
        stone(60, 60);
        List<Object> old = field(legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.class, "MCC$CORE_BUSES", null);
        List<Object> newer = field(legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.class, "MCC$CORE_BUSES", null);
        var before = List.copyOf(old);
        var newerBefore = List.copyOf(newer);
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$registerCoreModBus(new Core1710());
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.mcc$registerCoreModBus(new Core1122());
        try {
            var found = new ArrayList<Boolean>();
            DOES.put("landcore", e -> found.add(stone1710(60, 60)));
            step1710("SERVER_STARTED");
            land.there.clear();
            DOES.put("landcore", e -> found.add(stone1122(60, 60)));
            step1122("SERVER_STARTED");
            assertEquals(List.of(true, true), found);
            assertEquals(List.of("60,60", "60,60"), land.loads);
        } finally {
            old.retainAll(before);
            newer.retainAll(newerBefore);
        }
    }
}
