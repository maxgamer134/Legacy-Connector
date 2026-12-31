package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** A mod's blocks in a 1.12.2 template get the state their modern block has; what the game's fixer did to vanilla blocks stays. */
class StructurePalette1122Test {
    private static CompoundTag block(String name, String property, String value) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", name);
        CompoundTag properties = new CompoundTag();
        properties.putString(property, value);
        entry.put("Properties", properties);
        return entry;
    }

    private static CompoundTag template(CompoundTag... palette) {
        ListTag list = new ListTag();
        for (CompoundTag entry : palette) list.add(entry);
        CompoundTag tag = new CompoundTag();
        tag.put("palette", list);
        return tag;
    }

    @Test
    void onlyTheModsBlocksChange() {
        CompoundTag old = template(block("minecraft:stone", "variant", "granite"), block("forest:brick", "variant", "mossy"), block("other:thing", "a", "b"));
        CompoundTag fixed = template(block("minecraft:granite", "x", "y"), block("forest:brick", "variant", "mossy"), block("other:thing", "a", "b"));
        CompoundTag out = StructurePalette1122.complete(old, fixed, e -> e.getString("Name").startsWith("forest:") ? block("forest:brick", "meta", "3") : null);
        assertEquals(template(block("minecraft:granite", "x", "y"), block("forest:brick", "meta", "3"), block("other:thing", "a", "b")), out);
    }

    private static CompoundTag placed(int state, CompoundTag tile) {
        CompoundTag block = new CompoundTag();
        block.putInt("state", state);
        if (tile != null) block.put("nbt", tile);
        return block;
    }

    private static CompoundTag tile(String id, String item, int data) {
        CompoundTag tile = new CompoundTag();
        tile.putString("id", id);
        tile.putString("Item", item);
        tile.putInt("Data", data);
        return tile;
    }

    @Test
    void aNameTheReaderOfTodayRefusesDoesNotStopTheBuilding() {
        CompoundTag old = template(block("UNKNOWN_NAME", "a", "b"), block("Forest:Brick", "a", "b"), block("not a name", "a", "b"));
        ListTag blocks = new ListTag();
        blocks.add(placed(0, null));
        old.put("blocks", blocks);
        ListTag palette = StructurePalette1122.fixed(old, 1343, t -> t).getList("palette", 10);
        assertEquals("unknown_name", palette.getCompound(0).getString("Name"));
        assertEquals("forest:brick", palette.getCompound(1).getString("Name"));
        assertEquals("minecraft:air", palette.getCompound(2).getString("Name"));
    }

    @Test
    void potsAndNoteBlocksBecomeStatesBeforeTheFixerSeesTheirTiles() {
        CompoundTag old = template(block("minecraft:flower_pot", "contents", "rose"), block("minecraft:chest", "facing", "north"));
        ListTag blocks = new ListTag();
        blocks.add(placed(0, tile("minecraft:flower_pot", "minecraft:red_flower", 4)));
        blocks.add(placed(0, tile("minecraft:flower_pot", "minecraft:air", 0)));
        blocks.add(placed(1, tile("minecraft:chest", "", 0)));
        CompoundTag note = new CompoundTag();
        note.putString("id", "minecraft:noteblock");
        note.putByte("note", (byte) 7);
        blocks.add(placed(1, note));
        old.put("blocks", blocks);
        CompoundTag kept = old.copy();
        CompoundTag out = StructurePalette1122.fixed(old, 1343, t -> {
            for (int i = 0; i < 4; i++) assertEquals(i == 2, t.getList("blocks", 10).getCompound(i).contains("nbt"));
            return t;
        });
        assertEquals(kept, old);
        ListTag palette = out.getList("palette", 10), after = out.getList("blocks", 10);
        assertEquals("minecraft:potted_red_tulip", palette.getCompound(after.getCompound(0).getInt("state")).getString("Name"));
        assertEquals("minecraft:flower_pot", palette.getCompound(after.getCompound(1).getInt("state")).getString("Name"));
        assertEquals(1, after.getCompound(2).getInt("state"));
        assertEquals(block("minecraft:note_block", "note", "7").getCompound("Properties").getString("note"),
                palette.getCompound(after.getCompound(3).getInt("state")).getCompound("Properties").getString("note"));
    }

    @Test
    void skullsBedsAndBannersAreNamedByTheirTiles() {
        CompoundTag old = template(block("minecraft:skull", "facing", "up"), block("minecraft:skull", "facing", "west"), block("minecraft:bed", "part", "head"),
                block("minecraft:wall_banner", "facing", "east"));
        ListTag blocks = new ListTag();
        String[] ids = {"skull", "skull", "bed", "banner"}, fields = {"SkullType", "SkullType", "color", "Base"};
        int[] values = {1, 4, 11, 1};
        for (int i = 0; i < 4; i++) {
            CompoundTag tile = new CompoundTag();
            tile.putString("id", "minecraft:" + ids[i]);
            tile.putInt(fields[i], values[i]);
            tile.putByte("Rot", (byte) 10);
            blocks.add(placed(i, tile));
        }
        old.put("blocks", blocks);
        CompoundTag out = StructurePalette1122.fixed(old, 1343, t -> {
            for (int i = 0; i < 2; i++) t.getList("palette", 10).getCompound(i).putString("Name", "%%FILTER_ME%%");
            return t;
        });
        ListTag palette = out.getList("palette", 10), after = out.getList("blocks", 10);
        String[] names = {"wither_skeleton_skull", "creeper_wall_head", "blue_bed", "red_wall_banner"};
        for (int i = 0; i < 4; i++) {
            assertEquals("minecraft:" + names[i], palette.getCompound(after.getCompound(i).getInt("state")).getString("Name"));
            assertEquals(ids[i], after.getCompound(i).getCompound("nbt").getString("id").substring(10));
        }
        assertEquals("10", palette.getCompound(after.getCompound(0).getInt("state")).getCompound("Properties").getString("rotation"));
        assertEquals("west", palette.getCompound(after.getCompound(1).getInt("state")).getCompound("Properties").getString("facing"));
        for (int i = 0; i < 2; i++) assertEquals("minecraft:air", palette.getCompound(i).getString("Name"));
    }

    @Test
    void aModernTemplateIsLeftAlone() {
        CompoundTag tag = template(block("forest:brick", "variant", "mossy"));
        assertSame(tag, StructurePalette1122.complete(tag, tag, 3955));
        assertEquals(template(block("forest:brick", "variant", "mossy")), tag);
    }

    private static String told(CompoundTag entry, String tile) throws Exception {
        var state = StructurePalette1122.told(entry, tile == null ? null : net.minecraft.nbt.TagParser.parseTag(tile));
        return state == null ? null : net.minecraft.world.level.block.state.BlockState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow().toString();
    }

    /** A mod that places its template itself gets the same blocks. */
    @Test
    void oneBlockIsNamedByItsTile() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        String head = told(block("minecraft:skull", "facing", "up"), "{id:\"minecraft:skull\",SkullType:2b,Rot:9b}");
        assertEquals(true, head.contains("minecraft:zombie_head") && head.contains("rotation:\"9\""), head);
        assertEquals(true, told(block("minecraft:skull", "facing", "up"), null).contains("minecraft:skeleton_skull"));
        assertEquals(true, told(block("minecraft:skull", "facing", "west"), "{SkullType:1b}").contains("minecraft:wither_skeleton_wall_skull"));
        CompoundTag bed = block("minecraft:bed", "facing", "east");
        bed.getCompound("Properties").putString("part", "head");
        bed.getCompound("Properties").putString("occupied", "false");
        String blue = told(bed, "{id:\"minecraft:bed\",color:11}");
        assertEquals(true, blue.contains("minecraft:blue_bed") && blue.contains("part:\"head\"") && blue.contains("facing:\"east\""), blue);
        assertEquals(null, told(bed, "{id:\"minecraft:bed\"}"), "no colour: it stays red");
        CompoundTag pot = block("flower_pot", "contents", "empty");
        assertEquals(true, told(pot, "{id:\"minecraft:flower_pot\",Item:\"minecraft:tallgrass\",Data:2}").contains("minecraft:potted_fern"));
        assertEquals(true, told(pot, "{id:\"minecraft:flower_pot\",Item:\"minecraft:air\",Data:0}").contains("\"minecraft:flower_pot\""));
        assertEquals(null, told(block("forest:pot", "a", "b"), "{id:\"minecraft:flower_pot\",Item:\"minecraft:cactus\",Data:0}"), "a mod's own pot");
        assertEquals(null, told(block("minecraft:chest", "facing", "north"), "{id:\"minecraft:chest\"}"));
    }
}
