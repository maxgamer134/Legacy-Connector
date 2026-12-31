package org.kylebeep.legacyconnector.client;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;

/** What the game asks of its own bow only, although the old games asked it of every {@code ItemBow}. */
public final class ModBows {
    private ModBows() {}

    /** Whether the stack counts as the game's bow in the question which hands to draw: while a bow is drawn, the other hand is not shown. */
    public static boolean countsAs(ItemStack stack, Item asked) {
        return asked == Items.BOW && isOldBow(stack.getItem());
    }

    static boolean isOldBow(Item item) {
        return is1122(item) || is1710(item);
    }

    static boolean is1122(Item item) {
        return old(item) instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemBow;
    }

    static boolean is1710(Item item) {
        return old(item) instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBow;
    }

    /** The Minecraft version the item's mod was made for, "" when its jar does not say. */
    static String source(Item item) {
        Object old = old(item);
        return old == null ? "" : org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(old.getClass());
    }

    private static Object old(Item item) {
        return item instanceof Legacy1122Item i ? i.legacy() : item instanceof Legacy1122BlockItem b ? b.legacy() : item instanceof LegacyItemHolder h ? h.legacyItem() : null;
    }
}
