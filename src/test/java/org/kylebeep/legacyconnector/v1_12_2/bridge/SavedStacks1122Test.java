package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.Instruments;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.12.2 mod writes of a stack and reads again holds all of it, and what cannot be kept does not take the rest with it. */
class SavedStacks1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        Stacks1122.addHook(new Stacks1122.Hook() {
            @Override
            public net.minecraft.world.item.ItemStack toModern(ItemStack legacy, net.minecraft.world.item.ItemStack converted) {
                if (unreadable && converted.is(Items.COMPASS)) throw new IllegalStateException("not now");
                return converted;
            }

            @Override
            public void fromModern(net.minecraft.world.item.ItemStack modern, ItemStack legacy) {}
        });
    }

    /** While it is set, a compass cannot be made a stack of today. */
    private static boolean unreadable;

    private static net.minecraft.world.item.ItemStack compass(int x) {
        var stack = new net.minecraft.world.item.ItemStack(Items.COMPASS);
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(Level.NETHER, new BlockPos(x, 2, 3))), true));
        return stack;
    }

    /** Holds a value no registry knows, which cannot be written, beside one that can. */
    private static net.minecraft.world.item.ItemStack half(Item item) {
        var stack = new net.minecraft.world.item.ItemStack(item);
        stack.set(DataComponents.INSTRUMENT, Holder.Reference.createStandAlone(new HolderOwner<Instrument>() {}, Instruments.SING_GOAT_HORN));
        stack.set(DataComponents.MAX_STACK_SIZE, 16);
        return stack;
    }

    private static NBTTagCompound saved(net.minecraft.world.item.ItemStack modern) {
        return (NBTTagCompound) Stacks1122.fromModern(modern).writeToNBT(new NBTTagCompound()).copy();
    }

    /** An echo shard stands for itself in the old game, a compass is the old item. */
    @ParameterizedTest
    @ValueSource(strings = {"echo_shard", "compass"})
    void oneThatCannotBeWrittenDoesNotTakeTheOthers(String name) {
        Item item = name.equals("compass") ? Items.COMPASS : Items.ECHO_SHARD;
        assertEquals(16, Stacks1122.toModern(new ItemStack(saved(half(item)))).get(DataComponents.MAX_STACK_SIZE));
        ByteBuf sent = Unpooled.buffer();
        new PacketBuffer(sent).writeItemStack(Stacks1122.fromModern(half(item)));
        try {
            assertEquals(16, Stacks1122.toModern(new PacketBuffer(sent).readItemStack()).get(DataComponents.MAX_STACK_SIZE));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void oneThatCannotBeReadDoesNotTakeTheOthers() {
        var shard = new net.minecraft.world.item.ItemStack(Items.ECHO_SHARD);
        shard.set(DataComponents.MAX_STACK_SIZE, 16);
        NBTTagCompound saved = saved(shard);
        saved.getCompoundTag("tag").getCompoundTag(Stacks1122.COMPONENTS).setInteger("gone:component", 1);
        assertEquals(16, Stacks1122.toModern(new ItemStack(saved)).get(DataComponents.MAX_STACK_SIZE));
        var compass = compass(1);
        saved = saved(compass);
        saved.getCompoundTag(Stacks1122.COMPONENTS).setInteger("gone:component", 1);
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, Stacks1122.toModern(new ItemStack(saved))));
    }

    @Test
    void aStorageOfAModKeepsWhatNoTagSays() {
        var compass = compass(1);
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, Stacks1122.toModern(new ItemStack(saved(compass)))));
        ItemStack changed = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
        changed.mcc$become(saved(compass));
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, Stacks1122.toModern(changed)));
        // as mods up to 1.10.2 read it: into a stack they hold, also one that is in a modern inventory
        changed = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
        changed.readFromNBT(saved(compass));
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, Stacks1122.toModern(changed)));
        var held = new net.minecraft.world.item.ItemStack(Items.COMPASS);
        ItemStack live = Stacks1122.fromModern(held);
        live.mcc$bind(held);
        live.readFromNBT(saved(compass));
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, held));
        // written again after it was read
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass, Stacks1122.toModern(new ItemStack(new ItemStack(saved(compass)).writeToNBT(new NBTTagCompound())))));
    }

    @Test
    void differentThingsDoNotLieTogether() {
        ItemStack one = Stacks1122.fromModern(compass(1)), other = Stacks1122.fromModern(compass(2)), plain = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
        assertTrue(ItemStack.areItemStackTagsEqual(one, Stacks1122.fromModern(compass(1))));
        assertFalse(ItemStack.areItemStackTagsEqual(one, other));
        assertFalse(ItemStack.areItemStackTagsEqual(one, plain));
        assertTrue(ItemStack.areItemStackTagsEqual(plain, plain.copy()));
    }

    /** As a chest of a mod takes what falls on it, and as an open window asks whether a slot is to be sent again. */
    @Test
    void aChestOfAModKeepsThemApart() {
        var inventory = new legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic("chest", false, 4);
        var chest = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.InvWrapper(inventory);
        for (int place : new int[] {1, 2, 1}) {
            assertTrue(legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper
                    .insertItemStacked(chest, Stacks1122.fromModern(compass(place)), false).isEmpty());
        }
        assertEquals(2, inventory.getStackInSlot(0).getCount());
        assertEquals(1, inventory.getStackInSlot(1).getCount());
        assertTrue(inventory.getStackInSlot(2).isEmpty());
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass(1).copyWithCount(2), Stacks1122.toModern(inventory.getStackInSlot(0))));
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass(2), Stacks1122.toModern(inventory.getStackInSlot(1))));
        assertFalse(chest.insertItem(0, Stacks1122.fromModern(compass(2)), true).isEmpty());

        ItemStack one = Stacks1122.fromModern(compass(1));
        assertTrue(ItemStack.areItemStacksEqualUsingNBTShareTag(one, Stacks1122.fromModern(compass(1))));
        assertFalse(ItemStack.areItemStacksEqualUsingNBTShareTag(one, Stacks1122.fromModern(compass(2))));
    }

    /** What the tag says itself is asked by making a stack of it; when that fails, nothing is left out. */
    @Test
    void aTagThatCannotBeAskedTakesNothing() {
        NBTTagCompound saved;
        unreadable = true;
        try {
            saved = saved(compass(1));
        } finally {
            unreadable = false;
        }
        assertTrue(net.minecraft.world.item.ItemStack.matches(compass(1), Stacks1122.toModern(new ItemStack(saved))));
    }

    /** The original's save, without a key of ours, for everything its tag says. */
    @Test
    void whatTheTagSaysIsNotSaidTwice() {
        ItemStack sword = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND_SWORD, 1, 7);
        sword.setStackDisplayName("Edge");
        assertFalse(saved(Stacks1122.toModern(sword)).hasKey(Stacks1122.COMPONENTS));
        assertFalse(saved(new net.minecraft.world.item.ItemStack(Items.STICK, 3)).hasKey(Stacks1122.COMPONENTS));
    }
}
