package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 1.12.2's ItemStack.isItemStackDamageable says no for an empty stack before it asks the item: a used up stack keeps its damage value. */
class ItemStackEmptyDamageTest {
    @org.junit.jupiter.api.BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void anEmptyStackIsNotDamaged() {
        Item item = new Item();
        item.setMaxDamage(10);
        ItemStack stack = new ItemStack(item, 1, 3);
        assertTrue(stack.isItemStackDamageable());
        stack.setCount(0);
        assertFalse(stack.isItemStackDamageable());
        stack.damageItem(1, null);
        assertEquals(3, stack.mcc$rawDamage());
    }
}
