package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;

/** A mod of today with a block that has no item, and an item of its own under the block's name. */
@ExtendWith(NumberTablesReset.class)
class TwinItems1710Test {
    enum First { BLOCK, BLOCK_BEFORE_THE_ITEM_IS_THERE, ITEM, NAME }

    private final Numbers1710 lane = new Numbers1710(e -> {});
    private RegistryAsItWas blocks, items;

    @BeforeEach
    void open() throws Exception {
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        lane.use(null, false);
        items.restore();
        blocks.restore();
    }

    private static Item wrapper(net.minecraft.world.item.Item modern) {
        return ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(modern)).getItem();
    }

    private static net.minecraft.world.item.Item modern(Item item) {
        return ItemStack.mcc$toModern(new ItemStack(item)).getItem();
    }

    @ParameterizedTest
    @EnumSource(names = {"BLOCK", "ITEM"})
    void anItemThatPlacesAnotherBlockIsNotThisOnes(First first) {
        var id = ResourceLocation.fromNamespaceAndPath("twinitems1710", "other_" + first.name().toLowerCase(Locale.ROOT));
        var modernBlock = Registry.register(BuiltInRegistries.BLOCK, id, new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.of()));
        var placed = Registry.register(BuiltInRegistries.BLOCK, id.withSuffix("_placed"), new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.of()));
        var modern = Registry.register(BuiltInRegistries.ITEM, id,
                new net.minecraft.world.item.BlockItem(placed, new net.minecraft.world.item.Item.Properties()));
        Block block = BlockBridge.legacyBlock(modernBlock.defaultBlockState());
        if (first == First.BLOCK) ItemBridge.fromBlock(block);
        Item item = wrapper(modern), ofBlock = ItemBridge.fromBlock(block);
        assertNotSame(item, ofBlock);
        assertSame(block, assertInstanceOf(ItemBlock.class, ofBlock).mcc$block());
        assertSame(BlockBridge.legacyBlock(placed.defaultBlockState()), assertInstanceOf(ItemBlock.class, item).mcc$block());
        assertSame(item, ItemBridge.byName(id.toString()));
        assertSame(item, Item.getItemById(Item.getIdFromItem(item)));
        assertSame(ofBlock, Item.getItemById(Item.getIdFromItem(ofBlock)));
    }

    @ParameterizedTest
    @EnumSource
    void eachIsItself(First first) {
        var id = ResourceLocation.fromNamespaceAndPath("twinitems1710", first.name().toLowerCase(Locale.ROOT));
        var modernBlock = Registry.register(BuiltInRegistries.BLOCK, id, new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.of()));
        Block block = BlockBridge.legacyBlock(modernBlock.defaultBlockState());
        if (first == First.BLOCK_BEFORE_THE_ITEM_IS_THERE) ItemBridge.fromBlock(block);
        var modern = Registry.register(BuiltInRegistries.ITEM, id, new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
        if (first == First.BLOCK) ItemBridge.fromBlock(block);

        Item item = first == First.NAME ? ItemBridge.byName(id.toString()) : wrapper(modern);
        Item ofBlock = ItemBridge.fromBlock(block);
        assertFalse(item instanceof ItemBlock, "the item places nothing");
        assertInstanceOf(ItemBlock.class, ofBlock);
        assertSame(item, wrapper(modern));
        assertSame(item, ItemBridge.byName(id.toString()));
        assertSame(modern, modern(item));

        for (int world = 0; world < 3; world++) {
            lane.use(world == 0 ? null : lane.build(Map.of(), world == 2), false);
            int number = Item.getIdFromItem(item), blocks = Item.getIdFromItem(ofBlock);
            assertTrue(number > 0 && number <= Short.MAX_VALUE, world + ": " + number);
            assertEquals(Block.getIdFromBlock(block), blocks, "world " + world);
            assertNotEquals(number, blocks);
            assertSame(item, Item.getItemById(number), "world " + world);
            assertSame(item, Item.getItemById((short) number), "world " + world);
            assertSame(ofBlock, Item.getItemById(blocks), "world " + world);
            assertSame(net.minecraft.world.item.Items.AIR, modern(Item.getItemById(blocks)), "the block has no item today, world " + world);

            NBTTagCompound saved = new NBTTagCompound();
            new ItemStack(item, 3).writeToNBT(saved);
            assertSame(item, ItemStack.loadItemStackFromNBT(saved).getItem(), "world " + world);
            saved.setShort("id", (short) blocks);
            assertSame(item, ItemStack.loadItemStackFromNBT(saved).getItem(), "a stack saved with the block's number, world " + world);
        }
    }
}
