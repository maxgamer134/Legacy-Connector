package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AnchoredChunks;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.UnfinishedChunk;
import org.kylebeep.legacyconnector.core.ChunkViewAnchor;
import org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads;

/** The chunk a generator was given is the one of all its events: a mod puts what it keeps for the chunk into a map by it, writes it at the save and takes it out at the unload. */
class ChunkOfTheEvents1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        private final List<String> names = new ArrayList<>();
        private final List<Chunk> chunks = new ArrayList<>();

        private void note(String name, Chunk chunk) {
            names.add(name);
            chunks.add(chunk);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void load(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Load e) {
            note("load", e.getChunk());
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void unload(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkEvent.Unload e) {
            note("unload", e.getChunk());
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load e) {
            note("read", e.getChunk());
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void save(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save e) {
            note("save", e.getChunk());
        }
    }

    private interface Events {
        void post() throws Exception;
    }

    /** What the mods hear: these events, each with this chunk. */
    private static void heard(List<String> names, Chunk chunk, Events events) throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            events.post();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(names, listener.names);
        for (int i = 0; i < names.size(); i++) assertSame(chunk, listener.chunks.get(i), names.get(i) + ", event " + i);
    }

    private static EarlyChunkLoads early() throws ReflectiveOperationException {
        var early = EventBridge1710.class.getDeclaredField("EARLY");
        early.setAccessible(true);
        return (EarlyChunkLoads) early.get(null);
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return UnfinishedChunk.level(null);
    }

    @Test
    void fromTheGeneratorToTheUnload() throws Exception {
        var level = level();
        var proto = AnchoredChunks.generated(level, ChunkStatus.FEATURES);
        var chunk = Chunk.mcc$of(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), proto);
        heard(List.of("save", "load", "save", "unload"), chunk, () -> {
            EventBridge1710.chunkSaved(new ChunkDataEvent.Save(proto, level, new CompoundTag()));
            var full = AnchoredChunks.loaded(level);
            ChunkViewAnchor.promoted(proto, full);
            EventBridge1710.chunkLoaded(new ChunkEvent.Load(full, true));
            EventBridge1710.chunkSaved(new ChunkDataEvent.Save(full, level, new CompoundTag()));
            EventBridge1710.chunkUnloaded(new ChunkEvent.Unload(full));
        });
    }

    @Test
    void fromTheFileToTheUnload() throws Exception {
        var level = level();
        var full = AnchoredChunks.loaded(level);
        var chunk = Chunk.mcc$of(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), full);
        heard(List.of("read", "load", "save", "unload"), chunk, () -> {
            EventBridge1710.chunkRead(new ChunkDataEvent.Load(full, new CompoundTag(), ChunkType.LEVELCHUNK));
            EventBridge1710.chunkLoaded(new ChunkEvent.Load(full, false));
            EventBridge1710.chunkSaved(new ChunkDataEvent.Save(full, level, new CompoundTag()));
            EventBridge1710.chunkUnloaded(new ChunkEvent.Unload(full));
        });
    }

    /** It goes before it was ever in the world. */
    @Test
    void ofAnUnfinishedOneToo() throws Exception {
        var level = level();
        var proto = AnchoredChunks.generated(level, ChunkStatus.FEATURES);
        var chunk = Chunk.mcc$of(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), proto);
        early().post(level, proto.getPos().toLong());
        heard(List.of("unload", "save"), chunk, () -> {
            EventBridge1710.chunkLeft(level, proto);
            EventBridge1710.chunkSaved(new ChunkDataEvent.Save(proto, level, new CompoundTag()));
        });
    }
}
