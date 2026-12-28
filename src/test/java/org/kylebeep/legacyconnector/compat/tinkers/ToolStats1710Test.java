package org.kylebeep.legacyconnector.compat.tinkers;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The 1.12.2 Stats of a 1.7.10 tool: a view of InfiTool that never drifts from it. */
class ToolStats1710Test {
    private static CompoundTag tool() {
        CompoundTag infi = new CompoundTag();
        infi.putInt("Damage", 7);
        infi.putInt("TotalDurability", 325);
        infi.putInt("BaseDurability", 325);
        infi.putInt("BonusDurability", 0);
        infi.putFloat("ModDurability", 0.0F);
        infi.putInt("HarvestLevel", 2);
        infi.putInt("MiningSpeed", 633);
        infi.putInt("Attack", 5);
        infi.putInt("Modifiers", 3);
        infi.putBoolean("Broken", false);
        CompoundTag tag = new CompoundTag();
        tag.put("InfiTool", infi);
        return tag;
    }

    @Test
    void showingAndKeepingChangesNothing() {
        CompoundTag tag = tool();
        CompoundTag before = tag.getCompoundOrEmpty("InfiTool").copy();
        for (int i = 0; i < 3; i++) {
            ToolStats1710.show(tag);
            ToolStats1710.keep(tag);
        }
        assertEquals(before, tag.getCompoundOrEmpty("InfiTool"));
        assertEquals(325, tag.getCompoundOrEmpty("Stats").getIntOr("Durability", 0));
        assertEquals(6.33F, tag.getCompoundOrEmpty("Stats").getFloatOr("MiningSpeed", 0.0F), 1.0E-4F);
        assertEquals(10.0F, tag.getCompoundOrEmpty("Stats").getFloatOr("Attack", 0.0F));
    }

    @Test
    void whatATraitChangesReachesTheTool() {
        CompoundTag tag = tool();
        tag.getCompoundOrEmpty("InfiTool").putFloat("ModDurability", 1.0F);
        tag.getCompoundOrEmpty("InfiTool").putInt("TotalDurability", 650);
        ToolStats1710.show(tag);
        CompoundTag stats = tag.getCompoundOrEmpty("Stats");
        stats.putInt("Durability", 750);
        stats.putFloat("MiningSpeed", 8.5F);
        stats.putFloat("Attack", 14.0F);
        stats.putInt("FreeModifiers", 4);
        stats.putBoolean("Broken", true);
        ToolStats1710.keep(tag);
        CompoundTag infi = tag.getCompoundOrEmpty("InfiTool");
        assertEquals(750, infi.getIntOr("TotalDurability", 0));
        // the 1.7.10 modifiers' own formula gives the same total
        assertEquals(750, (int) ((infi.getIntOr("BaseDurability", 0) + infi.getIntOr("BonusDurability", 0)) * (1 + infi.getFloatOr("ModDurability", 0.0F))));
        assertEquals(850, infi.getIntOr("MiningSpeed", 0));
        assertEquals(7, infi.getIntOr("Attack", 0));
        assertEquals(4, infi.getIntOr("Modifiers", 0));
        assertTrue(infi.getBooleanOr("Broken", false));
        assertEquals(7, infi.getIntOr("Damage", 0));
    }

    @Test
    void whatTheToolChangesIsShown() {
        CompoundTag tag = tool();
        ToolStats1710.show(tag);
        tag.getCompoundOrEmpty("InfiTool").putBoolean("Broken", true);
        ToolStats1710.show(tag);
        assertTrue(tag.getCompoundOrEmpty("Stats").getBooleanOr("Broken", false));
        tag.getCompoundOrEmpty("InfiTool").putBoolean("Broken", false);
        ToolStats1710.show(tag);
        assertFalse(tag.getCompoundOrEmpty("Stats").contains("Broken"));
    }

    @Test
    void aTagWithoutToolDataIsLeftAlone() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("other", 1);
        CompoundTag before = tag.copy();
        ToolStats1710.keep(tag);
        assertEquals(before, tag);
    }

    @Test
    void encodedColoursBecomeStyles() {
        var text = Traits1122On1710.text("" + (char) 0xE7FF + (char) 0xE780 + (char) 0xE701 + "Magnetic");
        assertEquals("Magnetic", text.getString());
        assertEquals(0xFF8001, text.getSiblings().get(0).getStyle().getColor().getValue());
        assertEquals("plain", Traits1122On1710.text("plain").getString());
    }

    @Test
    void onlyWhatTheModifiersAddIsAdded() {
        CompoundTag stats = new CompoundTag(), was = new CompoundTag(), now = new CompoundTag();
        stats.putInt("Durability", 900); // with a 1.7.10 modifier in it
        stats.putInt("FreeModifiers", 2);
        stats.putFloat("Attack", 10.0F);
        was.putInt("Durability", 300);
        was.putInt("FreeModifiers", 3);
        now.putInt("Durability", 800);
        now.putInt("FreeModifiers", 3);
        now.putFloat("Attack", 1.5F);
        Modifiers1122On1710.add(stats, was, now, -1);
        assertEquals(1400, stats.getIntOr("Durability", 0));
        assertEquals(1, stats.getIntOr("FreeModifiers", 0));
        assertEquals(11.5F, stats.getFloatOr("Attack", 0.0F));
        assertFalse(stats.contains("MiningSpeed"));
    }
}
