package org.kylebeep.legacyconnector.compat.curios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.baubles.api.BaubleType;
import legacyconnector.v1_12_2.baubles.api.IBauble;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesContainer;
import legacyconnector.v1_12_2.baubles.api.inv.BaublesInventoryWrapper;
import legacyconnector.v1_12_2.baubles.common.container.SlotBauble;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;

/** Baubles' 1.12.2 slots, with sticks that a mod's handler made rings. */
class WornBaubles1122Test {
    private final net.minecraft.world.item.ItemStack[] slots = new net.minecraft.world.item.ItemStack[7];
    private final WornTold told = new WornTold();
    private final Object wearer = new Object();
    private final Rings rings = new Rings();
    private BaublesContainer baubles;

    /** Attaches a bauble to every stick. */
    public static final class Rings implements IBauble {
        final List<String> calls = new ArrayList<>();

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<ItemStack> event) {
            if (event.getObject().getItem() != Items.STICK) return;
            event.addCapability(new ResourceLocation("lctest", "ring"), new ICapabilityProvider() {
                @Override
                public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
                    return capability == BaublesCapabilities.CAPABILITY_ITEM_BAUBLE;
                }

                @Override
                @SuppressWarnings("unchecked")
                public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
                    return hasCapability(capability, facing) ? (T) Rings.this : null;
                }
            });
        }

        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) { calls.add("on"); }
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) { calls.add("off"); }
    }

    static class RingItem extends Item implements IBauble {
        @Override public BaubleType getBaubleType(ItemStack stack) { return BaubleType.RING; }
    }

    @BeforeAll
    static void boot(@TempDir Path dir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    @BeforeEach
    void slots() {
        java.util.Arrays.fill(slots, net.minecraft.world.item.ItemStack.EMPTY);
        MinecraftForge.EVENT_BUS.register(rings);
        baubles = new WornBaubles1122(i -> i == 6 ? null
                : new WornBaubles1122.Place(wearer, "bauble:" + i, () -> slots[i], stack -> slots[i] = stack, told));
    }

    @AfterEach
    void forget() {
        MinecraftForge.EVENT_BUS.unregister(rings);
        for (int i = 0; i < 7; i++) LiveStacks1122.forget(wearer, "bauble:" + i);
    }

    @Test
    void everyIBaubleItemHasTheCapability() {
        var item = new RingItem();
        var stack = new ItemStack(item);
        assertTrue(stack.hasCapability(BaublesCapabilities.CAPABILITY_ITEM_BAUBLE, null));
        assertSame(item, stack.getCapability(BaublesCapabilities.CAPABILITY_ITEM_BAUBLE, null));
        assertFalse(new ItemStack(Items.BONE).hasCapability(BaublesCapabilities.CAPABILITY_ITEM_BAUBLE, null));
        assertSame(rings, new ItemStack(Items.STICK).getCapability(BaublesCapabilities.CAPABILITY_ITEM_BAUBLE, null));
    }

    @Test
    void aStackOfAnotherKindStaysOut() {
        baubles.setStackInSlot(0, new ItemStack(Items.STICK));
        assertTrue(slots[0].isEmpty(), "a ring in the amulet slot");
        assertFalse(baubles.isChanged(0));
        baubles.setStackInSlot(1, new ItemStack(Items.BONE));
        assertTrue(slots[1].isEmpty());
        baubles.setStackInSlot(1, new ItemStack(Items.STICK));
        assertTrue(slots[1].is(net.minecraft.world.item.Items.STICK));
        assertTrue(baubles.isChanged(1));
        baubles.setStackInSlot(1, ItemStack.EMPTY);
        assertTrue(slots[1].isEmpty());
        var left = baubles.insertItem(3, new ItemStack(Items.STICK), false);
        assertEquals(1, left.getCount());
        assertTrue(baubles.insertItem(2, left, false).isEmpty());
        assertTrue(slots[2].is(net.minecraft.world.item.Items.STICK));
    }

    @Test
    void whatChangesOnAWornStackStays() {
        slots[1] = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        var worn = baubles.getStackInSlot(1);
        assertSame(worn, baubles.getStackInSlot(1));
        worn.setStackDisplayName("Ring of tests");
        assertSame(worn, baubles.getStackInSlot(1));
        assertEquals("Ring of tests", slots[1].getHoverName().getString());
    }

    @Test
    void codeThatWritesASlotIsNotFollowedByCuriosCalls() {
        baubles.setStackInSlot(1, new ItemStack(Items.STICK));
        assertFalse(told.putOn(wearer, "bauble:1", slots[1]));
        var copy = slots[1].copy();
        baubles.extractItem(1, 1, false);
        assertTrue(slots[1].isEmpty());
        assertNull(told.takenOff(wearer, "bauble:1", slots[1], copy));
        assertEquals(List.of(), rings.calls);
    }

    @Test
    void aSlotOfAScreenCallsTheBaubleUnlessEventsAreBlocked() {
        var slot = new SlotBauble(null, baubles, 1, 0, 0);
        slot.putStack(new ItemStack(Items.STICK));
        assertEquals(List.of("on"), rings.calls);
        var taken = slot.decrStackSize(1);
        slot.onTake(null, taken);
        assertEquals(List.of("on", "off"), rings.calls);

        baubles.setEventBlock(true);
        slot.putStack(new ItemStack(Items.STICK));
        slot.putStack(ItemStack.EMPTY);
        assertEquals(List.of("on", "off"), rings.calls);
    }

    @Test
    void theContainerIsSavedAndRead() {
        baubles.setStackInSlot(2, new ItemStack(Items.STICK));
        var nbt = baubles.serializeNBT();
        var plain = new BaublesContainer();
        plain.deserializeNBT(nbt);
        assertSame(Items.STICK, plain.getStackInSlot(2).getItem());
        baubles.setStackInSlot(1, new ItemStack(Items.STICK));
        baubles.deserializeNBT(nbt);
        assertTrue(slots[1].isEmpty());
        assertTrue(slots[2].is(net.minecraft.world.item.Items.STICK));
    }

    @Test
    void theInventoryFormWorksOnTheGivenHandler() {
        var inventory = new BaublesInventoryWrapper(baubles);
        assertEquals("BaublesInventory", inventory.getName());
        assertNotNull(inventory.getDisplayName());
        assertEquals(7, inventory.getSizeInventory());
        inventory.setInventorySlotContents(1, new ItemStack(Items.STICK));
        assertTrue(slots[1].is(net.minecraft.world.item.Items.STICK));
        assertSame(Items.STICK, inventory.removeStackFromSlot(1).getItem());
        assertTrue(slots[1].isEmpty());
    }
}
