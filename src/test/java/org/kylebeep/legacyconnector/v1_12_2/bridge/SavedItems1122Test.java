package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.12.2 mod saves of any item (a machine's slots, a bag) is the same item when it reads it again. */
class SavedItems1122Test {
    private static org.kylebeep.legacyconnector.util.OpenItemRegistry items;
    private static Item foreign;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        items = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        foreign = Registry.register(BuiltInRegistries.ITEM, Identifier.fromNamespaceAndPath("testmod", "saved_items_foreign"), new Item(new Item.Properties()));
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static NBTTagCompound saved(Item item) {
        return Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item, 3)).writeToNBT(new NBTTagCompound());
    }

    private static net.minecraft.world.item.ItemStack read(NBTTagCompound tag) {
        return Stacks1122.toModern(new ItemStack(tag));
    }

    @Test
    void everyItemOfTheGameComesBack() {
        List<String> wrong = new ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (item == Items.AIR || !id.getNamespace().equals("minecraft")) continue;
            // another test's mod item stands for this one (ItemBridge1122.bindVariants) and is registered nowhere
            var shown = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item)).getItem().getRegistryName();
            if (!shown.getNamespace().equals("minecraft")) continue;
            var back = read(saved(item));
            if (back.getItem() != item || back.getCount() != 3) wrong.add(id.getPath() + " -> " + back);
        }
        assertEquals(List.of(), wrong);
    }

    /** Not only when saved: any stack a 1.12.2 machine holds is converted there and back. */
    @Test
    void todaysStoneSlabIsNotTheOldOne() {
        for (Item slab : List.of(Items.STONE_SLAB, Items.SMOOTH_STONE_SLAB, Items.COBBLESTONE_SLAB)) {
            assertSame(slab, Stacks1122.toModern(Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(slab))).getItem());
        }
    }

    @Test
    void anotherModsItemComesBackWithItsData() {
        var stack = new net.minecraft.world.item.ItemStack(foreign, 5);
        stack.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Mine"));
        NBTTagCompound tag = Stacks1122.fromModern(stack).writeToNBT(new NBTTagCompound());
        assertTrue(net.minecraft.world.item.ItemStack.matches(stack, read(tag)));
        // the reader of 1.8 to 1.10.2
        ItemStack old = new ItemStack((legacyconnector.v1_12_2.net.minecraft.item.Item) null);
        old.readFromNBT(tag);
        assertTrue(net.minecraft.world.item.ItemStack.matches(stack, Stacks1122.toModern(old)));
        // saved by an earlier build
        tag.removeTag(SavedItems1122.WAS);
        assertSame(foreign, read(tag).getItem());
    }

    @Test
    void whatAModWritesIntoTheTagCounts() {
        NBTTagCompound tag = saved(Items.STONE_STAIRS);
        assertEquals("minecraft:stone_stairs", tag.getString(SavedItems1122.WAS));
        tag.setString("id", "minecraft:diamond");
        assertSame(Items.DIAMOND, read(tag).getItem());
        // the same tag filled again with an item that needs no mark
        Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(Items.DIAMOND)).writeToNBT(tag);
        assertFalse(tag.hasKey(SavedItems1122.WAS));
        assertSame(Items.DIAMOND, read(tag).getItem());
    }
}
