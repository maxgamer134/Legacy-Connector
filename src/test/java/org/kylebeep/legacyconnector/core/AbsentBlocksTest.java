package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Land made of a mod's blocks, read and saved while the mod is away and read again with it. */
class AbsentBlocksTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final Predicate<CompoundTag> AWAY = s -> !s.getString("Name").startsWith("madeup:"), THERE = s -> true;

    private static CompoundTag state(String name, String meta) {
        CompoundTag s = new CompoundTag();
        s.putString("Name", name);
        if (meta != null) {
            CompoundTag p = new CompoundTag();
            p.putString("meta", meta);
            s.put("Properties", p);
        }
        return s;
    }

    /** Two sections: -4 wholly of one block of the mod; 0 with five states over the cells in turn. */
    private static CompoundTag chunk() {
        CompoundTag chunk = new CompoundTag();
        chunk.putInt("xPos", -2);
        chunk.putInt("zPos", 3);
        ListTag sections = new ListTag();
        sections.add(section(-4, state("madeup:rock", "7")));
        sections.add(section(0, state("minecraft:air", null), state("minecraft:stone", null), state("madeup:machine", "3"), state("madeup:machine", "12"), state("madeup:rock", "0")));
        chunk.put("sections", sections);
        CompoundTag heights = new CompoundTag();
        heights.putLongArray("WORLD_SURFACE", new long[37]);
        chunk.put("Heightmaps", heights);
        chunk.putBoolean("isLightOn", true);
        ListTag tiles = new ListTag();
        tiles.add(at(2, 0, 0, "id", "legacyconnector:tile", "Items", "7 gems")); // cell 2: the machine of 3
        tiles.add(at(1, 0, 0, "id", "minecraft:chest", "Items", "stays"));
        chunk.put("block_entities", tiles);
        ListTag ticks = new ListTag();
        ticks.add(at(3, 0, 0, "i", "madeup:machine", "p", "0"));
        ticks.add(at(1, 0, 0, "i", "minecraft:stone", "p", "0"));
        chunk.put("block_ticks", ticks);
        return chunk;
    }

    /** At cell x, y, z of the chunk -2, 3. */
    private static CompoundTag at(int x, int y, int z, String... more) {
        CompoundTag t = new CompoundTag();
        t.putInt("x", -32 + x);
        t.putInt("y", y);
        t.putInt("z", 48 + z);
        for (int i = 0; i < more.length; i += 2) t.putString(more[i], more[i + 1]);
        return t;
    }

    private static CompoundTag section(int y, CompoundTag... states) {
        CompoundTag blocks = new CompoundTag(), section = new CompoundTag();
        ListTag palette = new ListTag();
        for (CompoundTag s : states) palette.add(s);
        blocks.put("palette", palette);
        if (states.length > 1) {
            int[] cells = new int[4096];
            for (int i = 0; i < 4096; i++) cells[i] = i % states.length;
            blocks.putLongArray("data", new SimpleBitStorage(Math.max(4, Mth.ceillog2(states.length)), 4096, cells).getRaw());
        }
        section.putByte("Y", (byte) y);
        section.put("block_states", blocks);
        section.putByteArray("SkyLight", new byte[2048]);
        return section;
    }

    private static CompoundTag cell(CompoundTag chunk, int section, int cell) {
        CompoundTag blocks = chunk.getList("sections", Tag.TAG_COMPOUND).getCompound(section).getCompound("block_states");
        ListTag palette = blocks.getList("palette", Tag.TAG_COMPOUND);
        if (palette.size() == 1) return palette.getCompound(0);
        return palette.getCompound(new SimpleBitStorage(Math.max(4, Mth.ceillog2(palette.size())), 4096, blocks.getLongArray("data")).get(cell));
    }

    private static void read(CompoundTag chunk, Predicate<CompoundTag> known) {
        AbsentBlocks.takeOut(chunk, AbsentBlocks.putBack(chunk), known);
    }

    private static CompoundTag kept(CompoundTag chunk) {
        return chunk.getCompound("neoforge:attachments").getCompound(AbsentBlocks.KEY);
    }

    private static void set(CompoundTag chunk, int section, int cell, CompoundTag state) {
        CompoundTag blocks = chunk.getList("sections", Tag.TAG_COMPOUND).getCompound(section).getCompound("block_states");
        ListTag palette = blocks.getList("palette", Tag.TAG_COMPOUND);
        int[] cells = new int[4096];
        if (palette.size() > 1) new SimpleBitStorage(Math.max(4, Mth.ceillog2(palette.size())), 4096, blocks.getLongArray("data")).unpack(cells);
        palette.add(state);
        cells[cell] = palette.size() - 1;
        blocks.putLongArray("data", new SimpleBitStorage(Math.max(4, Mth.ceillog2(palette.size())), 4096, cells).getRaw());
    }

    @Test
    void theLandIsAirWithoutTheModAndBackWithIt() {
        CompoundTag was = chunk(), now = chunk();
        for (int visit = 0; visit < 3; visit++) {
            read(now, AWAY);
            assertEquals("minecraft:air", cell(now, 0, 77).getString("Name"));
            assertEquals("minecraft:air", cell(now, 1, 2).getString("Name"));
            assertEquals("minecraft:stone", cell(now, 1, 1).getString("Name"));
            assertEquals(1, now.getList("block_entities", Tag.TAG_COMPOUND).size());
            assertEquals(1, now.getList("block_ticks", Tag.TAG_COMPOUND).size());
            assertEquals(2, kept(now).getList("sections", Tag.TAG_COMPOUND).size());
            assertEquals(3, kept(now).getList("sections", Tag.TAG_COMPOUND).getCompound(1).getList("states", Tag.TAG_COMPOUND).size());
            assertTrue(now.contains("Heightmaps"));
            assertFalse(now.contains("shouldSave"), "what nobody changed is not saved");
            CompoundTag saved = new AbsentBlocks.Kept(kept(now)).save();
            now.getCompound("neoforge:attachments").put(AbsentBlocks.KEY, saved);
        }
        read(now, THERE);
        for (int s = 0; s < 2; s++) for (int cell = 0; cell < 4096; cell++) assertEquals(cell(was, s, cell), cell(now, s, cell), s + " " + cell);
        assertEquals(new java.util.HashSet<>(was.getList("block_entities", Tag.TAG_COMPOUND)), new java.util.HashSet<>(now.getList("block_entities", Tag.TAG_COMPOUND)));
        assertEquals(new java.util.HashSet<>(was.getList("block_ticks", Tag.TAG_COMPOUND)), new java.util.HashSet<>(now.getList("block_ticks", Tag.TAG_COMPOUND)));
        assertFalse(now.contains("neoforge:attachments"));
        assertFalse(now.contains("Heightmaps"), "the heights are those of the air");
        assertFalse(now.getBoolean("isLightOn"));
        assertFalse(now.getList("sections", Tag.TAG_COMPOUND).getCompound(0).contains("SkyLight"));
        assertTrue(now.getBoolean("shouldSave"));
    }

    @Test
    void whatWasBuiltThereStays() {
        CompoundTag now = chunk();
        read(now, AWAY);
        set(now, 1, 2, state("minecraft:dirt", null)); // over the machine with the gems
        var kept = new AbsentBlocks.Kept(kept(now));
        kept.take(3); // placed and broken again
        now.getCompound("neoforge:attachments").put(AbsentBlocks.KEY, kept.save());
        read(now, THERE);
        assertEquals("minecraft:dirt", cell(now, 1, 2).getString("Name"));
        assertEquals("minecraft:air", cell(now, 1, 3).getString("Name"));
        assertEquals(state("madeup:rock", "0"), cell(now, 1, 4));
        assertEquals(1, now.getList("block_entities", Tag.TAG_COMPOUND).size());
        assertEquals(1, now.getList("block_ticks", Tag.TAG_COMPOUND).size());
    }

    @Test
    void ofTwoModsOneComesBack() {
        CompoundTag now = chunk();
        read(now, AWAY);
        read(now, s -> !s.getString("Name").equals("madeup:rock"));
        assertEquals(state("madeup:machine", "12"), cell(now, 1, 3));
        assertEquals("minecraft:air", cell(now, 1, 4).getString("Name"));
        assertEquals(1, kept(now).getList("sections", Tag.TAG_COMPOUND).getCompound(1).getList("states", Tag.TAG_COMPOUND).size());
        assertFalse(now.contains("Heightmaps"));
        read(now, THERE);
        assertEquals(state("madeup:rock", "0"), cell(now, 1, 4));
        assertEquals(state("madeup:rock", "7"), cell(now, 0, 4095));
    }

    @Test
    void nothingLeftIsNotSaved() {
        CompoundTag now = new CompoundTag();
        ListTag sections = new ListTag();
        sections.add(section(0, state("minecraft:air", null), state("minecraft:stone", null)));
        set0(sections, state("madeup:lamp", null));
        now.put("sections", sections);
        read(now, AWAY);
        var kept = new AbsentBlocks.Kept(kept(now));
        kept.take(5);
        assertNull(kept.save());
    }

    private static void set0(ListTag sections, CompoundTag state) {
        CompoundTag holder = new CompoundTag();
        holder.put("sections", sections);
        set(holder, 0, 5, state);
    }

    /** What the layer registers for an old mod is known by its class, whatever its name and whether a list has it. */
    @Test
    void everyBlockOfTheLayersClassesIsAnOldMods() {
        assertTrue(AbsentBlocks.ofLayer(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.class));
        assertTrue(AbsentBlocks.ofLayer(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block.class));
        for (var block : java.util.List.of(net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.OAK_STAIRS)) assertFalse(AbsentBlocks.ofLayer(block.getClass()));
    }

    /** By the registry itself, and a chunk without such a block is the same object in the same form. */
    @Test
    void aWholeChunkIsNotTouched() {
        CompoundTag now = new CompoundTag();
        ListTag sections = new ListTag();
        sections.add(section(0, state("minecraft:air", null), state("minecraft:stone", null)));
        now.put("sections", sections);
        CompoundTag root = new CompoundTag();
        AbsentBlocks.onLevelRead(root);
        set(now, 0, 9, state("native:lamp", null)); // a NeoForge mod's: the game's own affair
        CompoundTag was = now.copy();
        assertNull(AbsentBlocks.putBack(now));
        AbsentBlocks.takeOut(now, null);
        assertEquals(was, now);

        CompoundTag names = new CompoundTag(), version = new CompoundTag(), kinds = new CompoundTag(), e = new CompoundTag();
        ListTag list = new ListTag();
        e.putString("K", "madeup:lamp");
        list.add(e);
        CompoundTag there = new CompoundTag();
        there.putString("K", "minecraft:stone");
        list.add(there);
        kinds.put("block", list);
        CompoundTag twins = new CompoundTag(), twin = new CompoundTag();
        ListTag forms = new ListTag();
        twin.putString("K", "madeup:ore_deepslate"); // the layer's own form of an ore: on a list of its own
        twin.putString("B", "madeup:ore");
        forms.add(twin);
        twins.put("block", forms);
        kinds.put("twins", twins);
        version.put("1.7.10", kinds);
        names.put("names", version);
        root.put("legacyconnector_names", names);
        AbsentBlocks.onLevelRead(root);
        AbsentBlocks.takeOut(now, null);
        assertEquals(was, now, "only the world is an old one");
        set(now, 0, 12, state("madeup:lamp", null));
        AbsentBlocks.takeOut(now, null);
        assertEquals("minecraft:air", cell(now, 0, 12).getString("Name"));
        assertEquals("native:lamp", cell(now, 0, 9).getString("Name"));
        assertFalse(kept(now).isEmpty());
        set(now, 0, 13, state("madeup:ore_deepslate", "4"));
        AbsentBlocks.takeOut(now, null);
        assertEquals("minecraft:air", cell(now, 0, 13).getString("Name"));
        assertEquals("madeup:ore_deepslate", kept(now).getList("sections", Tag.TAG_COMPOUND).getCompound(1).getList("states", Tag.TAG_COMPOUND).getCompound(0).getCompound("state").getString("Name"));

        // the next visit without the mod: its version's list is gone from the file
        CompoundTag next = new CompoundTag();
        AbsentBlocks.onLevelWrite(next);
        String saved = next.get(AbsentBlocks.WORLD).toString(); // blocks another test registered may be on it too
        assertTrue(saved.contains("\"madeup:lamp\"") && saved.contains("\"madeup:ore_deepslate\"") && !saved.contains("minecraft:"), saved);
        AbsentBlocks.onServerStopped();
        AbsentBlocks.onLevelRead(next);
        CompoundTag again = new CompoundTag();
        AbsentBlocks.onLevelWrite(again);
        assertEquals(next, again);
        AbsentBlocks.onServerStopped();
    }
}
