package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710;

/** Forestry 4's bags and plain items of an original world become the items that took their place, with all they held; here items of the game stand for CE's. */
class OldStacksTest {
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void boot(@TempDir java.nio.file.Path world) {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var standIn = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "original_item");
        if (!BuiltInRegistries.ITEM.containsKey(standIn)) { // no unit test loads the mod that registers it
            ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.ITEM).unfreeze();
            net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, standIn,
                    new org.kylebeep.legacyconnector.core.original.MissingModItem(new net.minecraft.world.item.Item.Properties()));
        }
        CompoundTag root = new CompoundTag(), fml = new CompoundTag();
        ListTag names = new ListTag();
        names.add(named("\u0002Forestry:oldBagOfTest", 5000));
        names.add(named("\u0002gone:gem", 5001));
        fml.put("ItemData", names);
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));
        wrap("Forestry:oldBagOfTest", "oldBag", Items.BUNDLE);
        wrap("Forestry:oldKindsOfTest", "oldKinds", Items.APPLE, null, Items.BREAD);
        wrap("Forestry:oldToolOfTest", "oldTool", Items.IRON_PICKAXE);
    }

    @AfterAll
    static void noWorld() {
        OriginalIds.forget();
    }

    private static CompoundTag named(String name, int number) {
        CompoundTag e = new CompoundTag();
        e.putString("K", name);
        e.putInt("V", number);
        return e;
    }

    private static void wrap(String name, String kind, Item... modern) {
        ItemBridge.originalForm(modern.length == 1 ? ItemBridge.wrapModern(name, modern[0]) : ItemBridge.wrapModernSubtypes(name, modern), OldStacks.form(kind, modern));
    }

    private static CompoundTag stack(int id, int count, int damage) {
        CompoundTag c = new CompoundTag();
        c.putShort("id", (short) id);
        c.putByte("Count", (byte) count);
        c.putShort("Damage", (short) damage);
        return c;
    }

    /** Read from the original world, saved, and read again. */
    private static ItemStack read(String name, CompoundTag old) {
        CompoundTag saved = new OriginalBlocks1710().item(name, old, registries);
        return saved == null ? null : ItemStack.parseOptional(registries, saved);
    }

    @Test
    void aBagKeepsAllItHolds() {
        CompoundTag slots = new CompoundTag(), named = stack(264, 1, 0), display = new CompoundTag(), tag = new CompoundTag();
        display.putString("Name", "Mine");
        tag.put("display", display);
        named.put("tag", tag);
        slots.put("0", stack(4, 64, 0)); // cobblestone
        slots.put("a", named); // slot 10: a diamond with a name
        slots.put("18", stack(5001, 3, 7)); // slot 44: an item of a mod that is not here
        CompoundTag bag = stack(5000, 1, 2), data = new CompoundTag();
        data.put("Slots", slots);
        data.putInt("UID", 1234);
        bag.put("tag", data);

        ItemStack out = read("Forestry:oldBagOfTest", bag);
        assertTrue(out.is(Items.BUNDLE));
        var held = out.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        assertEquals(45, held.getSlots());
        assertEquals("64 minecraft:cobblestone", held.getStackInSlot(0).toString());
        assertTrue(held.getStackInSlot(10).is(Items.DIAMOND));
        assertEquals("Mine", held.getStackInSlot(10).getHoverName().getString());
        CompoundTag kept = held.getStackInSlot(44).get(DataComponents.CUSTOM_DATA).copyTag();
        assertEquals("gone:gem", kept.getString("lc_name"));
        assertEquals(stack(5001, 3, 7), kept.getCompound("lc_original"), "whole, for the day its mod is there");
        assertEquals(2, out.getOrDefault(DataComponents.DAMAGE, 0), "the mode");
    }

    @Test
    void anOlderBagsList() {
        CompoundTag bag = stack(5000, 1, 0), data = new CompoundTag(), coal = stack(263, 9, 0);
        coal.putByte("Slot", (byte) 3);
        ListTag items = new ListTag();
        items.add(coal);
        data.put("Items", items);
        bag.put("tag", data);
        assertEquals("9 minecraft:coal", read("Forestry:oldBagOfTest", bag).get(DataComponents.CONTAINER).getStackInSlot(3).toString());
    }

    @Test
    void whatIsNotKnownIsLeftAsItWas() {
        CompoundTag bag = stack(5000, 1, 0), data = new CompoundTag(), slots = new CompoundTag();
        slots.put("0", stack(31999, 1, 0)); // no item of that number
        data.put("Slots", slots);
        bag.put("tag", data);
        assertNull(read("Forestry:oldBagOfTest", bag));
        assertNull(read("Forestry:oldKindsOfTest", stack(5002, 1, 1)), "a kind without an item is not the first one");
        CompoundTag own = stack(5002, 1, 0), secret = new CompoundTag();
        secret.putInt("secret", 1);
        own.put("tag", secret);
        assertNull(read("Forestry:oldKindsOfTest", own));
        CompoundTag opened = stack(5002, 1, 0), inside = new CompoundTag(), one = new CompoundTag();
        inside.putInt("UID", 99);
        inside.put("Slots", new CompoundTag());
        opened.put("tag", inside);
        assertEquals("1 minecraft:apple", read("Forestry:oldKindsOfTest", opened).toString(), "opened once, and empty");
        one.put("0", stack(263, 1, 0));
        inside.put("Slots", one);
        assertNull(read("Forestry:oldKindsOfTest", opened), "something is in it");
    }

    @Test
    void kindsAndWear() {
        assertEquals("5 minecraft:bread", read("Forestry:oldKindsOfTest", stack(5002, 5, 2)).toString());
        assertEquals(30, read("Forestry:oldToolOfTest", stack(5003, 1, 30)).getDamageValue());
    }
}
