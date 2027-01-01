package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An unchanged chunk is saved when it is unloaded once an old mod keeps data in chunks, from the first chunk such a mod reads. */
class UnchangedChunkSavesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    @AfterEach
    void forget() {
        UnchangedChunkSaves.forget();
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws Exception {
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
    }

    /** The event asks its chunk for the level: one that has none. */
    static ChunkDataEvent.Load loading(CompoundTag data) throws Exception {
        return new ChunkDataEvent.Load(bare(ProtoChunk.class), data, null);
    }

    @Test
    void anUnloadedChunkIsSaved() throws Exception {
        LevelChunk chunk = bare(LevelChunk.class);
        Field level = LevelChunk.class.getDeclaredField("level");
        level.setAccessible(true);
        level.set(chunk, bare(ServerLevel.class));
        var tiles = new java.util.HashMap<net.minecraft.core.BlockPos, net.minecraft.world.level.block.entity.BlockEntity>();
        set(net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", chunk, tiles);
        UnchangedChunkSaves.unloading(chunk);
        assertFalse(chunk.isUnsaved(), "no old mod listens");
        UnchangedChunkSaves.listen();
        UnchangedChunkSaves.unloading(chunk);
        assertTrue(chunk.isUnsaved());
    }

    /** A tile entity of 1.12.2 that never calls markDirty was saved with its chunk at the unload; no chunk data listener is needed for that. */
    @Test
    void anUnloadedChunkWithALegacyTileEntityIsSaved() throws Exception {
        LevelChunk chunk = bare(LevelChunk.class);
        set(LevelChunk.class, "level", chunk, bare(ServerLevel.class));
        var at = net.minecraft.core.BlockPos.ZERO;
        for (var type : java.util.List.of(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.class,
                org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.class, org.kylebeep.legacyconnector.vb1_7_3.LegacyB173BlockEntity.class)) {
            chunk.setUnsaved(false);
            var tiles = new java.util.HashMap<net.minecraft.core.BlockPos, net.minecraft.world.level.block.entity.BlockEntity>();
            tiles.put(at, bare(type));
            set(net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", chunk, tiles);
            UnchangedChunkSaves.unloading(chunk);
            assertTrue(chunk.isUnsaved(), type.getSimpleName());
        }
    }

    /** Else a mod that marks its chunk while it is saved has it saved once more, after the unload and without the mod's data. */
    @Test
    void aMarkMadeInTheSavingEventIsGoneAfterIt() throws Exception {
        LevelChunk chunk = bare(LevelChunk.class);
        boolean[] seen = {false};
        UnchangedChunkSaves.saving(chunk, () -> {
            chunk.setUnsaved(true);
            seen[0] = chunk.isUnsaved();
        });
        assertTrue(seen[0], "the event ran");
        assertFalse(chunk.isUnsaved());
        assertThrows(IllegalStateException.class, () -> UnchangedChunkSaves.saving(chunk, () -> {
            chunk.setUnsaved(true);
            throw new IllegalStateException();
        }));
        assertFalse(chunk.isUnsaved());
        chunk.setUnsaved(true);
        UnchangedChunkSaves.saving(chunk, () -> {});
        assertTrue(chunk.isUnsaved(), "a chunk that was changed before stays so");
    }

    /** Else Blood Magic for 1.16 drops the will of a chunk at the edge of the view while the chunk is still loaded. */
    @Test
    void aLoadedChunkThatIsSavedIsNoUnloadedOne() throws Exception {
        LevelChunk chunk = bare(LevelChunk.class);
        ServerLevel world = bare(ServerLevel.class);
        var source = bare(net.minecraft.server.level.ServerChunkCache.class);
        set(ServerLevel.class, "chunkSource", world, source);
        set(LevelChunk.class, "level", chunk, world);
        var pos = new net.minecraft.world.level.ChunkPos(3, 4);
        set(net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", chunk, pos);
        chunk.loaded = true;
        var save = new ChunkDataEvent.Save(chunk, world, new CompoundTag());
        assertFalse(UnchangedChunkSaves.savedAndStays(source, pos), "nothing is being saved");
        ChunkLevelTag.data1165(save);
        assertTrue(UnchangedChunkSaves.savedAndStays(source, pos));
        assertFalse(UnchangedChunkSaves.savedAndStays(source, new net.minecraft.world.level.ChunkPos(3, 5)));
        assertFalse(UnchangedChunkSaves.savedAndStays(bare(net.minecraft.server.level.ServerChunkCache.class), pos), "another dimension");
        chunk.loaded = false;
        assertFalse(UnchangedChunkSaves.savedAndStays(source, pos), "the save of the unload");
    }

    /** Keeps a number for one chunk, as old mods do: writes it when the chunk is saved, and drops it then if the chunk is no longer loaded. */
    private static final class OldMod implements AutoCloseable {
        LevelChunk chunk;
        final List<String> seen = new ArrayList<>();
        Integer held = 7;
        private final boolean shut;
        private final Consumer<ChunkDataEvent.Save> save = e -> {
            if (e.getChunk() != chunk) return;
            seen.add(chunk.loaded ? "save loaded" : "save unloaded");
            if (held != null) e.getData().putInt("held", held);
            if (!chunk.loaded) held = null;
        };
        private final Consumer<ChunkEvent.Unload> unload = e -> {
            if (e.getChunk() == chunk) seen.add(chunk.loaded ? "unload loaded" : "unload");
        };

        OldMod() throws Exception {
            chunk = bare(LevelChunk.class);
            set(LevelChunk.class, "level", chunk, bare(ServerLevel.class));
            set(net.minecraft.world.level.chunk.ChunkAccess.class, "chunkPos", chunk, new net.minecraft.world.level.ChunkPos(3, 4));
            set(net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", chunk, new java.util.HashMap<>()); // the layer looks for its own at the unload
            chunk.loaded = true;
            shut = shutdown().getBoolean(NeoForge.EVENT_BUS);
            NeoForge.EVENT_BUS.start();
            UnchangedChunkSaves.listen();
            NeoForge.EVENT_BUS.addListener(ChunkDataEvent.Save.class, save);
            NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, unload);
        }

        private static Field shutdown() throws ReflectiveOperationException {
            Field f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
            f.setAccessible(true);
            return f;
        }

        /** What the mixin and the game do in {@code LevelChunk.setLoaded}. */
        void setLoaded(boolean loaded) {
            if (loaded) UnchangedChunkSaves.loading(chunk);
            else UnchangedChunkSaves.unloading(chunk);
            chunk.loaded = loaded;
        }

        CompoundTag save() {
            CompoundTag data = new CompoundTag();
            NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, chunk.getLevel(), data));
            return data;
        }

        void unload() {
            NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(chunk));
        }

        @Override
        public void close() throws Exception {
            NeoForge.EVENT_BUS.unregister(save);
            NeoForge.EVENT_BUS.unregister(unload);
            shutdown().setBoolean(NeoForge.EVENT_BUS, shut);
        }
    }

    /** C2ME saves before the unload event; when a player comes back meanwhile it keeps the chunk and posts nothing. */
    @Test
    void anUnloadTakenBackAfterTheSaveLosesNothing() throws Exception {
        try (OldMod mod = new OldMod()) {
            mod.setLoaded(false);
            assertEquals(7, mod.save().getInt("held"));
            assertFalse(mod.chunk.loaded, "only the mods saw it as loaded");
            mod.setLoaded(true);
            assertEquals(7, mod.save().getInt("held"), "the next save has the data too");
            assertEquals(List.of("save loaded", "save loaded"), mod.seen);
        }
    }

    @Test
    void aChunkSavedBeforeItsUnloadIsLetGoAfterIt() throws Exception {
        try (OldMod mod = new OldMod()) {
            mod.setLoaded(false);
            assertEquals(7, mod.save().getInt("held"));
            mod.unload();
            assertEquals(List.of("save loaded", "unload", "save unloaded"), mod.seen);
            assertEquals(null, mod.held);
        }
    }

    /** The order of the game, today and in the old versions. */
    @Test
    void aChunkSavedAfterItsUnloadIsSavedOnce() throws Exception {
        try (OldMod mod = new OldMod()) {
            mod.setLoaded(false);
            mod.unload();
            assertEquals(7, mod.save().getInt("held"));
            assertEquals(List.of("unload", "save unloaded"), mod.seen);
            assertEquals(null, mod.held);
        }
    }

    private static void set(Class<?> owner, String name, Object on, Object value) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        f.set(on, value);
    }

    @Test
    void theFirstChunkReadIsEnough() throws Exception {
        ChunkLevelTag.data(loading(new CompoundTag()));
        assertFalse(UnchangedChunkSaves.listening(), "1.17.1 saved changed chunks only");
        ChunkLevelTag.data1165(loading(new CompoundTag()));
        assertTrue(UnchangedChunkSaves.listening());
    }

    @Test
    void aModOf1152Too() throws Exception {
        ChunkLevelTag.dataTo1152(loading(new CompoundTag()));
        assertTrue(UnchangedChunkSaves.listening());
    }
}
