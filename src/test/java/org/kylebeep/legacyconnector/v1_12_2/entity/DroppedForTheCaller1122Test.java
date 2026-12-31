package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code entityDropItem} away from a server's world: the old method made the item all the same. */
class DroppedForTheCaller1122Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static ItemStack stack(int count) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(new net.minecraft.world.item.ItemStack(Items.DIAMOND, count));
    }

    @Test
    void theCallerGetsTheItemItMayPush() {
        EntityItem dropper = new EntityItem(null, 1, 2, 3, stack(1));
        EntityItem dropped = dropper.entityDropItem(stack(4), 0.5F);
        assertNotNull(dropped);
        assertEquals(2.5, legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posY(dropped), 1.0E-6);
        assertNull(dropper.entityDropItem(ItemStack.EMPTY, 0));
    }
}
