package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.items.VanillaInventoryCodeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import testmod1122.HandlerAndInventory;

/** Forge's {@code VanillaInventoryCodeHooks.insertHook}: what a hopper does when the item handler in front of it takes nothing. */
class HopperPush1122Test {
    private static final BlockPos TARGET = new BlockPos(1, 64, 1);

    @BeforeAll
    static void game() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    private static SimpleContainer hopper(int bread) {
        var hopper = new SimpleContainer(5);
        hopper.setItem(2, new ItemStack(Items.BREAD, bread));
        return hopper;
    }

    @Test
    void aRefusedItemGoesIntoTheInventory() {
        var tile = new HandlerAndInventory();
        var hopper = hopper(3);
        assertTrue(HopperPush1122.push(hopper, tile, Direction.UP, ""));
        assertEquals(2, hopper.getItem(2).getCount());
        assertEquals(1, tile.getStackInSlot(1).getCount(), "the slot its top names");
        assertTrue(tile.getStackInSlot(0).isEmpty());
        assertEquals(2, tile.marked);
        assertTrue(HopperPush1122.push(hopper, tile, Direction.UP, "1.11.2"));
        assertEquals(2, tile.getStackInSlot(1).getCount());
    }

    @Test
    void theInventorysOwnRulesHold() {
        var tile = new HandlerAndInventory();
        var hopper = hopper(1);
        assertFalse(HopperPush1122.push(hopper, tile, Direction.NORTH, ""), "no slot for that side");
        tile.inventoryTakes = false;
        assertFalse(HopperPush1122.push(hopper, tile, Direction.UP, ""));
        assertTrue(hopper.getItem(2).is(Items.BREAD), "the item stays in the hopper");
        assertEquals(1, hopper.getItem(2).getCount());
        assertEquals(0, tile.marked);
    }

    /** 1.8.9's to 1.10.2's insertHook answered true whenever there was a handler, so the hopper never came to the inventory. */
    @Test
    void upTo1102TheHandlerDecides() {
        var tile = new HandlerAndInventory();
        var hopper = hopper(3);
        for (String source : new String[] {"1.8", "1.8.9", "1.9", "1.9.4", "1.10", "1.10.2"}) assertFalse(HopperPush1122.push(hopper, tile, Direction.UP, source), source);
        assertEquals(3, hopper.getItem(2).getCount());
        assertTrue(tile.isEmpty());
    }

    @Test
    void withoutAHandlerTheInventoryWasAskedBefore() {
        var tile = new HandlerAndInventory();
        tile.handled.clear();
        assertFalse(HopperPush1122.push(hopper(3), tile, Direction.UP, ""));
        assertTrue(tile.isEmpty());
    }

    /** A mod's hopper above the tile entity, both in one world. */
    private static HandlerAndInventory.Hopper above(HandlerAndInventory tile) throws ReflectiveOperationException {
        Map<BlockPos, BlockEntity> tiles = new HashMap<>();
        var chest = Blocks.CHEST.defaultBlockState();
        var level = BlocksLevel.of(new HashMap<>(Map.of(TARGET, chest))).withWorldData().withServer();
        level.madeTiles = tiles;
        level.entities = new java.util.ArrayList<>();
        var host = new ChestBlockEntity(TARGET, chest);
        host.setLevel(level);
        tiles.put(TARGET, host);
        TileViews1122.adopt(host, tile);
        var hopper = new HandlerAndInventory.Hopper();
        hopper.setWorld(WorldBridge1122.wrap(level));
        hopper.setPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 65, 1));
        hopper.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.BREAD, 3)));
        return hopper;
    }

    @Test
    void aModsHopperAsksTheHandlerFirst() throws ReflectiveOperationException {
        var tile = new HandlerAndInventory();
        tile.handlerTakes = true;
        var hopper = above(tile);
        assertTrue(hopper.moveItems());
        assertEquals(1, tile.handler.getStackInSlot(0).getCount());
        assertTrue(tile.isEmpty(), "nothing went beside it");
        assertEquals(2, hopper.getStackInSlot(0).getCount());
    }

    @Test
    void aModsHopperGoesOnToTheInventory() throws ReflectiveOperationException {
        var tile = new HandlerAndInventory();
        var hopper = above(tile);
        assertFalse(VanillaInventoryCodeHooks.insertHook(hopper));
        assertEquals(3, hopper.getStackInSlot(0).getCount());
        assertTrue(hopper.moveItems());
        assertEquals(1, tile.getStackInSlot(1).getCount());
        assertEquals(2, hopper.getStackInSlot(0).getCount());
    }

    @Test
    void theFormUpTo1102AnswersTrueForAnyHandler() throws ReflectiveOperationException {
        var tile = new HandlerAndInventory();
        var hopper = above(tile);
        assertTrue(VanillaInventoryCodeHooks.insertHook(hopper, EnumFacing.DOWN));
        assertEquals(3, hopper.getStackInSlot(0).getCount(), "nothing moved");
        tile.handlerTakes = true;
        assertTrue(VanillaInventoryCodeHooks.insertHook(hopper, EnumFacing.DOWN));
        assertEquals(1, tile.handler.getStackInSlot(0).getCount());
        tile.handled.clear();
        assertFalse(VanillaInventoryCodeHooks.insertHook(hopper, EnumFacing.DOWN));
    }

    /** Taking out went by the handler alone when there was one: an empty handler above gives nothing, whatever the inventory beside it holds. */
    @Test
    void aModsHopperTakesFromTheHandlerAlone() throws ReflectiveOperationException {
        var tile = new HandlerAndInventory();
        tile.held.setInventorySlotContents(1, Stacks1122.fromModern(new ItemStack(Items.APPLE)));
        var hopper = above(tile);
        hopper.clear();
        hopper.setPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 63, 1));
        assertFalse(hopper.moveItems());
        assertEquals(1, tile.getStackInSlot(1).getCount());
        tile.handler.setStackInSlot(0, Stacks1122.fromModern(new ItemStack(Items.BREAD, 2)));
        assertTrue(hopper.moveItems());
        assertEquals(1, hopper.getStackInSlot(0).getCount());
        assertEquals(1, tile.handler.getStackInSlot(0).getCount());
    }

    /** The place the mixin changes: the hopper of the game asks the item handler first, once. */
    @Test
    void theGamesHopperAsksWhereTheMixinWaits() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = HopperBlockEntity.class.getResourceAsStream("HopperBlockEntity.class")) {
            new ClassReader(in).accept(node, 0);
        }
        int found = 0;
        for (var m : node.methods) {
            if (!m.name.equals("ejectItems")) continue;
            assertEquals("(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z", m.desc);
            for (var in : m.instructions) {
                if (in instanceof MethodInsnNode call && call.owner.equals("net/neoforged/neoforge/items/VanillaInventoryCodeHooks") && call.name.equals("insertHook")
                        && call.desc.equals("(Lnet/minecraft/world/level/block/entity/HopperBlockEntity;)Z")) found++;
            }
        }
        assertEquals(1, found);
    }
}
