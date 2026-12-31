package legacyconnector.v1_7_10.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** Stacks of a 1.7.10 item the game has none for: mods record them, and divide by their size. */
class NoModernItem1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void theStackKeepsItsSize() {
        var bare = new Item();
        bare.mcc$vanilla = new org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo("minecraft:air", 0, net.minecraft.world.item.Items.AIR);
        ItemStack stack = new ItemStack(bare, 3);
        assertTrue(stack.mcc$modern().isEmpty());
        assertEquals(3, ItemStack.mcc$get$stackSize(stack));
        assertEquals(3, ItemStack.mcc$get$stackSize(stack.copy()));
        ItemStack one = stack.splitStack(1);
        assertEquals(1, ItemStack.mcc$get$stackSize(one));
        assertEquals(2, ItemStack.mcc$get$stackSize(stack));
        ItemStack.mcc$set$stackSize(stack, 0);
        ItemStack.mcc$set$stackSize(stack, 5);
        assertEquals(5, ItemStack.mcc$get$stackSize(stack));
    }
}
