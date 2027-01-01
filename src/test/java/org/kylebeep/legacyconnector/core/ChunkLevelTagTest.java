package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Mods find the chunk's position in {@code Level}, and what they put there is saved and read again. */
class ChunkLevelTagTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Data handed to a mod for up to 1.16.5 turns the saving of unchanged chunks on, for every test after this one too. */
    @AfterEach
    void forget() {
        UnchangedChunkSaves.forget();
    }

    private static CompoundTag chunk() {
        CompoundTag root = new CompoundTag();
        root.putInt("xPos", 5);
        root.putInt("zPos", -9);
        root.putLong("InhabitedTime", 40);
        root.putString("Status", "minecraft:full");
        root.put("block_entities", new ListTag());
        return root;
    }

    @Test
    void a1710ModReadsThePositionAndKeepsItsData() {
        CompoundTag root = chunk(), before = root.copy();
        ChunkLevelTag.during(root, tag -> {
            var data = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag);
            var level = data.getCompoundTag("Level");
            assertEquals(5, level.getInteger("xPos"));
            assertEquals(-9, level.getInteger("zPos"));
            assertTrue(level.getBoolean("TerrainPopulated"));
        });
        assertEquals(before, root, "nothing stays when no mod put something there");
        ChunkLevelTag.during(root, tag -> new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag).getCompoundTag("Level").setInteger("own", 7));
        assertEquals(java.util.Set.of("own"), root.getCompound("Level").getAllKeys());
        CompoundTag read = root.copy();
        ChunkLevelTag.during(read, tag -> {
            var level = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag).getCompoundTag("Level");
            assertEquals(7, level.getInteger("own"));
            assertEquals(5, level.getInteger("xPos"));
        });
        assertEquals(root, read);
    }

    /** A mod loads a chunk through the old loader and posts the loading event itself with the data it got. */
    @Test
    void theDataGivenBesideAChunkHoldsWhatModsSaved() {
        CompoundTag root = chunk();
        root.putFloat("radiation", 3.5F);
        root.put("Level", new CompoundTag());
        root.getCompound("Level").putInt("own", 7);
        CompoundTag before = root.copy();
        var data = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(ChunkLevelTag.saved(root));
        assertEquals(3.5F, data.getFloat("radiation"));
        assertEquals(7, data.getCompoundTag("Level").getInteger("own"));
        assertEquals(5, data.getCompoundTag("Level").getInteger("xPos"));
        assertEquals(before, root, "the tag may be the one another thread is writing");
    }

    @Test
    void a1122ModToo() {
        CompoundTag root = chunk();
        ChunkLevelTag.during(root, tag -> {
            var level = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag).getCompoundTag("Level");
            assertEquals(-9, level.getInteger("zPos"));
            level.setInteger("own", 7);
            assertSame(root.get("block_entities"), tag.getCompound("Level").get("TileEntities"));
        });
        assertEquals(java.util.Set.of("own"), root.getCompound("Level").getAllKeys());
    }

    @Test
    void aListenerThatFailsLeavesNothing() {
        CompoundTag root = chunk(), before = root.copy();
        try {
            ChunkLevelTag.during(root, tag -> {
                throw new IllegalStateException();
            });
        } catch (IllegalStateException expected) {
            // the mod's
        }
        assertEquals(before, root);
    }

    /** 1.13 to 1.17.1: each mod asks the event for the data itself. */
    @Test
    void aLaterModToo() {
        CompoundTag root = chunk();
        var save = new net.neoforged.neoforge.event.level.ChunkDataEvent.Save(null, null, root);
        ChunkLevelTag.data(save).getCompound("Level").putInt("own", 7);
        assertSame(root, ChunkLevelTag.data(save));
        assertEquals(7, root.getCompound("Level").getInt("own"));
        assertEquals(5, root.getCompound("Level").getInt("xPos"));
        assertFalse(root.getCompound("Level").contains("TileEntities"), "not saved twice");
    }

    /** C2ME reads a chunk from the tag another thread is still writing: nothing may be put into that one, or the write fails. */
    @Test
    void theTagBeingWrittenIsLeftAlone() throws Exception {
        CompoundTag saved = chunk();
        CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        saved.getList("block_entities", 10).add(chest);
        saved.put("Heightmaps", new CompoundTag());
        ChunkLevelTag.during(saved, tag -> {
            tag.getCompound("Level").putInt("own", 7);
            tag.put("beside", new CompoundTag());
        });
        CompoundTag before = saved.copy();
        var writer = saved.getAllKeys().iterator();
        var writerInLevel = saved.getCompound("Level").getAllKeys().iterator();
        writer.next();

        CompoundTag read = ChunkLevelTag.own(saved);
        ChunkLevelTag.during(read, tag -> {
            assertEquals(7, tag.getCompound("Level").getInt("own"));
            tag.getCompound("beside").putInt("more", 1);
            tag.getCompound("Level").getList("TileEntities", 10).getCompound(0).putInt("more", 1);
            tag.getCompound("Level").getList("TileEntities", 10).add(new CompoundTag());
        });
        ChunkLevelTag.data(UnchangedChunkSavesTest.loading(read));

        writer.next();
        writerInLevel.next();
        assertEquals(before, saved);
        assertEquals(2, read.getList("block_entities", 10).size(), "what the mod changed is what the game reads");
        assertEquals(1, read.getList("block_entities", 10).getCompound(0).getInt("more"));
        assertSame(saved.get("Heightmaps"), read.get("Heightmaps"), "what no mod is handed is not copied");
    }

    /** Up to 1.15.2 a mod wrote into Level of the saving event's data and read it from the loading event's data itself. */
    @Test
    void aModOf1152ReadsWhatItWrote() throws Exception {
        CompoundTag root = chunk();
        ChunkLevelTag.dataTo1152(new net.neoforged.neoforge.event.level.ChunkDataEvent.Save(null, null, root)).getCompound("Level").putInt("own", 7);
        CompoundTag read = ChunkLevelTag.dataTo1152(UnchangedChunkSavesTest.loading(root.copy()));
        assertEquals(7, read.getInt("own"));
        assertEquals(5, read.getInt("xPos"));
        assertFalse(read.contains("Level"));
    }

    /** The translated call takes the class the mod's call named, so each helper of the tables is there for the event and both of its kinds. */
    @Test
    void everyHelperTakesTheClassTheModNamed() throws Exception {
        for (String helper : new String[] {"data", "data1165", "dataTo1152"}) {
            for (Class<?> event : new Class<?>[] {net.neoforged.neoforge.event.level.ChunkDataEvent.class, net.neoforged.neoforge.event.level.ChunkDataEvent.Load.class,
                    net.neoforged.neoforge.event.level.ChunkDataEvent.Save.class}) {
                assertSame(CompoundTag.class, ChunkLevelTag.class.getMethod(helper, event).getReturnType());
            }
        }
    }
}
