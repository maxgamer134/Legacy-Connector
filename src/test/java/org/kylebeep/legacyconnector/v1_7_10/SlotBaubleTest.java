package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.container.SlotBauble;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** The bauble slots mods put into containers of their own. */
class SlotBaubleTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void aSlotOfATypeTakesOneBaubleAndNothingElse() {
        var inventory = new InventoryBasic("baubles", false, 4);
        for (var slot : new SlotBauble[] {new SlotBauble(inventory, BaubleType.RING, 1, 8, 26), new SlotBauble(inventory, "ring", 1, 8, 26)}) {
            assertEquals(1, slot.getSlotStackLimit());
            assertFalse(slot.isItemValid(null));
            assertFalse(slot.isItemValid(new ItemStack(Items.stick)));
        }
    }

    static class Ring extends Item implements IBauble {
        int asked;

        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
        @Override public void onWornTick(ItemStack stack, EntityLivingBase player) {}
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) {}
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) {}
        @Override public boolean canEquip(ItemStack stack, EntityLivingBase player) { asked++; return true; }
        @Override public boolean canUnequip(ItemStack stack, EntityLivingBase player) { return true; }
    }

    @Test
    void theKindDecidesBeforeTheBaubleIsAsked() throws ReflectiveOperationException {
        var ring = new Ring();
        var stack = new ItemStack(ring);
        var inventory = new InventoryBasic("baubles", false, 4);
        assertTrue(new SlotBauble(inventory, BaubleType.RING, 1, 8, 26).isItemValid(stack));
        assertTrue(new SlotBauble(inventory, "ring", 1, 8, 26).isItemValid(stack));
        assertFalse(new SlotBauble(inventory, BaubleType.BELT, 3, 8, 26).isItemValid(stack));
        assertFalse(new SlotBauble(inventory, (String) null, 3, 8, 26).isItemValid(stack));
        assertEquals(0, ring.asked, "this inventory knows no player");

        var own = allocate(InventoryBaubles.class);
        var wearer = allocate(EntityPlayerMP.class);
        own.player = new java.lang.ref.WeakReference<>(wearer);
        assertFalse(new SlotBauble(own, BaubleType.BELT, 3, 8, 26).isItemValid(stack));
        assertEquals(0, ring.asked);
        assertTrue(new SlotBauble(own, BaubleType.RING, 1, 8, 26).isItemValid(stack));
        assertEquals(1, ring.asked);
        java.lang.ref.Reference.reachabilityFence(wearer);
    }

    /** Without its constructor, which wants a world or Curios. */
    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
    }
}
