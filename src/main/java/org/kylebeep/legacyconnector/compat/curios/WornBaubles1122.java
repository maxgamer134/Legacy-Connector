package org.kylebeep.legacyconnector.compat.curios;

import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesContainer;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;

/**
 * Baubles' container of a player whose stacks lie in slots of the present game. The stacks it answers are the slots' own: what a mod changes on one
 * stays. Free of Curios' classes.
 */
final class WornBaubles1122 extends BaublesContainer {
    /** One slot of a wearer. */
    record Place(Object wearer, String key, Supplier<net.minecraft.world.item.ItemStack> read, Consumer<net.minecraft.world.item.ItemStack> write, WornTold told)
            implements LiveStacks1122.Slot {
        @Override
        public net.minecraft.world.item.ItemStack get() {
            return read.get();
        }

        /** Also called when a changed stack is written back as another object: that is still the same worn bauble. */
        @Override
        public void set(net.minecraft.world.item.ItemStack stack) {
            var before = read.get();
            write.accept(stack);
            told.replaced(wearer, key, before, read.get());
        }

        ItemStack view() {
            return LiveStacks1122.view(wearer, key, this);
        }

        void put(ItemStack stack) {
            LiveStacks1122.put(wearer, key, this, stack);
            told.settle(wearer, key, read.get());
        }
    }

    /** By Baubles' slot number; null for a slot the player does not have. */
    private final IntFunction<Place> places;

    WornBaubles1122(IntFunction<Place> places) {
        this.places = places;
        this.stacks = new Worn(stacks.size());
    }

    /** The slots are what the player has: another size only empties them, as it did in Baubles. */
    @Override
    public void setSize(int size) {
        stacks.clear();
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack, EntityLivingBase player) {
        return super.isItemValidForSlot(slot, stack, player) && places.apply(slot) != null;
    }

    private final class Worn extends NonNullList<ItemStack> {
        Worn(int size) {
            super(new java.util.AbstractList<ItemStack>() {
                @Override
                public ItemStack get(int slot) {
                    Place place = places.apply(slot);
                    return place == null ? ItemStack.EMPTY : place.view();
                }

                @Override
                public ItemStack set(int slot, ItemStack stack) {
                    ItemStack before = get(slot);
                    Place place = places.apply(slot);
                    if (place != null) place.put(stack);
                    return before;
                }

                @Override
                public int size() {
                    return size;
                }
            }, ItemStack.EMPTY);
        }
    }
}
