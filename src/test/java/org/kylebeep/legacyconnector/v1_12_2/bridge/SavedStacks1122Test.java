package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.item.AskedByARecipe1122;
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

    /** As storages have it: what they hold, and a method that says whether a stack goes there. */
    private record Held(ItemStack held) {
        boolean matches(ItemStack stack) {
            return held.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(held, stack);
        }
    }

    @Test
    void aStorageAsksWithAMethodCalledMatches() {
        ItemStack one = Stacks1122.fromModern(compass(1)), other = Stacks1122.fromModern(compass(2)), plain = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
        assertTrue(new Held(one).matches(Stacks1122.fromModern(compass(1))));
        assertFalse(new Held(one).matches(other));
        assertFalse(new Held(one).matches(plain));
        assertTrue(new AskedByARecipe1122.RecipeInput(plain).matches(one));
    }

    /** A crafting machine of a mod: an inventory that lays a made thing to the others, called from its recipe. */
    private static final class Output extends legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic implements AskedByARecipe1122.Takes {
        Output(ItemStack held) {
            super("output", false, 1);
            setInventorySlotContents(0, held);
        }

        @Override
        public boolean goesIn(ItemStack made) {
            return ItemStack.areItemStackTagsEqual(getStackInSlot(0), made);
        }
    }

    @Test
    void whatARecipeMadeIsNotLaidToAnotherThing() {
        assertTrue(AskedByARecipe1122.MachineRecipe.fits(new Output(Stacks1122.fromModern(compass(1))), Stacks1122.fromModern(compass(1))));
        assertFalse(AskedByARecipe1122.MachineRecipe.fits(new Output(Stacks1122.fromModern(compass(1))), Stacks1122.fromModern(compass(2))));
    }

    /** A click in the player's inventory or a crafting table, whose class in the game is a RecipeBookMenu. */
    private static final class Click extends net.minecraft.world.inventory.CraftingMenu {
        private Click() {
            super(0, null);
        }

        static boolean joins(ItemStack held, ItemStack stack) {
            return held.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(held, stack);
        }
    }

    @Test
    void aClickMovesStacksAlsoWhereARecipeBookIs() {
        assertTrue(Click.joins(Stacks1122.fromModern(compass(1)), Stacks1122.fromModern(compass(1))));
        assertFalse(Click.joins(Stacks1122.fromModern(compass(1)), Stacks1122.fromModern(compass(2))));
        assertFalse(Click.joins(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.IRON_ORE)), Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.DEEPSLATE_IRON_ORE))));
    }

    /** The ore of the deep stone is the ore to a recipe, and is not put to the ore in a storage. */
    @Test
    void anOreOfTheDeepStoneIsTheOreToARecipeOnly() {
        ItemStack stone = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.IRON_ORE)), deep = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.DEEPSLATE_IRON_ORE));
        assertTrue(stone.isItemEqual(deep));
        assertTrue(new AskedByARecipe1122.RecipeInput(stone).matches(deep));
        assertFalse(new Held(stone).matches(deep));
    }

    /** A box with something in it that 1.12.2 did not know: nothing is added to it on the way through an old mod. */
    @Test
    void aBoxWithANewThingInItStaysAsItIs() {
        var horn = new net.minecraft.world.item.ItemStack(Items.GOAT_HORN);
        horn.set(DataComponents.INSTRUMENT, net.minecraft.core.registries.BuiltInRegistries.INSTRUMENT.getHolderOrThrow(Instruments.ADMIRE_GOAT_HORN));
        var box = new net.minecraft.world.item.ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(horn, new net.minecraft.world.item.ItemStack(Items.DIAMOND, 5))));
        ItemStack old = Stacks1122.fromModern(box);
        assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(old).getComponentsPatch().toString(), () -> "through " + old.getTagCompound());
        ItemStack one = old.copy();
        one.setCount(1);
        assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(one).getComponentsPatch().toString(), () -> "copied " + one.getTagCompound());
        assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(new ItemStack(saved(box))).getComponentsPatch().toString(), () -> "saved " + saved(box));
        // a mod asks for the number of the thing inside, and it joins the old game's items
        legacyconnector.v1_12_2.net.minecraft.item.Item.getIdFromItem(Stacks1122.fromModern(horn).getItem());
        ItemStack later = Stacks1122.fromModern(box);
        assertTrue(ItemStack.areItemStackTagsEqual(old, later), () -> old.getTagCompound() + " and " + later.getTagCompound());
        assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(old).getComponentsPatch().toString(), () -> "later " + old.getTagCompound());
    }

    /** An item 1.12.2 never had joins its items when a mod first asks for its number: nothing of its stacks may change by that. */
    @Test
    void aNewThingStaysTheSameOnceItHasANumber() {
        var brush = new net.minecraft.world.item.ItemStack(Items.BRUSH);
        brush.set(DataComponents.MAX_STACK_SIZE, 7);
        ItemStack before = Stacks1122.fromModern(brush);
        NBTTagCompound savedBefore = saved(brush);
        legacyconnector.v1_12_2.net.minecraft.item.Item.getIdFromItem(before.getItem());
        ItemStack after = Stacks1122.fromModern(brush);
        assertEquals(before.getTagCompound(), after.getTagCompound());
        assertTrue(ItemStack.areItemStackTagsEqual(before, after));
        assertEquals(savedBefore, saved(brush));
        // as earlier builds saved one with a number
        NBTTagCompound beside = saved(new net.minecraft.world.item.ItemStack(Items.BRUSH));
        beside.mcc$modern().put(Stacks1122.COMPONENTS, org.kylebeep.legacyconnector.core.data.PatchTags.write(brush.getComponentsPatch()));
        ItemStack read = new ItemStack(beside);
        assertEquals(after.getTagCompound(), read.getTagCompound());
        assertTrue(net.minecraft.world.item.ItemStack.matches(brush, Stacks1122.toModern(read)));
    }

    /** As builds wrote it that marked every item the old game did not have. */
    @Test
    void aMarkOfAnEarlierBuildIsNoDifference() {
        var box = new net.minecraft.world.item.ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new net.minecraft.world.item.ItemStack(Items.ECHO_SHARD, 2))));
        NBTTagCompound tag = saved(box);
        tag.getCompoundTag("tag").getCompoundTag("BlockEntityTag").getTagList("Items", 10).getCompoundTagAt(0).setString(SavedItems1122.WAS, "minecraft:echo_shard");
        assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(new ItemStack(tag)).getComponentsPatch().toString());
    }

    /** A storage that holds the box of an earlier build takes today's equal one; a mark that says more than the name beside it stays. */
    @Test
    void aBoxOfAnEarlierBuildIsTheBoxOfToday() {
        var box = new net.minecraft.world.item.ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new net.minecraft.world.item.ItemStack(Items.ECHO_SHARD, 2),
                new net.minecraft.world.item.ItemStack(Items.STONE_STAIRS))));
        ItemStack today = Stacks1122.fromModern(box.copy());
        NBTTagCompound tag = saved(box), again;
        var items = tag.getCompoundTag("tag").getCompoundTag("BlockEntityTag").getTagList("Items", 10);
        assertEquals("minecraft:stone_stairs", items.getCompoundTagAt(1).getString(SavedItems1122.WAS));
        items.getCompoundTagAt(0).setString(SavedItems1122.WAS, "minecraft:echo_shard");
        again = tag.copy();
        ItemStack read = new ItemStack(tag), filled = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK);
        filled.readFromNBT(again);
        for (ItemStack old : new ItemStack[] {read, filled}) {
            assertTrue(ItemStack.areItemStackTagsEqual(old, today), old.getTagCompound() + " and " + today.getTagCompound());
            assertEquals(box.getComponentsPatch().toString(), Stacks1122.toModern(old).getComponentsPatch().toString());
        }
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
