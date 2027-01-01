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
        saved.getCompoundTag("tag").getCompoundTag(Stacks1122.COMPONENTS).setInteger("gone:component", 1);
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

    private static boolean same(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        return net.minecraft.world.item.ItemStack.matches(a, b);
    }

    private static org.kylebeep.legacyconnector.core.EnchantmentWorld world;

    @org.junit.jupiter.api.BeforeEach
    void enterWorld() {
        world = new org.kylebeep.legacyconnector.core.EnchantmentWorld("minecraft:sharpness").withTrim().join();
    }

    @org.junit.jupiter.api.AfterEach
    void leaveWorld() {
        org.kylebeep.legacyconnector.core.EnchantmentWorld.leave();
    }

    private static net.minecraft.world.item.ItemStack trimmed(Item item) {
        var stack = new net.minecraft.world.item.ItemStack(item);
        stack.set(DataComponents.TRIM, world.trim());
        return stack;
    }

    /** As the cells of AE2 for 1.10.2, the disks of Refined Storage and the items of Logistics Pipes: item, damage and tag are all they keep. */
    private static ItemStack rebuilt(ItemStack old, boolean copied) {
        ItemStack out = new ItemStack(old.getItem(), old.getCount(), old.getItemDamage());
        if (old.hasTagCompound()) out.setTagCompound(copied ? (NBTTagCompound) old.getTagCompound().copy() : old.getTagCompound());
        return out;
    }

    @Test
    void aModThatKeepsOnlyTheTagLosesNothing() {
        var worn = trimmed(Items.IRON_CHESTPLATE);
        worn.setDamageValue(9);
        var named = compass(4);
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Home"));
        named.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data("other", 3)));
        for (var stack : java.util.List.of(compass(1), worn, named)) {
            for (boolean copied : new boolean[] {true, false}) {
                ItemStack old = Stacks1122.fromModern(stack);
                ItemStack again = rebuilt(old, copied);
                assertTrue(same(stack, Stacks1122.toModern(again)), () -> stack + ": " + Stacks1122.toModern(again).getComponentsPatch());
                assertTrue(ItemStack.areItemStacksEqual(old, again));
                // and written with its tag alone, read in another session
                NBTTagCompound disk = (NBTTagCompound) old.getTagCompound().copy();
                ItemStack later = new ItemStack(old.getItem(), 1, old.getItemDamage());
                later.setTagCompound(disk);
                assertTrue(same(stack, Stacks1122.toModern(later)));
            }
        }
    }

    private static net.minecraft.nbt.CompoundTag data(String key, int value) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt(key, value);
        return tag;
    }

    /** The key is the layer's: it never becomes the data another mod of today reads. */
    @Test
    void theKeyIsNeverTheItemsData() {
        var again = Stacks1122.toModern(Stacks1122.fromModern(compass(1)));
        assertFalse(again.has(DataComponents.CUSTOM_DATA));
        var held = compass(1);
        ItemStack live = Stacks1122.view(held);
        live.getTagCompound().setInteger("own", 2);
        live.mcc$commit();
        assertEquals(data("own", 2), held.get(DataComponents.CUSTOM_DATA).copyTag());
        assertEquals(compass(1).get(DataComponents.LODESTONE_TRACKER), held.get(DataComponents.LODESTONE_TRACKER));
    }

    /** What the old game could say has exactly the tag it had there. */
    @Test
    void anOldItemHasNoKey() {
        var enchanted = new net.minecraft.world.item.ItemStack(Items.IRON_SWORD);
        world.enchant(enchanted, DataComponents.ENCHANTMENTS, "minecraft:sharpness", 3);
        var potion = net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.HEALING);
        var dyed = new net.minecraft.world.item.ItemStack(Items.LEATHER_BOOTS);
        dyed.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x123456, true));
        var named = new net.minecraft.world.item.ItemStack(Items.STICK);
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Edge"));
        var hurt = new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE);
        hurt.setDamageValue(5);
        for (var stack : java.util.List.of(enchanted, potion, dyed, named, hurt, new net.minecraft.world.item.ItemStack(Items.COMPASS))) {
            assertFalse(Stacks1122.hasParts(Stacks1122.fromModern(stack).getTagCompound()), () -> stack + ": " + Stacks1122.fromModern(stack).getTagCompound());
            assertFalse(Stacks1122.hasParts(Stacks1122.view(stack).getTagCompound()), () -> stack + " seen live");
        }
        assertNull(Stacks1122.fromModern(hurt).getTagCompound());
    }

    /** As builds before this one saved it: the parts beside the tag. */
    private static NBTTagCompound savedBefore(net.minecraft.world.item.ItemStack modern) {
        NBTTagCompound out = saved(modern), tag = out.getCompoundTag("tag");
        out.setTag(Stacks1122.COMPONENTS, tag.getCompoundTag(Stacks1122.COMPONENTS));
        tag.removeTag(Stacks1122.COMPONENTS);
        if (tag.isEmpty()) out.removeTag("tag");
        return out;
    }

    @Test
    void whatEarlierBuildsSavedIsWhole() {
        var named = compass(1);
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Home"));
        for (var stack : java.util.List.of(compass(1), named)) {
            NBTTagCompound before = savedBefore(stack), kept = (NBTTagCompound) before.copy();
            assertTrue(before.hasKey(Stacks1122.COMPONENTS));
            ItemStack old = new ItemStack(before);
            assertTrue(same(stack, Stacks1122.toModern(old)));
            assertEquals(kept, before, "the saved tag is the mod's");
            assertTrue(ItemStack.areItemStacksEqual(old, Stacks1122.fromModern(stack)), "it lies with a new one");
            assertEquals(Stacks1122.fromModern(stack).getTagCompound(), old.getTagCompound());
            assertTrue(same(stack, Stacks1122.toModern(rebuilt(old, true))));
            ItemStack read = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.COMPASS);
            read.readFromNBT(before);
            assertTrue(same(stack, Stacks1122.toModern(rebuilt(read, true))));
            var held = new net.minecraft.world.item.ItemStack(Items.COMPASS);
            Stacks1122.view(held).readFromNBT((NBTTagCompound) before.copy());
            assertTrue(same(stack, held));
        }
    }

    @Test
    void aLiveStackFollowsTheGame() {
        var held = compass(1);
        ItemStack live = Stacks1122.view(held);
        assertTrue(same(held, Stacks1122.toModern(rebuilt(live, true))));
        held.set(DataComponents.LODESTONE_TRACKER, compass(2).get(DataComponents.LODESTONE_TRACKER));
        assertTrue(same(compass(2), Stacks1122.toModern(rebuilt(live, true))));
        live.setTagCompound((NBTTagCompound) Stacks1122.fromModern(compass(3)).getTagCompound().copy());
        assertTrue(same(compass(3), held), "the tag of another one");
        held.remove(DataComponents.LODESTONE_TRACKER);
        assertFalse(Stacks1122.hasParts(live.getTagCompound()));
    }

    /** As in 1.7.10: a mod that clears or replaces a tag never knew of these. */
    @Test
    void aTagTakenAwayDoesNotTakeThem() {
        ItemStack free = Stacks1122.fromModern(compass(1));
        free.setTagCompound(null);
        assertTrue(same(compass(1), Stacks1122.toModern(free)));
        assertTrue(same(compass(1), Stacks1122.toModern(rebuilt(free, true))));
        var held = compass(1);
        ItemStack live = Stacks1122.view(held);
        live.setTagCompound(null);
        assertTrue(same(compass(1), held));
        assertTrue(same(compass(1), Stacks1122.toModern(rebuilt(live, true))));
    }

    @Test
    void oneTagOfAModForTwoStacksStaysTheMods() {
        NBTTagCompound own = new NBTTagCompound();
        own.setInteger("value", 1);
        ItemStack one = Stacks1122.fromModern(compass(1)), two = Stacks1122.fromModern(compass(2));
        one.setTagCompound(own);
        two.setTagCompound(own);
        assertEquals(1, own.getKeySet().size());
        assertEquals(compass(1).get(DataComponents.LODESTONE_TRACKER), Stacks1122.toModern(one).get(DataComponents.LODESTONE_TRACKER));
        assertEquals(compass(2).get(DataComponents.LODESTONE_TRACKER), Stacks1122.toModern(two).get(DataComponents.LODESTONE_TRACKER));
        assertFalse(ItemStack.areItemStackTagsEqual(one, two));
        assertTrue(same(Stacks1122.toModern(one), Stacks1122.toModern(rebuilt(one.copy(), true))), "a copy has a tag of its own");
        assertTrue(same(Stacks1122.toModern(one), Stacks1122.toModern(new ItemStack(one.writeToNBT(new NBTTagCompound())))));
        assertEquals(1, own.getKeySet().size());
    }

    /** A later item has all its parts in the tag as before. */
    @Test
    void aLaterItemIsRebuiltToo() {
        var shard = new net.minecraft.world.item.ItemStack(Items.ECHO_SHARD);
        shard.set(DataComponents.MAX_STACK_SIZE, 16);
        shard.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data("own", 1)));
        assertTrue(same(shard, Stacks1122.toModern(rebuilt(Stacks1122.fromModern(shard), true))));
    }

    /** An item of a mod, which today's game lets wear a trim. */
    @Test
    void anItemOfAModIsRebuiltToo() throws Exception {
        var items = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        var field = ItemBridge1122.class.getDeclaredField("VARIANTS");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var variants = (java.util.Map<legacyconnector.v1_12_2.net.minecraft.item.Item, java.util.Map<Integer, Item>>) field.get(null);
        var plate = new legacyconnector.v1_12_2.net.minecraft.item.Item();
        var name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("testmod", "plate_with_trim");
        plate.setRegistryName(name);
        try {
            Item modern = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("testmod", "plate_with_trim"),
                    new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item(plate, 0, new Item.Properties()));
            variants.put(plate, java.util.Map.of(0, modern));
            Registries1122.ITEMS.registerVanilla(plate); // the name only: its item of today is there already
            assertTrue(same(trimmed(modern), Stacks1122.toModern(rebuilt(Stacks1122.fromModern(trimmed(modern)), true))));
            assertNull(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(modern)).getTagCompound());
            // a release up to 0.6.4 takes the key out of such an item's tag unread and knows only what stands beside it
            NBTTagCompound saved = saved(trimmed(modern));
            assertTrue(same(trimmed(modern), Stacks1122.toModern(new ItemStack(saved))));
            NBTTagCompound kept = saved(Stacks1122.toModern(new ItemStack(saved)));
            assertEquals(saved, kept, "saved again it is the same");
            assertTrue(saved.hasKey(Stacks1122.COMPONENTS) && saved.getCompoundTag("tag").hasKey(Stacks1122.COMPONENTS));
            saved.removeTag("tag");
            assertTrue(same(trimmed(modern), Stacks1122.toModern(new ItemStack(saved))));
            assertFalse(saved(new net.minecraft.world.item.ItemStack(modern)).hasKey(Stacks1122.COMPONENTS));
            assertFalse(saved(trimmed(Items.IRON_CHESTPLATE)).hasKey(Stacks1122.COMPONENTS), "the game's own are read in the tag");
        } finally {
            variants.remove(plate);
            Registries1122.ITEMS.remove(name);
            items.restore();
        }
    }
}
