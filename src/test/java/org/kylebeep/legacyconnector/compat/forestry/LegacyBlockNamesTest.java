package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** A mod asks for Forestry 4's blocks by name; blocks the old game did not have stand in for Forestry CE's here. */
class LegacyBlockNamesTest {
    static { GameForTests.boot(); } // the map below reads the game's blocks

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Map<String, net.minecraft.world.level.block.Block> modern = Map.of("forestry:bottler", Blocks.LODESTONE, "forestry:carpenter", Blocks.RESPAWN_ANCHOR,
                "forestry:centrifuge", Blocks.CRYING_OBSIDIAN, "forestry:tin_ore", Blocks.ANCIENT_DEBRIS, "forestry:apatite_ore", Blocks.GILDED_BLACKSTONE,
                "minecraft:copper_ore", Blocks.COPPER_ORE, "forestry:forest_hive", Blocks.SHROOMLIGHT);
        assertEquals(3, LegacyBlockNames.install(id -> modern.get(id.toString())));
    }

    @Test
    void aNameAndItsMetadataPlaceTheBlock() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        assertNotNull(factory);
        assertSame(Blocks.LODESTONE, BlockBridge.toModern(factory, 0).getBlock());
        assertSame(Blocks.RESPAWN_ANCHOR, BlockBridge.toModern(factory, 1).getBlock());
        assertSame(Blocks.SHROOMLIGHT, BlockBridge.toModern(GameRegistry.findBlock("Forestry", "beehives"), 1).getBlock());
        assertEquals("Forestry:factory", GameRegistry.findUniqueIdentifierFor(factory).toString());
    }

    @Test
    void thePlacedBlockReadsAsTheOldOne() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        var placed = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        assertSame(factory, BlockBridge.legacyBlock(placed));
        assertEquals(2, BlockBridge.legacyMeta(placed));
        // whatever else the modern block's state says (here its charge)
        assertEquals(1, BlockBridge.legacyMeta(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE, 2)));
    }

    @Test
    void itsStacksAreTheModernItems() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        Item item = GameRegistry.findItem("Forestry", "factory");
        assertSame(item, Item.getItemFromBlock(factory));
        assertSame(factory, Block.getBlockFromItem(item));
        var modern = ItemStack.mcc$toModern(new ItemStack(factory, 3, 1));
        assertEquals("3 minecraft:respawn_anchor", modern.toString());
        ItemStack back = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Blocks.CRYING_OBSIDIAN));
        assertSame(item, back.getItem());
        assertEquals(2, back.getItemDamage());
    }

    /** Copper ore is the game's own now: Forestry's name gives it, and it stays copper ore to everybody else. */
    @Test
    void theGamesOwnBlockKeepsItsName() {
        Block resources = GameRegistry.findBlock("Forestry", "resources");
        assertSame(Blocks.COPPER_ORE, BlockBridge.toModern(resources, 1).getBlock());
        assertEquals("1 minecraft:copper_ore", ItemStack.mcc$toModern(new ItemStack(resources, 1, 1)).toString());
        assertNotSame(resources, BlockBridge.legacyBlock(Blocks.COPPER_ORE.defaultBlockState()));
        assertNotSame(GameRegistry.findItem("Forestry", "resources"), ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Blocks.COPPER_ORE)).getItem());
        assertEquals(2, BlockBridge.legacyMeta(Blocks.ANCIENT_DEBRIS.defaultBlockState()));
    }
}
