package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Items;

/**
 * {@code instanceof DyeableLeatherItem} and the cast to it, up to 1.20.1. The game's leather armour and leather horse armour were such items; in 1.21.1 they are
 * plain armour whose colour is a component, so a mod took them for undyeable and a cast threw. The loader asks here instead (CollapsedTypeTests1201). The
 * interface only works on the stack it is handed, so one view answers for all of them.
 */
public final class DyeableTests1201 {
    private static final LegacyDyeableLeatherItem VIEW = new LegacyDyeableLeatherItem() {};

    private DyeableTests1201() {}

    /** {@code o instanceof DyeableLeatherItem}. */
    public static boolean isDyeable(Object o) {
        return o instanceof LegacyDyeableLeatherItem || gamesLeather(o);
    }

    /** {@code (DyeableLeatherItem) o}. */
    public static LegacyDyeableLeatherItem asDyeable(Object o) {
        return gamesLeather(o) ? VIEW : (LegacyDyeableLeatherItem) o;
    }

    /** {@code o instanceof DyeableArmorItem}. */
    public static boolean isDyeableArmor(Object o) {
        return o instanceof LegacyDyeableArmorItem || gamesLeather(o) && o != Items.LEATHER_HORSE_ARMOR;
    }

    private static boolean gamesLeather(Object o) {
        if (!(o instanceof ArmorItem item)) return false;
        return item == Items.LEATHER_HELMET || item == Items.LEATHER_CHESTPLATE || item == Items.LEATHER_LEGGINGS || item == Items.LEATHER_BOOTS
                || item == Items.LEATHER_HORSE_ARMOR;
    }
}
