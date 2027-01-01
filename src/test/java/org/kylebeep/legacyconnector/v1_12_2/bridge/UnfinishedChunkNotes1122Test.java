package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.UnfinishedChunk;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122;

/** A chunk that was begun on one visit and is finished on a later one: the mod gets back what it saved with it. */
class UnfinishedChunkNotes1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        private final List<String> read = new ArrayList<>();
        private int saved;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void save(legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent.Save e) {
            saved++;
            e.getData().setInteger("note", 7);
        }

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent.Load e) {
            read.add(e.getChunk().x + " " + e.getChunk().z + " " + e.getData().getInteger("note") + " " + (e.getWorld() != null));
        }
    }

    private static List<String> read(net.minecraft.world.level.chunk.ChunkGenerator generator, ChunkStatus status) throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            WorldEvents1122.chunkRead(UnfinishedChunk.read(UnfinishedChunk.level(generator), status));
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
            WorldEvents1122.chunkSaved(save);
            WorldEvents1122.chunkRead(UnfinishedChunk.read(level, status, save.getData()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        return listener.saved + " " + listener.read;
    }

    /** A saved chunk as the game writes it, with a mark of this layer's own. */
    private static net.minecraft.nbt.CompoundTag gamesOwn() {
        var data = new net.minecraft.nbt.CompoundTag();
        for (String key : new String[] {"DataVersion", "xPos", "yPos", "zPos", "LastUpdate"}) data.putInt(key, 1);
        data.putString("Status", "minecraft:carvers");
        for (String key : new String[] {"structures", "Heightmaps", "CarvingMasks", "UpgradeData", "neoforge:attachments"}) data.put(key, new net.minecraft.nbt.CompoundTag());
        for (String key : new String[] {"sections", "block_entities", "PostProcessing", "entities", "neoforge:aux_lights"}) data.put(key, new net.minecraft.nbt.ListTag());
        data.putBoolean("legacyconnector:unfinished_1.7.10", true);
        return data;
    }

    /** The old game saved every chunk that had its land with the mods' data, decorated or not. */
    @Test
    void whatAModSavesWithAChunkOfTheGamesLandComesBack() throws Exception {
        assertEquals("1 [-2 3 7 true]", savedAndRead(null, ChunkStatus.CARVERS), "its land is made, nothing is decorated");
        assertEquals("1 [-2 3 7 true]", savedAndRead(null, ChunkStatus.FEATURES), "decorated");
    }

    @Test
    void whatAModSavesWithAChunkOfItsOwnLandComesBack() throws Exception {
        assertEquals("1 [-2 3 7 true]", savedAndRead(Allocated.of(LegacyChunkGenerator1122.class), ChunkStatus.NOISE));
    }

    /** An earlier build left no mark. What a mod wrote into the chunk then comes back, as the next save would write the chunk without it. */
    @Test
    void whatAModWroteWithAnEarlierBuildIsNotLost() throws Exception {
        assertEquals(List.of("-2 3 7 true"), read(null, ChunkStatus.CARVERS));
    }

    /** One without anything of a mod in it stays with the game until this build has saved it. */
    @Test
    void anEmptyChunkOfAnEarlierBuildComesOnceItWasSavedAgain() throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var level = UnfinishedChunk.level(null);
            WorldEvents1122.chunkRead(UnfinishedChunk.read(level, ChunkStatus.CARVERS, gamesOwn()));
            assertEquals(List.of(), listener.read, "nothing of a mod and no mark");
            var save = UnfinishedChunk.saved(level, ChunkStatus.CARVERS);
            WorldEvents1122.chunkSaved(save);
            WorldEvents1122.chunkRead(UnfinishedChunk.read(level, ChunkStatus.CARVERS, save.getData()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals("1 [-2 3 7 true]", listener.saved + " " + listener.read);
    }

    /** No old game had a chunk without its land: the mod is not asked, so it does not drop what it keeps for that place. */
    @Test
    void aChunkWithoutItsLandIsNoChunkYet() throws Exception {
        assertEquals("0 []", savedAndRead(null, ChunkStatus.SURFACE), "the game's land before its caves");
        assertEquals("0 []", savedAndRead(Allocated.of(LegacyChunkGenerator1122.class), ChunkStatus.BIOMES), "before the mod's land");
    }

    @Test
    void aChunkOfTheModsLandGivesTheModItsNote() throws Exception {
        assertEquals(List.of("-2 3 7 true"), read(Allocated.of(LegacyChunkGenerator1122.class), ChunkStatus.NOISE));
    }

    @Test
    void aDecoratedChunkOfTheGamesLandGivesItToo() throws Exception {
        assertEquals(List.of("-2 3 7 true"), read(null, ChunkStatus.FEATURES));
    }

    /** The steps that follow still make it: a mod that finds no note would decorate it a second time. */
    @Test
    void aChunkThatIsNotDecoratedYetComesLater() throws Exception {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            WorldEvents1122.chunkRead(UnfinishedChunk.read(UnfinishedChunk.level(null), ChunkStatus.CARVERS, gamesOwn()));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(), listener.read, "the game's land");
        assertEquals(List.of(), read(null, ChunkStatus.SURFACE), "no land yet");
        assertEquals(List.of(), read(Allocated.of(LegacyChunkGenerator1122.class), ChunkStatus.BIOMES), "before the mod's land");
    }
}
