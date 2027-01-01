package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkEvent;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.UnfinishedChunk;
import org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads;

/** A chunk that goes before it was in the world: a mod that had its load event drops what it keeps for it at the unload event. */
class UnfinishedChunkUnload1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        private final List<String> gone = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void unload(ChunkEvent.Unload e) {
            gone.add(e.getChunk().x + " " + e.getChunk().z + " " + (e.getWorld() != null));
        }
    }

    private static List<String> gone(java.util.function.BiConsumer<EarlyChunkLoads, Long> before, BlocksLevel level, int times) throws Exception {
        return gone(before, level, times, true);
    }

    /** What the mod hears when the chunk goes {@code times} times, after {@code before} happened to it. */
    private static List<String> gone(java.util.function.BiConsumer<EarlyChunkLoads, Long> before, BlocksLevel level, int times, boolean running) throws Exception {
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", running);
        var chunk = UnfinishedChunk.saved(level, ChunkStatus.CARVERS).getChunk();
        var early = WorldEvents1122.class.getDeclaredField("EARLY");
        early.setAccessible(true);
        before.accept((EarlyChunkLoads) early.get(null), chunk.getPos().toLong());
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            for (int i = 0; i < times; i++) WorldEvents1122.chunkLeft(level, chunk);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.gone;
    }

    @Test
    void aModThatHadItsLoadEventHearsOnceThatItGoes() throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        assertEquals(List.of("-2 3 true"), gone((early, pos) -> early.post(level, pos), level, 2));
    }

    @Test
    void alsoWhenItsLoadEventIsDueAgain() throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        assertEquals(List.of("-2 3 true"), gone((early, pos) -> {
            early.post(level, pos);
            early.refused(level, pos);
        }, level, 1));
    }

    public static final class Reader {
        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent.Load e) {}
    }

    /** It never had a load event in this life; what the mod had saved with it came back, and is dropped now. */
    @Test
    void alsoAfterItsSavedDataCameBack() throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        var reader = new Reader();
        MinecraftForge.EVENT_BUS.register(reader);
        try {
            var data = new net.minecraft.nbt.CompoundTag();
            data.putBoolean("legacyconnector:unfinished_1.12.2", true);
            assertEquals(List.of("-2 3 true"), gone((early, pos) -> WorldEvents1122.chunkRead(UnfinishedChunk.read(level, ChunkStatus.CARVERS, data)), level, 1));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(reader);
        }
    }

    @Test
    void oneThatNeverHeardOfItDoesNot() throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        assertEquals(List.of(), gone((early, pos) -> {}, level, 1));
    }

    /** The old games wrote the chunks of a world that is closed and dropped it: no chunk of it had the event. */
    @Test
    void theCloseOfAWorldIsNoUnload() throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        assertEquals(List.of(), gone((early, pos) -> early.post(level, pos), level, 1, false));
    }

    /** A mod like LibrarianLib: it forgets what it keeps for a chunk when that unloads, and writes it when the chunk is saved. */
    public static final class Keeper {
        private final java.util.Map<String, Integer> kept = new java.util.HashMap<>(java.util.Map.of("-2 3", 7));

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void unload(ChunkEvent.Unload e) {
            kept.remove(e.getChunk().x + " " + e.getChunk().z);
        }

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void save(legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent.Save e) {
            Integer note = kept.get(e.getChunk().x + " " + e.getChunk().z);
            if (note != null) e.getData().setInteger("note", note);
        }
    }

    /** What is in the saved chunk of a mod that forgets at the unload, when the chunk unloads and is written, as the game does it. */
    private static int saved(boolean running) throws Exception {
        BlocksLevel level = UnfinishedChunk.level(null);
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", running);
        var save = UnfinishedChunk.saved(level, ChunkStatus.FEATURES);
        var early = WorldEvents1122.class.getDeclaredField("EARLY");
        early.setAccessible(true);
        ((EarlyChunkLoads) early.get(null)).post(level, save.getChunk().getPos().toLong());
        var keeper = new Keeper();
        MinecraftForge.EVENT_BUS.register(keeper);
        try {
            WorldEvents1122.chunkLeft(level, save.getChunk());
            WorldEvents1122.chunkSaved(save);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(keeper);
        }
        return save.getData().getInt("note");
    }

    @Test
    void theCloseOfAWorldSavesWhatAModKeepsForAChunk() throws Exception {
        assertEquals(7, saved(false));
    }

    /** In the old games too: the event came before the save there. */
    @Test
    void aModThatForgetsAtTheUnloadHasNothingToSaveWhileTheGameRuns() throws Exception {
        assertEquals(0, saved(true));
    }
}
