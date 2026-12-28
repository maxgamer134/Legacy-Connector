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
        CompoundTag out = StructurePalette1122.complete(old, fixed, e -> e.getStringOr("Name", "").startsWith("forest:") ? block("forest:brick", "meta", "3") : null);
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
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(StructurePalette1122.fixed(old, 1343, t -> t), "palette", 10);
        assertEquals("unknown_name", palette.getCompoundOrEmpty(0).getStringOr("Name", ""));
        assertEquals("forest:brick", palette.getCompoundOrEmpty(1).getStringOr("Name", ""));
        assertEquals("minecraft:air", palette.getCompoundOrEmpty(2).getStringOr("Name", ""));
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
            for (int i = 0; i < 4; i++) assertEquals(i == 2, org.kylebeep.legacyconnector.core.OldNbt.list(t, "blocks", 10).getCompoundOrEmpty(i).contains("nbt"));
            return t;
        });
        assertEquals(kept, old);
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(out, "palette", 10), after = org.kylebeep.legacyconnector.core.OldNbt.list(out, "blocks", 10);
        assertEquals("minecraft:potted_red_tulip", palette.getCompoundOrEmpty(after.getCompoundOrEmpty(0).getIntOr("state", 0)).getStringOr("Name", ""));
        assertEquals("minecraft:flower_pot", palette.getCompoundOrEmpty(after.getCompoundOrEmpty(1).getIntOr("state", 0)).getStringOr("Name", ""));
        assertEquals(1, after.getCompoundOrEmpty(2).getIntOr("state", 0));
        assertEquals(block("minecraft:note_block", "note", "7").getCompoundOrEmpty("Properties").getStringOr("note", ""),
                palette.getCompoundOrEmpty(after.getCompoundOrEmpty(3).getIntOr("state", 0)).getCompoundOrEmpty("Properties").getStringOr("note", ""));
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
            for (int i = 0; i < 2; i++) org.kylebeep.legacyconnector.core.OldNbt.list(t, "palette", 10).getCompoundOrEmpty(i).putString("Name", "%%FILTER_ME%%");
            return t;
        });
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(out, "palette", 10), after = org.kylebeep.legacyconnector.core.OldNbt.list(out, "blocks", 10);
        String[] names = {"wither_skeleton_skull", "creeper_wall_head", "blue_bed", "red_wall_banner"};
        for (int i = 0; i < 4; i++) {
            assertEquals("minecraft:" + names[i], palette.getCompoundOrEmpty(after.getCompoundOrEmpty(i).getIntOr("state", 0)).getStringOr("Name", ""));
            assertEquals(ids[i], after.getCompoundOrEmpty(i).getCompoundOrEmpty("nbt").getStringOr("id", "").substring(10));
        }
        assertEquals("10", palette.getCompoundOrEmpty(after.getCompoundOrEmpty(0).getIntOr("state", 0)).getCompoundOrEmpty("Properties").getStringOr("rotation", ""));
        assertEquals("west", palette.getCompoundOrEmpty(after.getCompoundOrEmpty(1).getIntOr("state", 0)).getCompoundOrEmpty("Properties").getStringOr("facing", ""));
        for (int i = 0; i < 2; i++) assertEquals("minecraft:air", palette.getCompoundOrEmpty(i).getStringOr("Name", ""));
    }

    @Test
    void aModernTemplateIsLeftAlone() {
        CompoundTag tag = template(block("forest:brick", "variant", "mossy"));
        assertSame(tag, StructurePalette1122.complete(tag, tag, 3955));
        assertEquals(template(block("forest:brick", "variant", "mossy")), tag);
    }
}
