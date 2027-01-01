package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LiveStacks1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void anotherSlotKeySeesPendingTagChangesAndKeepsStackIdentity() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK, 4));
        try {
            var held = LiveStacks1122.view(owner, "hand", slot);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Mode", 1);
            held.setTagCompound(tag);

            var inventory = LiveStacks1122.view(owner, "inventory", slot);
            assertSame(held, inventory);
            assertEquals(1, inventory.getTagCompound().getInteger("Mode"));
            assertEquals(1, slot.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Mode"));

            inventory.getTagCompound().setInteger("Mode", 2);
            assertSame(inventory, LiveStacks1122.view(owner, "hand", slot));
            assertEquals(2, slot.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Mode"));
        } finally {
            LiveStacks1122.forget(owner, "hand");
            LiveStacks1122.forget(owner, "inventory");
        }
    }

    /** A mod takes one of five while the game adds four to the same slot: eight, for both. */
    @Test
    void whatTheGameAddedMeanwhileIsSeenToo() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK, 5));
        try {
            LiveStacks1122.view(owner, "hand", slot).shrink(1);
            slot.stack.grow(4);
            assertEquals(8, LiveStacks1122.view(owner, "hand", slot).getCount());
            assertEquals(8, slot.stack.getCount());
            LiveStacks1122.view(owner, "hand", slot).shrink(2);
            assertEquals(6, LiveStacks1122.view(owner, "hand", slot).getCount());
            assertEquals(6, slot.stack.getCount());
        } finally {
            LiveStacks1122.forget(owner, "hand");
        }
    }

    /** 1.12.2 had no upper limit for a stack that grows in place: a hand with 64 that takes 3 more holds 67. */
    @Test
    void aStackGrownAboveAFullOneLosesNothing() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK, 64));
        try {
            LiveStacks1122.view(owner, "hand", slot).grow(3);
            assertEquals(67, LiveStacks1122.view(owner, "hand", slot).getCount());
            assertEquals(67, slot.stack.getCount());
        } finally {
            LiveStacks1122.forget(owner, "hand");
        }
    }

    /** A mod takes the held stack, then calls the game's part of its item's method, which wears the hoe or counts the block down. */
    @Test
    void theStackAModTookIsTheOneTheGamesPartChanges() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.IRON_HOE));
        Slot blocks = new Slot(new ItemStack(Items.STICK, 4));
        try {
            var mods = LiveStacks1122.view(owner, "hand", slot);
            var games = LiveStacks1122.live(owner, LiveStacks1122.view(owner, "hand", slot));
            assertSame(mods, games);
            slot.stack.setDamageValue(3); // the game's own wear, on the modern stack
            assertEquals(3, mods.getItemDamage());

            var taken = LiveStacks1122.view(owner, "off", blocks);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Mode", 1);
            taken.setTagCompound(tag); // changed before the call: written, not lost
            LiveStacks1122.live(owner, taken).shrink(1);
            assertEquals(3, taken.getCount());
            assertEquals(3, blocks.stack.getCount());
            assertEquals(1, blocks.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Mode"));
        } finally {
            LiveStacks1122.forget(owner, "hand");
            LiveStacks1122.forget(owner, "off");
        }
    }

    /**
     * A block takes the held stack in ({@code player.getHeldItem(hand).shrink(n)}) and the player swaps hands in the same tick, before anything was
     * written back: what the block took is not in the other hand.
     */
    @Test
    void whatWasTakenFromAStackIsGoneBeforeTheGameMovesIt() {
        Object owner = new Object();
        Slot main = new Slot(new ItemStack(Items.STICK, 5)), off = new Slot(ItemStack.EMPTY);
        try {
            var held = LiveStacks1122.view(owner, "hand", main);
            held.setCount(held.getCount() - 5);
            assertEquals(0, main.stack.getCount());
            off.stack = main.stack; // the game's own swap
            main.stack = ItemStack.EMPTY;
            ticks(1);
            assertTrue(off.stack.isEmpty());

            main.stack = new ItemStack(Items.STICK, 5);
            LiveStacks1122.view(owner, "hand", main).shrink(2);
            off.stack = main.stack;
            main.stack = new ItemStack(Items.STICK, 7);
            ticks(1);
            assertEquals(3, off.stack.getCount());
            assertEquals(7, main.stack.getCount());
        } finally {
            LiveStacks1122.forget(owner, "hand");
        }
    }

    /** A stack a mod puts into a slot is the slot's stack at once, as in 1.12.2. */
    @Test
    void aNewStackPutIntoASlotIsTheSlotsAtOnce() {
        Object owner = new Object();
        Slot slot = new Slot(ItemStack.EMPTY);
        try {
            var mine = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(
                    legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:stick"), 9);
            LiveStacks1122.put(owner, "hand", slot, mine);
            assertSame(mine, LiveStacks1122.view(owner, "hand", slot));
            mine.shrink(4);
            assertEquals(5, slot.stack.getCount());
            slot.stack.shrink(1);
            assertEquals(4, mine.getCount());
        } finally {
            LiveStacks1122.forget(owner, "hand");
        }
    }

    @Test
    void aNewStackShowsTheWearOfTheSlotItWasPutInto() {
        Object owner = new Object();
        Slot slot = new Slot(ItemStack.EMPTY);
        try {
            var tool = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new ItemStack(Items.IRON_HOE));
            LiveStacks1122.put(owner, "hand", slot, tool);
            slot.stack.setDamageValue(3); // the game's own wear, before anybody reads the slot
            assertEquals(3, tool.getItemDamage());
            assertSame(tool, LiveStacks1122.view(owner, "hand", slot));
        } finally {
            LiveStacks1122.forget(owner, "hand");
        }
    }

    @Test
    void anotherSlotKeySeesAStackConsumedBeforeTheRead() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK));
        try {
            var held = LiveStacks1122.view(owner, "hand", slot);
            held.setCount(0);

            assertTrue(LiveStacks1122.view(owner, "inventory", slot).isEmpty());
            assertTrue(slot.stack.isEmpty());
        } finally {
            LiveStacks1122.forget(owner, "hand");
            LiveStacks1122.forget(owner, "inventory");
        }
    }

    @Test
    void anotherSlotKeyRetainsModernComponentsWhenOnlyTheCountChanges() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK, 4));
        slot.stack.set(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        slot.stack.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Named"));
        try {
            var held = LiveStacks1122.view(owner, "hand", slot);
            held.shrink(1);

            assertSame(held, LiveStacks1122.view(owner, "inventory", slot));
            assertEquals(3, slot.stack.getCount());
            assertEquals("Named", slot.stack.getHoverName().getString());
        } finally {
            LiveStacks1122.forget(owner, "hand");
            LiveStacks1122.forget(owner, "inventory");
        }
    }

    /**
     * A stack legacy code keeps past the end of the tick (an item's GUI inventory holding {@code getHeldItemMainhand()}) still writes its
     * in-place tag edits into the slot's stack: in 1.12 it was that very stack.
     */
    @Test
    void aStackKeptPastTheTickStillReachesItsSlot() throws Exception {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK));
        var held = LiveStacks1122.view(owner, "hand", slot);
        NBTTagCompound first = new NBTTagCompound();
        first.setInteger("Id", 7);
        held.setTagCompound(first);
        // the end of the tick on the server side: the slot's stacks are written back and forgotten
        Throwable[] failure = new Throwable[1];
        Thread server = new Thread(net.neoforged.fml.util.thread.SidedThreadGroups.SERVER, () -> {
            try {
                LiveStacks1122.flushAll();
            } catch (Throwable t) {
                failure[0] = t;
            }
        });
        server.start();
        server.join();
        assertNull(failure[0]);
        assertEquals(7, slot.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Id"));

        // later (a click in the GUI): the kept stack's tag is edited in place, as InventoryBasic-style item inventories do
        held.getTagCompound().setInteger("Slots", 3);
        org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
        var data = slot.stack.get(DataComponents.CUSTOM_DATA).copyTag();
        assertEquals(3, data.getInt("Slots"));
        assertEquals(7, data.getInt("Id"));
    }

    /** Runs what the end of a server tick runs. */
    private static void ticks(int n) {
        for (int i = 0; i < n; i++) {
            LiveStacks1122.endServerTick();
            org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
        }
    }

    private static ItemStack tagged(int count) {
        ItemStack stack = new ItemStack(Items.STICK, count);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Mode", 1);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static long[] work() {
        var w = LiveStacks1122.WORK;
        return new long[] {w.made, w.snapshots, w.compared, w.searched};
    }

    /** A HUD handler or a render layer asks for the held stack hundreds of times per frame: 1.12 read a field. */
    @Test
    void readingAnUnchangedSlotMakesAndComparesNothing() {
        Object owner = new Object();
        Slot slot = new Slot(tagged(4));
        var held = LiveStacks1122.view(owner, "hand", slot);
        long[] first = work();
        for (int i = 0; i < 1000; i++) {
            assertSame(held, LiveStacks1122.view(owner, "hand", slot));
            assertEquals(1, held.getTagCompound().getInteger("Mode"));
        }
        assertArrayEquals(first, work(), "before the write-back: made, snapshots, compared, searched");
        ticks(1);
        long[] second = work();
        for (int tick = 0; tick < 100; tick++) {
            for (int i = 0; i < 10; i++) {
                assertSame(held, LiveStacks1122.view(owner, "hand", slot));
                assertEquals(1, held.getTagCompound().getInteger("Mode"));
            }
            ticks(1);
        }
        assertArrayEquals(second, work(), "over 100 ticks: made, snapshots, compared, searched");
    }

    @Test
    void theSecondKeyOfAStackIsSearchedOnce() {
        Object owner = new Object();
        Slot slot = new Slot(tagged(4));
        var held = LiveStacks1122.view(owner, "hand", slot);
        assertSame(held, LiveStacks1122.view(owner, "inventory", slot));
        long[] before = work();
        for (int i = 0; i < 100; i++) assertSame(held, LiveStacks1122.view(owner, "inventory", slot));
        assertArrayEquals(before, work());
        ticks(1);
        for (int i = 0; i < 100; i++) assertSame(held, LiveStacks1122.view(owner, "inventory", slot));
        assertArrayEquals(before, work());
    }

    @Test
    void anEmptySlotCostsNothingAndIsNotRemembered() {
        Object owner = new Object();
        LiveStacks1122.view(owner, "hand", new Slot(tagged(1)));
        long[] before = work();
        for (int i = 0; i < 100; i++) assertTrue(LiveStacks1122.view(owner, "feet", new Slot(ItemStack.EMPTY)).isEmpty());
        assertArrayEquals(before, work());
        assertEquals(1, LiveStacks1122.remembered(owner));
    }

    @Test
    void aStackNobodyReadsIsForgottenAndStaysLive() {
        Object owner = new Object();
        Slot slot = new Slot(tagged(4));
        var held = LiveStacks1122.view(owner, "hand", slot);
        ticks(100);
        assertEquals(0, LiveStacks1122.remembered(owner));
        held.shrink(1);
        assertEquals(3, slot.stack.getCount());
    }

    @Test
    void whatTheGameChangesInAKeptStackIsSeen() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.IRON_SWORD));
        var held = LiveStacks1122.view(owner, "hand", slot);
        ticks(1);
        slot.stack.setDamageValue(7);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Mode", 5);
        slot.stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        assertSame(held, LiveStacks1122.view(owner, "hand", slot));
        assertEquals(7, held.getItemDamage());
        assertEquals(5, held.getTagCompound().getInteger("Mode"));
        // and the other way round, in the tag object the mod holds
        held.getTagCompound().setInteger("Mode", 6);
        assertSame(held, LiveStacks1122.view(owner, "hand", slot));
        assertEquals(6, slot.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Mode"));
    }

    /** The slot holds another stack since: what the mod does to the old one is the old one's, as in 1.12.2. */
    @Test
    void aStackThatLeftItsSlotDoesNotChangeTheNextOne() {
        Object owner = new Object();
        ItemStack old = tagged(4);
        Slot slot = new Slot(old);
        var held = LiveStacks1122.view(owner, "hand", slot);
        ticks(1);
        slot.stack = new ItemStack(Items.STICK, 10);
        held.shrink(3);
        var next = LiveStacks1122.view(owner, "hand", slot);
        assertNotSame(held, next);
        assertEquals(10, next.getCount());
        assertEquals(10, slot.stack.getCount());
        assertEquals(1, old.getCount());
    }

    @Test
    void aDetachedStackWhoseSlotWasFilledByTheModIsNotWritten() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK, 4));
        var held = LiveStacks1122.view(owner, "hand", slot);
        held.shrink(3);
        LiveStacks1122.put(owner, "hand", slot, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(held.getItem(), 9));
        ticks(1);
        assertEquals(9, slot.stack.getCount());
    }

    /** {@code player.setHeldItem(hand, stack)} with the slot's own stack, and with one that was another slot's. */
    @Test
    void aStackPutIntoASlotIsThatSlotsStack() {
        Object owner = new Object();
        Slot hand = new Slot(tagged(4)), other = new Slot(ItemStack.EMPTY);
        var held = LiveStacks1122.view(owner, "hand", hand);
        ticks(1);
        LiveStacks1122.put(owner, "hand", hand, held);
        held.shrink(1);
        assertEquals(3, hand.stack.getCount());

        LiveStacks1122.put(owner, "other", other, held);
        LiveStacks1122.put(owner, "hand", hand, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
        held.getTagCompound().setInteger("Mode", 8);
        held.shrink(1);
        assertSame(held, LiveStacks1122.view(owner, "other", other));
        assertEquals(2, other.stack.getCount());
        assertEquals(8, other.stack.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Mode"));
        assertTrue(LiveStacks1122.view(owner, "hand", hand).isEmpty());
    }

    /** The stack a callback gets for a modern stack is the very object the slot has. */
    @Test
    void aKeptStackIsTheViewOfItsModernStack() {
        Object owner = new Object();
        Slot hand = new Slot(tagged(4)), other = new Slot(ItemStack.EMPTY);
        var held = LiveStacks1122.view(owner, "hand", hand);
        ticks(1);
        ItemStack first = hand.stack;
        assertSame(held, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(first));
        LiveStacks1122.put(owner, "other", other, held);
        assertSame(held, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(other.stack));
        assertNotSame(held, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(first));
        held.shrink(1);
        assertEquals(3, other.stack.getCount());
        assertEquals(4, first.getCount());
    }

    /** An array inside the tag changes without a write to the tag: the comparison at the end of the tick finds it. */
    @Test
    void anArrayChangedInTheTagIsWrittenAtTheEndOfTheTick() {
        Object owner = new Object();
        Slot slot = new Slot(new ItemStack(Items.STICK));
        var held = LiveStacks1122.view(owner, "hand", slot);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setIntArray("Slots", new int[] {1, 2});
        held.setTagCompound(tag);
        ticks(1);
        LiveStacks1122.view(owner, "hand", slot).getTagCompound().getIntArray("Slots")[0] = 9;
        ticks(1);
        assertEquals(9, slot.stack.get(DataComponents.CUSTOM_DATA).copyTag().getIntArray("Slots")[0]);
    }

    /** An item entity's stack is sent to the clients again only when legacy code changed it. */
    @Test
    void theSlotHearsOfAChangeInPlace() {
        Object owner = new Object();
        Slot slot = new Slot(tagged(4));
        var held = LiveStacks1122.view(owner, "item", slot);
        ticks(3);
        assertEquals(0, slot.changed);
        LiveStacks1122.view(owner, "item", slot).shrink(1);
        ticks(3);
        assertEquals(1, slot.changed);
        assertEquals(3, held.getCount());
    }

    private static final class Slot implements LiveStacks1122.Slot {
        ItemStack stack;
        int changed;

        @Override
        public void changed() {
            changed++;
        }

        Slot(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public ItemStack get() {
            return stack;
        }

        @Override
        public void set(ItemStack stack) {
            this.stack = stack;
        }
    }
}
