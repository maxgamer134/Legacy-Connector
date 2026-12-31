package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's container is saved with 1.20.1's keys ({@code Count} a byte, {@code tag}), and read from a 1.20.1 world, an earlier version of the layer's and its own. */
class OldContainerNbt1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    private static NonNullList<ItemStack> items() {
        NonNullList<ItemStack> list = NonNullList.withSize(3, ItemStack.EMPTY);
        list.set(1, stack());
        return list;
    }

    private static ItemStack stack() {
        ItemStack s = new ItemStack(Items.STICK, 7);
        CompoundTag tag = new CompoundTag();
        tag.putInt("mine", 5);
        ItemStackNbt.setTag(s, tag);
        return s;
    }

    private static void has(NonNullList<ItemStack> read, String form) {
        assertTrue(ItemStack.matches(stack(), read.get(1)), form + ": " + read.get(1) + read.get(1).getComponentsPatch());
        assertTrue(read.get(0).isEmpty() && read.get(2).isEmpty(), form);
    }

    @Test
    void aModsOwnReaderFindsItsKeys() {
        CompoundTag tag = MiscCompat.saveAllItems(new CompoundTag(), items());
        CompoundTag entry = tag.getList("Items", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals(1, entry.getByte("Slot"));
        assertEquals("minecraft:stick", entry.getString("id"));
        assertTrue(entry.contains("Count", Tag.TAG_BYTE), entry.toString());
        assertEquals(7, entry.getByte("Count"));
        assertEquals(5, entry.getCompound("tag").getInt("mine"));
        assertTrue(!MiscCompat.saveAllItems(new CompoundTag(), NonNullList.withSize(1, ItemStack.EMPTY), false).contains("Items"));
        assertTrue(MiscCompat.saveAllItems(new CompoundTag(), NonNullList.withSize(1, ItemStack.EMPTY), true).contains("Items"));
    }

    @Test
    void everyFormIsRead() throws Exception {
        CompoundTag old = TagParser.parseTag("{Items:[{Slot:1b,id:\"minecraft:stick\",Count:7b,tag:{mine:5}}]}");
        CompoundTag host = ContainerHelper.saveAllItems(new CompoundTag(), items(), MigrateContext.provider());
        CompoundTag own = MiscCompat.saveAllItems(new CompoundTag(), items());
        for (CompoundTag form : new CompoundTag[] {old, host, own}) {
            NonNullList<ItemStack> read = NonNullList.withSize(3, ItemStack.EMPTY);
            MiscCompat.loadAllItems(form, read);
            has(read, form.toString());
        }
        // the game itself (a chest, a shulker box) reads what is written now
        NonNullList<ItemStack> read = NonNullList.withSize(3, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(own, read, MigrateContext.provider());
        has(read, "read by the game");
    }

    @Test
    void aSimpleContainersListToo() throws Exception {
        SimpleContainer c = new SimpleContainer(3);
        c.setItem(1, stack());
        ListTag list = GapCompat.containerCreateTag(c);
        assertEquals(1, list.size());
        assertEquals(7, list.getCompound(0).getByte("Count"));
        ListTag old = TagParser.parseTag("{l:[{id:\"minecraft:stick\",Count:7b,tag:{mine:5}}]}").getList("l", Tag.TAG_COMPOUND);
        for (ListTag form : new ListTag[] {list, old, c.createTag(MigrateContext.provider())}) {
            SimpleContainer read = new SimpleContainer(3);
            read.setItem(2, new ItemStack(Items.DIRT));
            GapCompat.containerFromTag(read, form);
            assertTrue(ItemStack.matches(stack(), read.getItem(0)), form + " " + read.getItem(0));
            assertTrue(read.getItem(2).isEmpty(), "cleared first");
        }
    }

    private static ListTag oldList(String entries) throws Exception {
        return TagParser.parseTag("{l:[" + entries + "]}").getList("l", Tag.TAG_COMPOUND);
    }

    private static void hasOldKeys(CompoundTag entry, int slot) {
        assertEquals(slot, entry.getByte("Slot") & 255);
        assertTrue(entry.contains("Count", Tag.TAG_BYTE), entry.toString());
        assertEquals(7, entry.getByte("Count"));
        assertEquals(5, entry.getCompound("tag").getInt("mine"));
    }

    @Test
    void theEnderChestsListKeepsItsSlots() throws Exception {
        PlayerEnderChestContainer c = new PlayerEnderChestContainer();
        c.setItem(5, stack());
        ListTag list = GapCompat.containerCreateTag(c);
        hasOldKeys(list.getCompound(0), 5);
        for (ListTag form : new ListTag[] {list, oldList("{Slot:5b,id:\"minecraft:stick\",Count:7b,tag:{mine:5}}"), c.createTag(MigrateContext.provider())}) {
            PlayerEnderChestContainer read = new PlayerEnderChestContainer();
            read.setItem(0, new ItemStack(Items.DIRT));
            GapCompat.containerFromTag(read, form);
            assertTrue(ItemStack.matches(stack(), read.getItem(5)), form + " " + read.getItem(5));
            assertTrue(read.getItem(0).isEmpty(), "emptied first");
        }
        PlayerEnderChestContainer read = new PlayerEnderChestContainer();
        GapCompat.containerFromTag(read, oldList("{Slot:2b,id:\"minecraft:stick\",Count:120b}"));
        assertEquals(120, read.getItem(2).getCount());
    }

    /** Asked for its registries only. */
    private static final class Owner extends net.minecraft.server.level.ServerPlayer {
        private Owner() {
            super(null, null, null, null);
        }

        @Override
        public RegistryAccess registryAccess() {
            return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
    }

    @Test
    void aPlayersInventoryListToo() throws Exception {
        Inventory inventory = new Inventory(Allocated.of(Owner.class));
        inventory.items.set(3, stack());
        inventory.offhand.set(0, stack());
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        assertTrue(GapCompat.inventorySave(inventory, list) == list);
        assertEquals(3, list.size());
        assertTrue(list.getCompound(0).isEmpty(), "what was in the list before stays as it is");
        list.remove(0);
        hasOldKeys(list.getCompound(0), 3);
        hasOldKeys(list.getCompound(1), 150);
        String old = ",id:\"minecraft:stick\",Count:7b,tag:{mine:5}}";
        for (ListTag form : new ListTag[] {list, oldList("{Slot:3b" + old + ",{Slot:-106b" + old), inventory.save(new ListTag())}) {
            Inventory read = new Inventory(Allocated.of(Owner.class));
            read.items.set(0, new ItemStack(Items.DIRT));
            GapCompat.inventoryLoad(read, form);
            assertTrue(ItemStack.matches(stack(), read.items.get(3)), form.toString());
            assertTrue(ItemStack.matches(stack(), read.offhand.get(0)), form.toString());
            assertTrue(read.items.get(0).isEmpty());
        }
    }

    @Test
    void aModsOwnContainerFormIsKept() {
        boolean[] asked = new boolean[2];
        SimpleContainer own = new SimpleContainer(1) {
            @Override
            public ListTag createTag(HolderLookup.Provider p) {
                asked[0] = true;
                return new ListTag();
            }

            @Override
            public void fromTag(ListTag tag, HolderLookup.Provider p) {
                asked[1] = true;
            }
        };
        GapCompat.containerFromTag(own, GapCompat.containerCreateTag(own));
        assertTrue(asked[0] && asked[1]);
    }
}
