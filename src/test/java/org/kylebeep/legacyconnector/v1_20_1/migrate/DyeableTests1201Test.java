package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@link DyeableTests1201}: a mod that dyes the game's leather through 1.20.1's interface still can, and other armour still is none. */
class DyeableTests1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theGamesLeatherIsDyeable() {
        for (Item leather : java.util.List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, Items.LEATHER_HORSE_ARMOR)) {
            assertEquals(true, DyeableTests1201.isDyeable(leather));
            ItemStack stack = new ItemStack(leather);
            LegacyDyeableLeatherItem dyeable = DyeableTests1201.asDyeable(leather);
            assertEquals(10511680, dyeable.getColor(stack));
            dyeable.setColor(stack, 0x123456);
            assertEquals(0x123456, stack.get(DataComponents.DYED_COLOR).rgb());
        }
        // what says yes can be cast, what cannot be cast says no
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) if (DyeableTests1201.isDyeable(item)) assertEquals(true, DyeableTests1201.asDyeable(item) != null);
        assertEquals(false, DyeableTests1201.isDyeable(Items.IRON_HELMET));
        assertNull(DyeableTests1201.asDyeable(null));
        org.junit.jupiter.api.Assertions.assertThrows(ClassCastException.class, () -> DyeableTests1201.asDyeable(Items.IRON_HELMET));
    }
}
