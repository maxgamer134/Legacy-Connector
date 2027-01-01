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

    private static net.minecraft.world.item.ItemStack shovel(int count, int damage) {
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WOODEN_SHOVEL, count);
        stack.setDamageValue(damage);
        return stack;
    }

    /** 1.12.2 broke a tool past its maximum. The modern stack of one of the game's tools stops at the maximum, so such a tool in a machine lasted for ever. */
    @Test
    void aToolOfTheGameBreaksInItsSlot() {
        var modern = shovel(1, 58);
        var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(modern);
        view.damageItem(1, null);
        assertEquals(1, modern.getCount(), "the last use at the maximum");
        assertEquals(59, modern.getDamageValue());
        view.damageItem(1, null);
        assertTrue(modern.isEmpty());
        assertTrue(view.isEmpty());
        for (int hit : new int[] {2, 1000, Integer.MAX_VALUE}) {
            var other = shovel(1, 58);
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(other).damageItem(hit, null);
            assertTrue(other.isEmpty(), "hit for " + hit);
        }
    }

    @Test
    void theAnswerIsTrueOnlyPastTheMaximum() {
        var modern = shovel(1, 0);
        var view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(modern);
        var random = new java.util.Random(1);
        assertFalse(view.attemptDamageItem(59, random, null));
        assertTrue(view.attemptDamageItem(1, random, null));
        view.setItemDamage(0); // repaired: what was past is forgotten
        assertFalse(view.attemptDamageItem(59, random, null));
        assertFalse(view.attemptDamageItem(0, random, null), "no wear, at the maximum");
    }

    /** Without a modern stack behind it the number itself is past the maximum, as before. */
    @Test
    void aStackOfItsOwnBreaksAsBefore() {
        var stack = new ItemStack(Item.getByNameOrId("minecraft:wooden_shovel"), 1, 59);
        stack.damageItem(1, null);
        assertTrue(stack.isEmpty());
    }
}
