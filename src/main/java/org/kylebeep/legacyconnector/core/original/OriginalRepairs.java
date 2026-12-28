package org.kylebeep.legacyconnector.core.original;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * What the game's own upgrade loses of an original world's vanilla content, put right before it runs: the plant in a flower pot, which 1.7.10 saved as
 * a number where the upgrade reads a name, and the text of a sign of 1.8 to 1.12.2 with a line saved as {@code null}, which the present game drops
 * whole.
 */
final class OriginalRepairs {
    private OriginalRepairs() {}

    /** Repairs everything below {@code tag}, in place; returns how many things were changed. */
    static int apply(Tag tag, OriginalIds ids) {
        int changed = 0;
        if (tag instanceof ListTag list) {
            for (Tag entry : list) changed += apply(entry, ids);
        } else if (tag instanceof CompoundTag c) {
            String id = c.getStringOr("id", "");
            if (id.equals("FlowerPot") || id.equals("minecraft:flower_pot")) changed += plant(c, ids);
            // 1.7.10 saved the lines as they were typed, and the upgrade handles those
            if (!ids.numbered()) {
                if (id.equals("Sign") || id.equals("minecraft:sign")) changed += lines(c);
                // a sign carried as an item, with its text
                CompoundTag carried = c.getCompoundOrEmpty("BlockEntityTag");
                if (carried.contains("Text1")) changed += lines(carried);
            }
            for (String key : c.keySet()) changed += apply(c.get(key), ids);
        }
        return changed;
    }

    private static int plant(CompoundTag pot, OriginalIds ids) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(pot, "Item", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return 0;
        int number = pot.getIntOr("Item", 0);
        String name = ids.items().getOrDefault(number, ids.blocks().get(number));
        if (name == null || !name.startsWith("minecraft:")) return 0;
        pot.putString("Item", name);
        return 1;
    }

    private static int lines(CompoundTag sign) {
        int changed = 0;
        for (int i = 1; i <= 4; i++) {
            String line = sign.getStringOr("Text" + i, "");
            if (line.isEmpty() || line.equals("null")) {
                sign.putString("Text" + i, "\"\"");
                changed++;
            }
        }
        return changed;
    }
}
