package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyStackData;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/**
 * What an item keeps in Forge's item capabilities (a bag's contents) goes with every copy, save and conversion of its stack, as in Forge 1.12.2, where the
 * constructor, copy, writeToNBT and areItemStackTagsEqual of ItemStack did it. No mixin runs here: what the game's own copy, save and comparison
 * ask first ({@link LegacyStackData#keep}, {@link LegacyStackData#beforeComparing}) is called by the tests.
 */
class StackCaps1122Test {
    /** A bag that holds a number. */
    private static final class Bag extends Item {
        static int made;

        @Override
        public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
            made++;
            return new Held();
        }
    }

    private static final class Held implements ICapabilitySerializable<NBTTagInt> {
        static boolean broken;
        int number;

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return true;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return (T) this;
        }

        @Override
        public NBTTagInt serializeNBT() {
            return new NBTTagInt(number);
        }

        @Override
        public void deserializeNBT(NBTTagInt nbt) {
            if (broken) {
                number = 1; // read in part
                throw new IllegalStateException("a slot that is not there any more");
            }
            number = nbt.getInt();
        }
    }

    private static OpenItemRegistry items;
    private static Bag bag;
    private static Legacy1122Item modernBag;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        bag = new Bag();
        modernBag = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", "capability_bag"),
                new Legacy1122Item(bag, 0, new net.minecraft.world.item.Item.Properties()));
        variants().put(bag, java.util.Map.of(0, modernBag));
    }

    /** Which modern items stand for a mod's item, as its registration notes it. */
    @SuppressWarnings("unchecked")
    private static java.util.Map<Item, java.util.Map<Integer, net.minecraft.world.item.Item>> variants() throws Exception {
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        return (java.util.Map<Item, java.util.Map<Integer, net.minecraft.world.item.Item>>) field.get(null);
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
        if (bag != null) variants().remove(bag);
    }

    @BeforeEach
    void nothingMade() {
        Bag.made = 0;
    }

    private static Held held(ItemStack stack) {
        return (Held) (Object) stack.getCapability(null, null);
    }

    private static int number(net.minecraft.world.item.ItemStack modern) {
        return held(Stacks1122.fromModern(modern)).number;
    }

    private static NBTTagCompound saved(int number) {
        NBTTagCompound caps = new NBTTagCompound();
        caps.setInteger("Parent", number);
        return caps;
    }

    private static net.minecraft.world.item.ItemStack modern(int number) {
        var stack = new net.minecraft.world.item.ItemStack(modernBag);
        held(Stacks1122.fromModern(stack)).number = number;
        return stack;
    }

    /** What the game's copy does. */
    private static net.minecraft.world.item.ItemStack copy(net.minecraft.world.item.ItemStack stack) {
        LegacyStackData.keep(stack);
        return stack.copy();
    }

    private static boolean merge(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        LegacyStackData.beforeComparing(a, b);
        return net.minecraft.world.item.ItemStack.isSameItemSameComponents(a, b);
    }

    @Test
    void aCopyHasTheDataAndIsIndependent() {
        ItemStack stack = new ItemStack(bag);
        held(stack).number = 5;
        ItemStack copy = stack.copy();
        held(stack).number = 6;
        assertEquals(5, held(copy).number);
        held(copy).number = 7;
        assertEquals(6, held(stack).number);
    }

    @Test
    void aStackNobodyAskedKeepsWhatItWasMadeWith() {
        ItemStack stack = new ItemStack(bag, 3, 0, saved(8));
        assertEquals(8, stack.writeToNBT(new NBTTagCompound()).getCompoundTag("ForgeCaps").getInteger("Parent"));
        ItemStack split = stack.copy().splitStack(1);
        assertEquals(8, held(split.copy()).number);
        assertEquals(1, Bag.made, "only the last one was asked");
        assertEquals(8, number(Stacks1122.toModern(stack)));
    }

    @Test
    void savingAndLoading() {
        ItemStack stack = new ItemStack(bag);
        assertFalse(stack.writeToNBT(new NBTTagCompound()).hasKey("ForgeCaps"));
        held(stack).number = 9;
        NBTTagCompound tag = stack.writeToNBT(new NBTTagCompound());
        held(stack).number = 1;
        assertEquals(9, tag.getCompoundTag("ForgeCaps").getInteger("Parent"));
        ItemStack old = new ItemStack(bag);
        held(old).number = 2;
        tag.setString("id", "testmod:unknown"); // the item is told apart by the caller here: none is registered by name
        old.mcc$readFromNBT(tag, bag);
        assertEquals(9, held(old).number, "read into a stack that had other data");
    }

    @Test
    void readingIntoAViewChangesTheStackOfTheGame() {
        var modern = modern(3);
        ItemStack view = Stacks1122.view(modern);
        assertEquals(3, held(view).number);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte("Count", (byte) 1);
        tag.setTag("ForgeCaps", saved(12));
        view.mcc$readFromNBT(tag, bag);
        assertEquals(12, held(view).number);
        assertEquals(12, number(copy(modern)));
    }

    @Test
    void theGamesCopyAndTheWayBack() {
        var modern = modern(4);
        var copy = copy(modern);
        assertEquals(4, number(copy));
        held(Stacks1122.view(copy)).number = 5;
        assertEquals(4, number(modern), "two stacks");
        assertEquals(5, number(copy(copy)));
        // the data of a stack nobody asked passes through legacy code as it is
        var untouched = copy(copy);
        Bag.made = 0;
        var back = Stacks1122.toModern(Stacks1122.fromModern(untouched).copy());
        assertEquals(0, Bag.made);
        assertEquals(5, number(back));
    }

    @Test
    void theDataIsWrittenOnlyWhereItIsKept() {
        var modern = modern(4);
        LegacyStackData.keep(modern);
        assertEquals(4, modern.get(LegacyStackData.capsType()).getIntOr("Parent", 0));
        assertNull(LegacyStackData.withoutCaps(modern.getComponentsPatch()).getPatch(LegacyStackData.capsType()), "never sent");
        assertFalse(LegacyStackData.withoutCaps(modern).has(LegacyStackData.capsType()));
        assertTrue(modern.has(LegacyStackData.capsType()));
        var plain = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        LegacyStackData.keep(plain);
        assertTrue(plain.isComponentsPatchEmpty());
        LegacyStackData.keep(net.minecraft.world.item.ItemStack.EMPTY);
    }

    @Test
    void onlyStacksThatHoldTheSameMerge() {
        assertFalse(merge(modern(1), modern(2)));
        assertTrue(merge(modern(2), modern(2)));
        var never = new net.minecraft.world.item.ItemStack(modernBag);
        assertTrue(merge(modern(0), never), "a new one holds nothing, asked or not");
        assertFalse(merge(new net.minecraft.world.item.ItemStack(modernBag), modern(2)));

        ItemStack one = new ItemStack(bag, 1, 0, saved(1)), two = new ItemStack(bag, 1, 0, saved(2)), empty = new ItemStack(bag);
        assertFalse(ItemStack.areItemStackTagsEqual(one, two));
        assertTrue(ItemStack.areItemStackTagsEqual(one, one.copy()));
        assertFalse(ItemHandlerHelper.canItemStacksStack(one, empty));
        assertFalse(ItemHandlerHelper.canItemStacksStackRelaxed(two, one));
        assertTrue(ItemHandlerHelper.canItemStacksStack(new ItemStack(bag), empty));
    }

    @Test
    void anItemWithoutDataIsAskedOnce() {
        int[] asked = {0};
        Item plain = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                asked[0]++;
                return null;
            }
        };
        for (int i = 0; i < 5; i++) assertTrue(ItemStack.areItemStackTagsEqual(new ItemStack(plain), new ItemStack(plain)));
        assertTrue(asked[0] <= 2, "asked " + asked[0] + " times");
    }

    @Test
    void whatAProviderHoldsIsNoChangeOfTheSlotsStack() {
        var modern = modern(1);
        var before = copy(modern);
        held(Stacks1122.view(modern)).number = 2;
        LegacyStackData.keep(modern);
        assertTrue(LegacyStackData.sameButCaps(modern, before));
        modern.setCount(2);
        assertFalse(LegacyStackData.sameButCaps(modern, before));
        assertNotNull(modern.get(LegacyStackData.capsType()));
    }

    @Test
    void anotherItemStartsAnew() {
        ItemStack stack = new ItemStack(bag, 1, 0, saved(3));
        assertEquals(3, held(stack).number);
        stack.setItem(new Bag());
        assertEquals(0, held(stack).number);
    }

    /** Forge let the exception out and nothing was written over the saved contents; here the stack lives on and must not lose them. */
    @Test
    void whatAProviderCannotReadStays() {
        var full = modern(12);
        LegacyStackData.keep(full);
        var type = LegacyStackData.capsType();
        var before = full.get(type).copy();
        Held.broken = true;
        try {
            var loaded = full.copy(); // the game's own copy: no provider yet
            assertEquals(1, number(loaded), "asked, and failed");
            var again = copy(loaded);
            assertEquals(before, loaded.get(type));
            assertEquals(before, again.get(type));
            ItemStack old = Stacks1122.fromModern(loaded);
            assertEquals(12, old.writeToNBT(new NBTTagCompound()).getCompoundTag("ForgeCaps").getInteger("Parent"));
            assertEquals(12, old.copy().writeToNBT(new NBTTagCompound()).getCompoundTag("ForgeCaps").getInteger("Parent"));
            held(Stacks1122.fromModern(loaded)).number = 5; // something new was put in
            LegacyStackData.keep(loaded);
            assertEquals(5, loaded.get(type).getIntOr("Parent", 0));
        } finally {
            Held.broken = false;
        }
        assertEquals(12, number(full.copy()), "readable again in another version of the mod");
    }
}
