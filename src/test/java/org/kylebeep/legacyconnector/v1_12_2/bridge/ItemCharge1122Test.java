package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a 1.12.2 item keeps in its stack's tag (a charge, a tank) reaches the stack in the game when a modern machine fills or drains it. */
class ItemCharge1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static int energy(net.minecraft.world.item.ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getIntOr("Energy", 0);
    }

    @Test
    void anRfItemKeepsWhatAChargerGivesIt() {
        var stack = new net.minecraft.world.item.ItemStack(Items.STICK);
        var storage = new EnergyBridge1122.ItemStorage(new legacyconnector.v1_12_2.cofh.redstoneflux.impl.ItemEnergyContainer(1000, 100, 100), stack);
        assertEquals(100, storage.receiveEnergy(500, true));
        assertEquals(0, energy(stack));
        assertEquals(100, storage.receiveEnergy(500, false));
        assertEquals(100, energy(stack));
        assertEquals(40, storage.extractEnergy(40, false));
        assertEquals(60, energy(stack));
        assertEquals(60, storage.getEnergyStored());
    }

    /** A provider that writes the tag of the stack it was made for, as most energy items of 1.12.2 do. */
    private static final class Charged extends Item {
        @Override
        public ICapabilityProvider initCapabilities(ItemStack made, NBTTagCompound nbt) {
            return new ICapabilityProvider() {
                @Override
                public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
                    return true;
                }

                @Override
                @SuppressWarnings("unchecked")
                public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
                    return (T) (Runnable) () -> {
                        if (!made.hasTagCompound()) made.setTagCompound(new NBTTagCompound());
                        made.getTagCompound().setInteger("Energy", made.getTagCompound().getInteger("Energy") + 7);
                    };
                }
            };
        }
    }

    @Test
    void aProviderMadeForACopyWritesTheLiveStack() {
        var modern = new net.minecraft.world.item.ItemStack(Items.STICK);
        Item item = new Charged();
        var copy = new ItemStack(item);
        copy.mcc$capKey(modern);
        copy.getCapability(null, null); // a tooltip or a query looked first
        var live = new ItemStack(item);
        live.mcc$bind(modern);
        ((Runnable) (Object) live.getCapability(null, null)).run();
        Stacks1122.flushViews();
        assertEquals(7, energy(modern));
        // a later look answers with the live one
        var again = new ItemStack(item);
        again.mcc$capKey(modern);
        ((Runnable) (Object) again.getCapability(null, null)).run();
        Stacks1122.flushViews();
        assertEquals(14, energy(modern));
    }

    private static net.minecraft.world.item.ItemStack charged(int energy) {
        var stack = new net.minecraft.world.item.ItemStack(Items.STICK);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Energy", energy);
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return stack;
    }

    private static ItemStack bound(Item item, net.minecraft.world.item.ItemStack modern) {
        var view = new ItemStack(item);
        view.mcc$rebind(modern);
        return view;
    }

    private static void charge(ItemStack stack) {
        ((Runnable) (Object) stack.getCapability(null, null)).run();
    }

    @Test
    void aViewWritesItsChangesBeforeItFollowsAnotherStack() {
        Item item = new Charged();
        var a = charged(100);
        var viewA = bound(item, a);
        charge(viewA);
        assertEquals(100, energy(a), "nothing was flushed yet");
        var b = charged(20);
        ItemStack.mcc$moveCaps(a, b);
        var viewB = bound(item, b);
        viewB.getCapability(null, null); // the shared provider's stack moves to b
        assertEquals(107, energy(a));
        assertEquals(20, energy(b));
        assertEquals(20, viewB.getTagCompound().getInteger("Energy"));
        Stacks1122.flushViews();
        assertEquals(107, energy(a));
        assertEquals(20, energy(b));
    }

    @Test
    void twoStacksWithOneProviderKeepTheirOwnCharge() {
        for (boolean moved : new boolean[] {true, false}) {
            Item item = new Charged();
            var a = charged(100);
            var b = charged(20);
            var viewA = bound(item, a);
            viewA.getCapability(null, null);
            if (moved) ItemStack.mcc$moveCaps(a, b);
            else viewA.mcc$shareCaps(b);
            for (int i = 1; i <= 3; i++) {
                charge(bound(item, b));
                charge(bound(item, a));
                if (i == 2) Stacks1122.flushViews();
            }
            Stacks1122.flushViews();
            assertEquals(121, energy(a));
            assertEquals(41, energy(b));
        }
    }

    @Test
    void aStackAndItsProviderSeeEachOthersChanges() {
        Item item = new Charged();
        var modern = charged(10);
        charge(bound(item, modern));
        var view = bound(item, modern);
        view.getCapability(null, null);
        view.getTagCompound().setInteger("Energy", 50);
        charge(view);
        assertEquals(57, view.getTagCompound().getInteger("Energy"));
        Stacks1122.flushViews();
        assertEquals(57, energy(modern));
    }

    @Test
    void aProviderFollowsTheStackThatReplacesItsOwn() {
        var first = new net.minecraft.world.item.ItemStack(Items.STICK);
        Item item = new Charged();
        var held = new ItemStack(item);
        held.mcc$bind(first);
        ((Runnable) (Object) held.getCapability(null, null)).run();
        Stacks1122.flushViews();
        assertEquals(7, energy(first));
        // legacy code changed the held item: the slot gets a new stack
        var second = new net.minecraft.world.item.ItemStack(Items.STICK);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Energy", 50);
        second.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        ItemStack.mcc$moveCaps(first, second);
        var query = new ItemStack(item);
        query.mcc$capKey(second);
        ((Runnable) (Object) query.getCapability(null, null)).run();
        Stacks1122.flushViews();
        assertEquals(57, energy(second));
        assertEquals(7, energy(first));
    }
}
