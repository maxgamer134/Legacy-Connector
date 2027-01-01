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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.event.ReflectiveEventBus;

/** A hosted mod's listener that throws while a chunk is read costs neither the chunk nor what it or another mod keeps in it. */
class ChunkReadGuardTest {
    private LevelChunk chunk;
    private final IEventBus bus = BusBuilder.builder().build();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void chunk() throws Exception {
        chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(2, 3));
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
        ChunkReadGuard.post(bus, new ChunkDataEvent.Load(chunk, saved, ChunkType.LEVELCHUNK), module -> module.startsWith("oldmod"));
    }

    private void fails() {
        listen(tag -> {
            throw in("oldmod", new IllegalStateException("cannot read"));
        });
    }

    /** The next save: "oldmod" writes its pipes, "other" the mana; null: nothing. */
    private CompoundTag saved(Integer pipes, Integer mana) {
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, null, data);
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
            var thrown = new IllegalStateException("cannot read");
            thrown.setStackTrace(new StackTraceElement[] {new StackTraceElement("TRANSFORMER", "oldmod", "1", "mod.Reader", "read", "Reader.java", 1),
                    new StackTraceElement("TRANSFORMER", "library", "1", "lib.Listener", "onLoad", "Listener.java", 1),
                    new StackTraceElement("TRANSFORMER", "legacyconnector", "1", ChunkReadGuard.class.getName(), "post", "ChunkReadGuard.java", 1)});
            throw thrown;
        });
        read(tag(5, 7));
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, null, data);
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
            throw in("oldmod2", new NoSuchMethodError("gone"));
        });
        read(tag(5, 7));
        CompoundTag data = tag(null, null);
        var event = new ChunkDataEvent.Save(chunk, null, data);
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
                throw in("oldmod", error);
            });
            ChunkReadGuard.post(own, new ChunkDataEvent.Load(chunk, tag(5, null), ChunkType.LEVELCHUNK), "oldmod"::equals);
        }
        assertEquals(tag(5, null), saved(null, null));
        for (Error error : new Error[] {new OutOfMemoryError(), new ThreadDeath(), new org.kylebeep.legacyconnector.core.worldgen.StoppedRun(null)}) {
            IEventBus own = BusBuilder.builder().build();
            own.addListener(ChunkDataEvent.Load.class, e -> {
                throw in("oldmod", error);
            });
            assertSame(error, assertThrows(Error.class, () -> ChunkReadGuard.post(own, new ChunkDataEvent.Load(chunk, tag(5, null), ChunkType.LEVELCHUNK), "oldmod"::equals)));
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
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, ChunkDataEvent.class, e -> order.add("of both events"));
        bus.post(new ChunkDataEvent.Load(chunk, tag(5, 7), ChunkType.LEVELCHUNK));
        var alone = java.util.List.copyOf(order);
        order.clear();
        read(tag(5, 7));
        assertEquals(11, alone.size());
        assertEquals(alone, order);
    }

    @Test
    void whereTheOldDataLiesIsToldOnceForAMod() {
        fails();
        for (int x = 0; x < 2; x++) {
            read(tag(5, null));
            saved(0, null);
            saved(1, null);
        }
        assertEquals(1, told());
    }

    private static long told() {
        return org.kylebeep.legacyconnector.core.problems.LegacyProblems.reportLines().stream().filter(l -> l.contains("chunk 2 3, region/r.0.0.mca, tag legacyconnector:unread_chunk_data > pipes")).count();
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
            for (int i = 0; i < 5000; i++) ChunkReadGuard.post(bus, event, "oldmod"::equals);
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
        var event = new ChunkDataEvent.Save(chunk, null, data);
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
