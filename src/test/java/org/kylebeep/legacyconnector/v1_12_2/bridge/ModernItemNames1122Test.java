package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** Forge 1.12.2's item registry finds the item of every mod by its name. */
@ExtendWith(NumberTablesReset.class)
class ModernItemNames1122Test {
    private static final ResourceLocation NAME = new ResourceLocation("modernitemnames", "gear");
    private RegistryAsItWas items;

    @BeforeEach
    void open() throws Exception {
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        Registries1122.ITEMS.remove(NAME);
        items.restore();
    }

    private static net.minecraft.world.item.Item register() {
        return Registry.register(BuiltInRegistries.ITEM, net.minecraft.resources.ResourceLocation.parse(NAME.toString()),
                new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
    }

    private static Item ofStack(net.minecraft.world.item.Item modern) {
        return Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(modern)).getItem();
    }

    @Test
    void theNameFindsWhatAStackHolds() {
        assertNull(Item.getByNameOrId(NAME.toString()), "nobody has it yet");
        var modern = register();
        Item byName = Item.getByNameOrId(NAME.toString());
        assertNotNull(byName);
        assertSame(byName, ofStack(modern));
        assertSame(byName, Item.REGISTRY.getObject(NAME));
        assertTrue(Item.REGISTRY.containsKey(NAME));
        assertEquals(NAME, byName.getRegistryName());
        assertSame(byName, Item.getItemById(Item.getIdFromItem(byName)));
        assertSame(modern, Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(byName)).getItem());
    }

    @Test
    void theListStaysAsItWas() {
        var before = listedOfMods();
        register();
        Item byName = Item.getByNameOrId(NAME.toString());
        assertNotNull(byName);
        assertEquals(before, listedOfMods());
        for (Item listed : Item.REGISTRY) assertNotSame(byName, listed);
    }

    /** The first lookup brings the game's own items in, whoever asks. */
    private static java.util.List<Item> listedOfMods() {
        return Registries1122.ITEMS.getValuesCollection().stream().filter(i -> !"minecraft".equals(i.getRegistryName().getNamespace())).toList();
    }

    @Test
    void itIsTheItemOfItsBlock() throws Exception {
        var blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        var placed = new java.util.ArrayList<net.minecraft.world.level.block.Block>();
        try {
            for (boolean blockFirst : new boolean[] {true, false}) {
                var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("modernitemnames", blockFirst ? "crate" : "chute");
                var block = Registry.register(BuiltInRegistries.BLOCK, id,
                        new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()));
                var modern = Registry.register(BuiltInRegistries.ITEM, id,
                        new net.minecraft.world.item.BlockItem(block, new net.minecraft.world.item.Item.Properties()));
                net.minecraft.world.item.Item.BY_BLOCK.put(block, modern); // as the loader does
                placed.add(block);
                var legacy = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(id.toString());
                assertNotNull(legacy);
                Item first = blockFirst ? Item.getItemFromBlock(legacy) : Item.getByNameOrId(id.toString());
                assertSame(modern, first.mcc$vanillaModern);
                assertSame(first, blockFirst ? Item.getByNameOrId(id.toString()) : Item.getItemFromBlock(legacy));
                assertSame(first, Item.getByNameOrId(id.toString()), "once more, from memory");
            }
        } finally {
            net.minecraft.world.item.Item.BY_BLOCK.keySet().removeAll(placed);
            for (String path : new String[] {"crate", "chute"}) {
                Registries1122.ITEMS.remove(new ResourceLocation("modernitemnames", path));
                Registries1122.BLOCKS.remove(new ResourceLocation("modernitemnames", path));
            }
            blocks.restore();
        }
    }

    @Test
    void alsoAfterAStackWasSeen() {
        Item item = ofStack(register());
        assertSame(item, Item.getByNameOrId(NAME.toString()));
        assertNull(Item.getByNameOrId("modernitemnames:other"));
    }
}
