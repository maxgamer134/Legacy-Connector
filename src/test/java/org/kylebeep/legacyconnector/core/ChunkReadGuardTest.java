package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Annotation;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** A hosted mod's listener that throws while a chunk is read costs neither the chunk nor what it or another mod keeps in it. */
class ChunkReadGuardTest {
    private LevelChunk chunk;
    private ServerLevel level;
    private final IEventBus bus = BusBuilder.builder().build();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void chunk() throws Exception {
        level = Allocated.of(ServerLevel.class);
        Allocated.set(level, Level.class, "dimension", Level.OVERWORLD);
        chunk = finished();
    }

    private LevelChunk finished() throws Exception {
        LevelChunk made = Allocated.of(LevelChunk.class);
        Allocated.set(made, ChunkAccess.class, "chunkPos", new ChunkPos(2, 3));
        Allocated.set(made, LevelChunk.class, "level", level);
        return made;
    }

    /** Thrown by {@code module}; the chunk was asked for by "oldmod". */
    private static <T extends Throwable> T in(String module, T thrown) {
        thrown.setStackTrace(new StackTraceElement[] {new StackTraceElement("java.util.HashMap", "get", "HashMap.java", 1),
                new StackTraceElement("TRANSFORMER", module, "1", "mod.Listener", "onLoad", "Listener.java", 1),
                new StackTraceElement("TRANSFORMER", "legacyconnector", "1", ChunkReadGuard.class.getName(), "post", "ChunkReadGuard.java", 1),
                new StackTraceElement("TRANSFORMER", "oldmod", "1", "mod.Asks", "forTheChunk", "Asks.java", 1)});
        return thrown;
    }

