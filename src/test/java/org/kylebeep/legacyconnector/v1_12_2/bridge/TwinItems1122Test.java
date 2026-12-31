package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** The same pair in 1.12.2, where a block without an item had none: air, and the item of its name is no answer for it. */
@ExtendWith(NumberTablesReset.class)
class TwinItems1122Test {
    private final Numbers1122 lane = new Numbers1122(e -> {});
    private RegistryAsItWas blocks, items;
    private legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name;

    @BeforeEach
    void open() throws Exception {
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        lane.use(null, false);
        if (name != null) {
            Registries1122.ITEMS.remove(name);
            Registries1122.BLOCKS.remove(name);
        }
        items.restore();
        blocks.restore();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void eachIsItself(boolean blockFirst) {
        var id = ResourceLocation.fromNamespaceAndPath("twinitems1122", blockFirst ? "block" : "item");
        name = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.toString());
        Registry.register(BuiltInRegistries.BLOCK, id, new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.of()));
        var modern = Registry.register(BuiltInRegistries.ITEM, id, new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
        Block block = Block.getBlockFromName(id.toString());
        assertNotNull(block);
        if (blockFirst) assertSame(Items.AIR, Item.getItemFromBlock(block));
        Item item = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(modern)).getItem();
        assertSame(Items.AIR, Item.getItemFromBlock(block));
        assertFalse(item instanceof ItemBlock);

        for (int world = 0; world < 3; world++) {
            lane.use(world == 0 ? null : lane.build(Map.of(), world == 2), false);
            int number = Item.getIdFromItem(item), blocks = Block.getIdFromBlock(block);
            assertTrue(number > 0 && number <= Short.MAX_VALUE, world + ": " + number);
            assertSame(item, Item.getItemById(number), "world " + world);
            assertSame(block, Block.getBlockById(blocks), "world " + world);
            assertNotSame(item, Item.getItemById(blocks), "world " + world);
        }
    }
}
