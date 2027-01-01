package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.UnfinishedChunk;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator;

/** A chunk that was begun on one visit and is finished on a later one: the mod gets back what it saved with it. */
class UnfinishedChunkNotes1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        private final List<String> read = new ArrayList<>();
        private int saved;

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void save(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Save e) {
            saved++;
            e.getData().setInteger("note", 7);
        }

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load e) {
            read.add(e.getChunk().xPosition + " " + e.getChunk().zPosition + " " + e.getData().getInteger("note") + " " + (e.world != null));
        }
    }

    private static List<String> read(net.minecraft.world.level.chunk.ChunkGenerator generator, ChunkStatus status) throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            EventBridge1710.chunkRead(UnfinishedChunk.read(UnfinishedChunk.level(generator), status));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.read;
    }

    /** Saved after this step and read again: how often the mod was asked at the save, and what it got back. */
    private static String savedAndRead(net.minecraft.world.level.chunk.ChunkGenerator generator, ChunkStatus status) throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var level = UnfinishedChunk.level(generator);
            var save = UnfinishedChunk.saved(level, status);
            EventBridge1710.chunkSaved(save);
            EventBridge1710.chunkRead(UnfinishedChunk.read(level, status, save.getData()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.saved + " " + listener.read;
    }

    /** The old game saved every chunk that had its land with the mods' data, decorated or not. */
    @Test
    void whatAModSavesWithAChunkOfTheGamesLandComesBack() throws Exception {
        assertEquals("1 [-2 3 7 true]", savedAndRead(null, ChunkStatus.CARVERS), "its land is made, nothing is decorated");
        assertEquals("1 [-2 3 7 true]", savedAndRead(null, ChunkStatus.FEATURES), "decorated");
    }

    @Test
    void whatAModSavesWithAChunkOfItsOwnLandComesBack() throws Exception {
        assertEquals("1 [-2 3 7 true]", savedAndRead(Allocated.of(LegacyChunkGenerator.class), ChunkStatus.NOISE));
    }

    /** An earlier build left no mark: the chunk stays with the game, whatever a mod wrote into it then, until this build has saved it. */
    @Test
    void aChunkOfAnEarlierBuildComesOnceItWasSavedAgain() throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var level = UnfinishedChunk.level(null);
            EventBridge1710.chunkRead(UnfinishedChunk.read(level, ChunkStatus.CARVERS));
            assertEquals(List.of(), listener.read, "it has the mod's note and no mark");
            var save = UnfinishedChunk.saved(level, ChunkStatus.CARVERS);
            EventBridge1710.chunkSaved(save);
            EventBridge1710.chunkRead(UnfinishedChunk.read(level, ChunkStatus.CARVERS, save.getData()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals("1 [-2 3 7 true]", listener.saved + " " + listener.read);
    }

    /** No old game had a chunk without its land: the mod is not asked, so it does not drop what it keeps for that place. */
    @Test
    void aChunkWithoutItsLandIsNoChunkYet() throws Exception {
        assertEquals("0 []", savedAndRead(null, ChunkStatus.SURFACE), "the game's land before its caves");
        assertEquals("0 []", savedAndRead(Allocated.of(LegacyChunkGenerator.class), ChunkStatus.BIOMES), "before the mod's land");
    }

    @Test
    void aChunkOfTheModsLandGivesTheModItsNote() throws Exception {
        var generator = Allocated.of(LegacyChunkGenerator.class);
        assertEquals(List.of("-2 3 7 true"), read(generator, ChunkStatus.NOISE), "its land is made");
        assertEquals(List.of("-2 3 7 true"), read(generator, ChunkStatus.FEATURES), "decorated");
    }

    /** What the save did not hand to the mods does not come to them either. */
    @Test
    void whereNothingWasSavedNothingIsRead() throws Exception {
        assertEquals(List.of(), read(Allocated.of(LegacyChunkGenerator.class), ChunkStatus.BIOMES), "before its land");
        assertEquals(List.of(), read(null, ChunkStatus.FEATURES), "the game's land");
    }
}