    private static CompoundTag tag(Integer pipes, Integer mana) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("xPos", 2);
        if (pipes != null) tag.putInt("pipes", pipes);
        if (mana != null) tag.putInt("mana", mana);
        return tag;
    }

    private void listen(java.util.function.Consumer<CompoundTag> listener) {
        bus.addListener(ChunkDataEvent.Load.class, e -> listener.accept(e.getData()));
    }

    private void read(CompoundTag saved) {
        ChunkReadGuard.post(bus, new ChunkDataEvent.Load(chunk, saved, ChunkType.LEVELCHUNK), level, module -> module.startsWith("oldmod"));
    }

    private void fails() {
        listen(tag -> {
            tag.getInt("pipes");
            throw in("oldmod", new IllegalStateException("cannot read"));
        });
    }

    /** The next save: "oldmod" writes its pipes, "other" the mana; null: nothing. */
    private CompoundTag saved(Integer pipes, Integer mana) {
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, level, data);
        ChunkReadGuard.begin(event);
        ChunkReadGuard.turn("oldmod");
        if (pipes != null) data.putInt("pipes", pipes);
        ChunkReadGuard.turn("other");
        if (mana != null) data.putInt("mana", mana);
        ChunkReadGuard.end(event);
        return data;
    }

    private static CompoundTag withAside(CompoundTag tag, int pipes) {
        CompoundTag aside = new CompoundTag();
        aside.putInt("pipes", pipes);
        tag.put(ChunkReadGuard.ASIDE, aside);
        return tag;
    }

    @Test
    void theEmptyStartOfTheModDoesNotReplaceItsData() {
        fails();
        read(tag(5, null));
        assertEquals(tag(5, null), saved(0, null));
        assertEquals(tag(5, null), saved(0, null));
        assertEquals(withAside(tag(1, null), 5), saved(1, null), "what the mod holds since then counts, and the old data stays");
        assertEquals(withAside(tag(0, null), 5), saved(0, null));
        assertEquals(withAside(tag(0, null), 5), saved(0, null));
    }

    /** What is set aside goes through the next loading, too. */
    @Test
    void whatIsSetAsideStays() {
        read(withAside(tag(1, null), 5));
        assertEquals(withAside(tag(2, null), 5), saved(2, null));
    }

    /** The mod read half of it, and took it out of the tag or changed it there, before it threw. */
    @Test
    void halfReadDataDoesNotReplaceIt() {
        CompoundTag inner = new CompoundTag(), full = tag(null, null);
        inner.putInt("first", 1);
        inner.putInt("second", 2);
        full.put("pipes", inner);
        CompoundTag before = full.copy();
        listen(tag -> {
            tag.getCompound("pipes").remove("second");
            tag.remove("pipes");
            throw in("oldmod", new IllegalStateException("cannot read the second"));
        });
        read(full);
        assertEquals(before, saved(1, null));
        assertEquals(before, saved(1, null));
    }

    /** The bus alone stops at the first one: the mod after it started empty. */
    @Test
    void theNextListenerIsAskedAndItsDataIsItsOwn() {
        int[] mana = {0};
        fails();
        listen(tag -> mana[0] = tag.getInt("mana"));
        read(tag(5, 7));
        assertEquals(7, mana[0]);
        assertEquals(tag(5, 8), saved(0, 8), "the other mod goes on with its own at once");
        assertEquals(tag(5, 9), saved(0, 9));
        assertEquals(tag(5, null), saved(0, null));
    }

    /** A library's event: its listener asks the mods, and takes the tag for them when the chunk is saved. New and old both stay. */
    @Test
    void aModAskedThroughALibrary() {
        listen(tag -> {
            tag.getInt("pipes");
            var thrown = new IllegalStateException("cannot read");
            thrown.setStackTrace(new StackTraceElement[] {new StackTraceElement("TRANSFORMER", "oldmod", "1", "mod.Reader", "read", "Reader.java", 1),
                    new StackTraceElement("TRANSFORMER", "library", "1", "lib.Listener", "onLoad", "Listener.java", 1),
                    new StackTraceElement("TRANSFORMER", "legacyconnector", "1", ChunkReadGuard.class.getName(), "post", "ChunkReadGuard.java", 1)});
            throw thrown;
        });
        read(tag(5, 7));
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, level, data);
        ChunkReadGuard.begin(event);
        ChunkReadGuard.turn("library");
        data.putInt("pipes", 0);
        data.putInt("mana", 7);
        ChunkReadGuard.end(event);
        assertEquals(withAside(tag(0, 7), 5), data);
    }

    @Test
    void twoThatFailInARow() {
        fails();
        listen(tag -> {
            tag.getInt("mana");
            throw in("oldmod2", new NoSuchMethodError("gone"));
        });
        read(tag(5, 7));
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, level, data);
        ChunkReadGuard.begin(event);
        ChunkReadGuard.turn("oldmod");
        data.putInt("pipes", 0);
        ChunkReadGuard.turn("oldmod2");
        data.putInt("mana", 0);
        ChunkReadGuard.end(event);
        assertEquals(tag(5, 7), data);
    }

    @Test
    void anErrorIsNoReasonToStop() {
        for (Error error : new Error[] {new NoSuchMethodError("gone"), new StackOverflowError(), new AssertionError("damaged")}) {
            IEventBus own = BusBuilder.builder().build();
            own.addListener(ChunkDataEvent.Load.class, e -> {
                e.getData().getInt("pipes");
                throw in("oldmod", error);
            });
            ChunkReadGuard.post(own, new ChunkDataEvent.Load(chunk, tag(5, null), ChunkType.LEVELCHUNK), level, "oldmod"::equals);
        }
        assertEquals(tag(5, null), saved(null, null));
        for (Error error : new Error[] {new OutOfMemoryError(), new ThreadDeath(), new org.kylebeep.legacyconnector.core.worldgen.StoppedRun(null)}) {
            IEventBus own = BusBuilder.builder().build();
            own.addListener(ChunkDataEvent.Load.class, e -> {
                throw in("oldmod", error);
            });
            assertSame(error, assertThrows(Error.class, () -> ChunkReadGuard.post(own, new ChunkDataEvent.Load(chunk, tag(5, null), ChunkType.LEVELCHUNK), level, "oldmod"::equals)));
        }
    }

    @Test
    void whatTheGameWritesIsNotKept() {
        fails();
        CompoundTag full = tag(5, null);
        full.putBoolean("isLightOn", true);
        read(full);
        assertFalse(saved(null, null).contains("isLightOn"));
    }

    /** A modern mod's exception would cost the land, too. */
    @Test
    void aModernModsExceptionCostsNothingEither() {
        listen(tag -> {
            tag.getInt("pipes");
            throw in("newmod", new IllegalStateException());
        });
        int[] next = {0};
        listen(tag -> next[0]++);
        read(tag(5, null));
        assertEquals(1, next[0]);
        assertEquals(tag(5, null), saved(null, null));
    }

    /** All that read well have their turn as the bus gives it to them. */
    @Test
    void theOrderIsTheBusesOwn() {
        var order = new java.util.ArrayList<String>();
        for (var priority : new net.neoforged.bus.api.EventPriority[] {net.neoforged.bus.api.EventPriority.LOW, net.neoforged.bus.api.EventPriority.HIGHEST,
                net.neoforged.bus.api.EventPriority.NORMAL, net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.bus.api.EventPriority.HIGH}) {
            for (int i = 0; i < 2; i++) {
                String name = priority + " " + i;
                bus.addListener(priority, i == 0, ChunkDataEvent.Load.class, e -> order.add(name));
            }
        }
        bus.post(new ChunkDataEvent.Load(chunk, tag(5, 7), ChunkType.LEVELCHUNK));
        var alone = java.util.List.copyOf(order);
        order.clear();
        read(tag(5, 7));
        assertEquals(10, alone.size());
        assertEquals(alone, order);
    }

    @Test
    void whereTheOldDataLiesIsToldOnceForAMod() {
        listen(tag -> {
            tag.getInt("quarry");
            throw in("oldmod9", new IllegalStateException("cannot read"));
        });
        for (int x = 0; x < 2; x++) {
            CompoundTag full = tag(null, null);
            full.putInt("quarry", 5);
            read(full);
            for (int now = 0; now < 2; now++) {
                CompoundTag data = tag(null, null);
                var event = new ChunkDataEvent.Save(chunk, level, data);
                ChunkReadGuard.begin(event);
                ChunkReadGuard.turn("oldmod9");
                data.putInt("quarry", now);
                ChunkReadGuard.end(event);
            }
        }
        assertEquals(1, told());
    }

    private static long told() {
        return org.kylebeep.legacyconnector.core.problems.LegacyProblems.reportLines().stream().filter(l -> l.contains("minecraft:overworld, chunk 2 3, region/r.0.0.mca, tag legacyconnector:unread_chunk_data > quarry")).count();
    }

    /** Its error ends the server, as NeoForge has it: the save stays as it is. Also when a hosted mod asked for the chunk. */
    @Test
    void aModernModsErrorGoesOn() {
        var thrown = in("newmod", new NoSuchMethodError());
        listen(tag -> {
            throw thrown;
        });
        assertSame(thrown, assertThrows(NoSuchMethodError.class, () -> read(tag(5, null))));
        assertEquals(tag(null, null), saved(null, null));
    }

    /** An unfinished chunk is another object once it is finished; it is the same place. */
    @Test
    void itIsKeptForTheFinishedChunkToo() throws Exception {
        fails();
        ProtoChunk begun = Allocated.of(ProtoChunk.class);
        Allocated.set(begun, ChunkAccess.class, "chunkPos", new ChunkPos(2, 3));
        ChunkReadGuard.post(bus, new ChunkDataEvent.Load(begun, tag(5, null), ChunkType.PROTOCHUNK), level, "oldmod"::equals);
        ChunkReadGuard.finished(new ChunkEvent.Load(chunk, false));
        assertEquals(tag(5, null), saved(0, null));
        ServerLevel other = Allocated.of(ServerLevel.class);
        CompoundTag elsewhere = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, other, elsewhere);
        ChunkReadGuard.begin(event);
        ChunkReadGuard.end(event);
        assertEquals(tag(null, null), elsewhere, "another level's chunk at that place");
    }

    /** A mod that read well has taken its last thing out of the chunk: it writes nothing any more, and the thing stays away. */
    @Test
    void whatAnotherModRemovedStaysAway() {
        fails();
        listen(tag -> tag.getInt("mana"));
        read(tag(5, 7));
        for (int i = 0; i < 3; i++) assertEquals(tag(5, null), saved(0, null));
    }

    @Test
    void theSameWhenTheOtherModIsAskedFirst() {
        listen(tag -> tag.getInt("mana"));
        fails();
        read(tag(5, 7));
        for (int i = 0; i < 3; i++) assertEquals(tag(5, null), saved(null, null));
    }

    /** Nobody asked for it: it may be the failed mod's second entry. It is not lost, and not given to the game again. */
    @Test
    void whatNobodyAskedForIsSetAside() {
        fails();
        read(tag(5, 7));
        CompoundTag expected = tag(5, null), aside = new CompoundTag();
        aside.putInt("mana", 7);
        expected.put(ChunkReadGuard.ASIDE, aside);
        for (int i = 0; i < 3; i++) assertEquals(expected, saved(0, null));
    }

    /** The failed mod looked at another mod's data as well: whose it is is not known, so it does not come back, and is not lost. */
    @Test
    void whatBothAskedForIsSetAside() {
        listen(tag -> tag.getInt("mana"));
        listen(tag -> {
            tag.getInt("mana");
            tag.getInt("pipes");
            throw in("oldmod", new IllegalStateException("cannot read"));
        });
        read(tag(5, 7));
        CompoundTag expected = tag(5, null), aside = new CompoundTag();
        aside.putInt("mana", 7);
        expected.put(ChunkReadGuard.ASIDE, aside);
        for (int i = 0; i < 3; i++) assertEquals(expected, saved(0, null));
    }

    /** A mod's hook in the game's own writing of the chunk comes before the event: what it wrote stands. */
    @Test
    void whatIsThereBeforeTheEventStands() {
        fails();
        read(tag(5, 7));
        for (int mana = 8; mana < 11; mana++) {
            CompoundTag data = tag(null, mana);
            var event = new ChunkDataEvent.Save(chunk, level, data);
            ChunkReadGuard.begin(event);
            ChunkReadGuard.turn("oldmod");
            data.putInt("pipes", 0);
            ChunkReadGuard.end(event);
            assertEquals(tag(5, mana), data);
        }
    }

    /** As the listener gets the tag: what it puts in is there for the next one, and what it takes out is not. */
    @Test
    void theTagIsATagAsBefore() {
        listen(tag -> {
            tag.putInt("new", 1);
            tag.remove("mana");
            tag.getCompound("Level").putInt("inner", 2);
        });
        listen(tag -> {
            CompoundTag expected = tag(5, null), inner = new CompoundTag();
            inner.putInt("inner", 2);
            expected.putInt("new", 1);
            expected.put("Level", inner);
            assertEquals(expected, tag);
            assertEquals(expected, tag.copy());
            assertEquals(java.util.Set.of("xPos", "pipes", "new", "Level"), tag.getAllKeys());
        });
        CompoundTag full = tag(5, 7);
        full.put("Level", new CompoundTag());
        read(full);
    }

    /** A chunk's data at which the guard breaks: nobody else asks for the names of all the entries here. */
    private static final class Breaks extends CompoundTag {
        private boolean now = true;

        @Override
        public java.util.Set<String> getAllKeys() {
            if (now) throw new IllegalStateException("the guard breaks here");
            return super.getAllKeys();
        }
    }

    /** The guard fails before the mods are asked: they are asked all the same, and the one that fails does not cost the chunk. */
    @Test
    void theGuardBreaksWhileAChunkIsRead() {
        int[] next = {0};
        fails();
        listen(tag -> next[0] = tag.getInt("mana"));
        CompoundTag full = new Breaks();
        full.putInt("pipes", 5);
        full.putInt("mana", 7);
        read(full);
        assertEquals(7, next[0]);
        assertEquals(tag(0, 7), saved(0, 7), "saved as the game does it");
    }

    /** It fails at the mod's failure, and when the chunk comes into the world: a chunk without a place. */
    @Test
    void theGuardBreaksWhenAModFails() throws Exception {
        int[] next = {0};
        fails();
        listen(tag -> next[0]++);
        read(tag(5, 7));
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", null);
        read(tag(5, 7));
        assertEquals(2, next[0]);
        ChunkReadGuard.finished(new ChunkEvent.Load(chunk, false));
        assertFalse(ChunkReadGuard.failed("oldmod", true, new IllegalStateException()), "no chunk is being read any more");
    }

    /** It finds no way to the bus's listeners: the bus asks them itself. */
    @Test
    void theGuardCannotAskTheListeners() {
        int[] next = {0};
        listen(tag -> next[0] = tag.getInt("pipes"));
        IEventBus other = (IEventBus) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IEventBus.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("post") && arguments.length == 1) return bus.post((net.neoforged.bus.api.Event) arguments[0]);
            throw new IllegalStateException("the guard breaks here");
        });
        ChunkReadGuard.post(other, new ChunkDataEvent.Load(chunk, tag(5, 7), ChunkType.LEVELCHUNK), level, "oldmod"::equals);
        assertEquals(5, next[0]);
    }

    /** The game saves no chunk whose event threw. At each of the three places the chunk is saved as the mods wrote it; the next one has the old data again. */
    @Test
    void theGuardBreaksWhileAChunkIsSaved() {
        for (int place = 0; place < 3; place++) {
            IEventBus own = BusBuilder.builder().build();
            own.addListener(ChunkDataEvent.Load.class, e -> {
                e.getData().getInt("pipes");
                throw in("oldmod", new IllegalStateException("cannot read"));
            });
            ChunkReadGuard.post(own, new ChunkDataEvent.Load(chunk, tag(5, null), ChunkType.LEVELCHUNK), level, "oldmod"::equals);
            Breaks data = new Breaks();
            data.putInt("xPos", 2);
            var event = new ChunkDataEvent.Save(chunk, level, data);
            data.now = place == 0;
            ChunkReadGuard.begin(event);
            data.now = place == 1;
            ChunkReadGuard.turn("oldmod");
            data.putInt("pipes", 0);
            data.now = place == 2;
            ChunkReadGuard.end(event);
            data.now = false;
            assertEquals(tag(0, null), data, "place " + place);
            assertEquals(tag(5, null), saved(0, null), "place " + place);
        }
    }

    /** A modern mod that fails in every chunk does not fill the log. */
    @Test
    void aModernModsExceptionIsNotLoggedForEveryChunk() {
        int[] lines = {0};
        var appender = new org.apache.logging.log4j.core.appender.AbstractAppender("chunk-read-guard-test", null, null, true, org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override
            public void append(org.apache.logging.log4j.core.LogEvent event) {
                lines[0]++;
            }
        };
        appender.start();
        var logger = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/SavedData");
        logger.addAppender(appender);
        try {
            listen(tag -> {
                throw in("loudmod", new IllegalStateException());
            });
            for (int i = 0; i < 1000; i++) read(tag(5, null));
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }
        assertTrue(lines[0] >= 1 && lines[0] <= 11, () -> lines[0] + " lines for 1000 chunks");
    }

    @Test
    void withoutAFailureNothingIsKept() {
        listen(tag -> {});
        read(tag(5, 7));
        assertEquals(tag(null, null), saved(null, null));
    }

    /** What it costs when all is well: printed, for the record. */
    @Test
    void whatAChunkThatReadsWellCosts() {
        listen(tag -> {});
        CompoundTag full = tag(5, 7);
        for (String key : OldChunkFormat.TODAYS) if (!full.contains(key)) full.put(key, new net.minecraft.nbt.ListTag());
        var event = new ChunkDataEvent.Load(chunk, full, ChunkType.LEVELCHUNK);
        long[] best = {Long.MAX_VALUE, Long.MAX_VALUE};
        for (int round = 0; round < 40; round++) {
            long a = System.nanoTime();
            for (int i = 0; i < 5000; i++) bus.post(event);
            long b = System.nanoTime();
            for (int i = 0; i < 5000; i++) ChunkReadGuard.post(bus, event, level, "oldmod"::equals);
            long c = System.nanoTime();
            best[0] = Math.min(best[0], (b - a) / 5000);
            best[1] = Math.min(best[1], (c - b) / 5000);
        }
        System.out.println("chunk read event: the bus " + best[0] + " ns, guarded " + best[1] + " ns");
        assertTrue(best[1] < 1_000_000, "a chunk's reading takes milliseconds");
    }

    @Retention(RetentionPolicy.RUNTIME)
    private @interface Subscribe {}

    private static class Posted {}

    private static final class OldLoad extends Posted implements ChunkReadGuard.Reads {
        private CompoundTag data;
    }

    private static final class OldSave extends Posted implements ChunkReadGuard.Writes {
        private CompoundTag data;
    }

    /** A 1.7.10 or 1.12.2 mod: their bus lets the next listener have its turn, but the one that failed wrote its empty start over its data. */
    private static final class OldMod {
        private int asked, writes;

        @Subscribe
        private void load(OldLoad e) {
            asked++;
            throw new IllegalStateException("cannot read");
        }

        @Subscribe
        private void save(OldSave e) {
            e.data.getCompound("Level").putInt("pipes", writes);
        }
    }

    @Test
    void theDataOfAModOnAnOlderVersionsBus() {
        var old = new ReflectiveEventBus("test-chunk-read", new ReflectiveEventBus.Adapter() {
            @Override
            public Class<? extends Annotation> subscribeAnnotation() {
                return Subscribe.class;
            }

            @Override
            public Class<?> eventBaseClass() {
                return Posted.class;
            }

            @Override
            public int priority(Annotation subscribe) {
                return 0;
            }

            @Override
            public boolean receiveCanceled(Annotation subscribe) {
                return true;
            }

            @Override
            public boolean isCanceled(Object event) {
                return false;
            }
        });
        OldMod mod = new OldMod();
        old.register(mod);
        bus.addListener(ChunkDataEvent.Load.class, e -> ChunkLevelTag.during(e.getData(), data -> {
            var event = new OldLoad();
            event.data = data;
            old.post(event);
        }));
        CompoundTag full = tag(null, null), level = new CompoundTag();
        level.putInt("pipes", 5);
        full.put("Level", level);
        for (int i = 0; i < 1200; i++) read(full.copy());
        assertEquals(1200, mod.asked, "it is asked for every chunk, or it would write its empty start into the next ones");
        assertEquals(full, savedBy(old));
        assertEquals(full, savedBy(old));
        mod.writes = 3;
        assertEquals(3, savedBy(old).getCompound("Level").getInt("pipes"));
    }

    private CompoundTag savedBy(ReflectiveEventBus old) {
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, level, data);
        ChunkReadGuard.begin(event);
        ChunkLevelTag.during(data, root -> {
            var posted = new OldSave();
            posted.data = root;
            old.post(posted);
        });
        ChunkReadGuard.end(event);
        return data;
    }
}
