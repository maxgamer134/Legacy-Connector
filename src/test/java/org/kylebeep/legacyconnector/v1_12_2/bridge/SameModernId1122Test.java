package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;

/** Two legacy items whose names, or whose subtype numbers, make one modern id both exist, and the first keeps the id. */
class SameModernId1122Test {
    static class Kinds extends Item {
        private final int kinds;

        Kinds(int kinds) {
            this.kinds = kinds;
            setHasSubtypes(true);
        }

        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> list) {
            for (int meta = 0; meta < kinds; meta++) list.add(new ItemStack(this, 1, meta));
        }
    }

    private static OpenItemRegistry items;
    private static boolean blocksWereFrozen;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        items = OpenItemRegistry.open();
        var blocks = (MappedRegistry<net.minecraft.world.level.block.Block>) BuiltInRegistries.BLOCK;
        blocksWereFrozen = blocks.unregisteredIntrusiveHolders == null;
        blocks.unfreeze();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterAll
    static void close() throws Exception {
        var blocks = (MappedRegistry<net.minecraft.world.level.block.Block>) BuiltInRegistries.BLOCK;
        if (blocksWereFrozen) {
            blocks.unregisteredIntrusiveHolders.clear();
            blocks.freeze();
        }
        if (items != null) items.restore();
    }

    private static <T extends Item> T register(T item, String path) {
        item.setRegistryName(new ResourceLocation("sameid1122", path));
        Registries1122.ITEMS.register(item);
        return item;
    }

    private static String id(Item item, int meta) {
        var modern = ItemBridge1122.modern(item, meta);
        assertSame(modern, ItemBridge1122.variants(item).get(meta), "the item has its own modern item");
        return BuiltInRegistries.ITEM.getKey(modern).toString();
    }

    /** {@code a/b} and {@code a_b} are two names in 1.12 and one path here. */
    @Test
    void itemsWhoseNamesMakeOnePathBothExist() {
        Item first = register(new Item(), "gear/small"), second = register(new Item(), "gear_small");
        assertEquals("sameid1122:gear_small", id(first, 0));
        assertEquals("sameid1122:gear_small_lc2", id(second, 0));
    }

    @Test
    void anItemNamedLikeAnEarlierSubtypeGetsItsOwnId() {
        Item kinds = register(new Kinds(2), "cell"), named = register(new Item(), "cell_1");
        assertEquals("sameid1122:cell_1", id(kinds, 1));
        assertEquals("sameid1122:cell_1_lc2", id(named, 0));
    }

    /** The second item's numbered kinds had ids of their own before: they keep them, and the kind that had none takes the next free one. */
    @Test
    void theOtherKindsKeepTheirNumbers() {
        Item first = register(new Item(), "dust/fine"), second = register(new Kinds(3), "dust_fine");
        assertEquals("sameid1122:dust_fine", id(first, 0));
        assertEquals("sameid1122:dust_fine_1", id(second, 1));
        assertEquals("sameid1122:dust_fine_2", id(second, 2));
        assertEquals("sameid1122:dust_fine_lc2", id(second, 0));
    }

    /** Kinds with a name each. */
    static class Named extends Kinds {
        private final String[] names;

        Named(String... names) {
            super(names.length);
            this.names = names;
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return "item." + names[Math.min(stack.getMetadata(), names.length - 1)];
        }
    }

    /** The kinds of the second item had the first one's names. */
    @Test
    void theKindsOfTheSecondItemHaveTheirOwnNames() {
        Item first = register(new Named("red_plate", "blue_plate", "green_plate"), "plate/thin");
        Item second = register(new Named("iron_disc", "gold_disc", "tin_disc", "lead_disc"), "plate_thin");
        assertEquals("sameid1122:plate_thin", id(first, 0));
        assertEquals("sameid1122:blue_plate", id(first, 1));
        assertEquals("sameid1122:green_plate", id(first, 2));
        assertEquals("sameid1122:plate_thin_lc2", id(second, 0));
        assertEquals("sameid1122:plate_thin_lc2_gold_disc", id(second, 1));
        assertEquals("sameid1122:plate_thin_lc2_tin_disc", id(second, 2));
        assertEquals("sameid1122:lead_disc", id(second, 3), "a kind the first does not have was registered before: its id stays");
    }

    @Test
    void theKindsOfTheSecondItemWithoutNamesHaveTheirOwnNumbers() {
        Item first = register(new Kinds(2), "bowl/a"), second = register(new Kinds(3), "bowl_a");
        assertEquals("sameid1122:bowl_a_1", id(first, 1));
        assertEquals("sameid1122:bowl_a_lc2", id(second, 0));
        assertEquals("sameid1122:bowl_a_lc2_1", id(second, 1));
        assertEquals("sameid1122:bowl_a_2", id(second, 2));
    }

    @Test
    void anIdThatABlockHasIsNotHandedToTheSecondItem() throws Exception {
        var block = net.minecraft.core.Registry.register(BuiltInRegistries.BLOCK, net.minecraft.resources.ResourceLocation.parse("sameid1122:ore_x_lc2"),
                new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()));
        try {
            register(new Item(), "ore/x");
            Item second = register(new Item(), "ore_x");
            assertEquals("sameid1122:ore_x_lc3", id(second, 0));
        } finally {
            forget(block);
        }
    }

    /** Takes the block registered last out again: tests that go through every block of the game share this JVM. */
    private static void forget(net.minecraft.world.level.block.Block block) throws ReflectiveOperationException {
        var key = BuiltInRegistries.BLOCK.getResourceKey(block).orElseThrow();
        var byId = (java.util.List<?>) table("byId");
        assertSame(block, ((net.minecraft.core.Holder<?>) byId.get(byId.size() - 1)).value(), "the block registered last");
        byId.remove(byId.size() - 1);
        ((java.util.Map<?, ?>) table("toId")).remove(block);
        ((java.util.Map<?, ?>) table("byLocation")).remove(key.location());
        ((java.util.Map<?, ?>) table("byKey")).remove(key);
        ((java.util.Map<?, ?>) table("byValue")).remove(block);
        ((java.util.Map<?, ?>) table("registrationInfos")).remove(key);
        assertEquals(false, BuiltInRegistries.BLOCK.containsKey(key));
    }

    private static Object table(String name) throws ReflectiveOperationException {
        var field = MappedRegistry.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(BuiltInRegistries.BLOCK);
    }
}
