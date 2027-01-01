package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** 1.12.2's {@code TileEntityHopper.getInventoryAtPosition}. */
class InventoryAtAPlace1122Test {
    private static final BlockPos LEFT = new BlockPos(1, 64, 1);

    @BeforeAll
    static void game() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    /** A chest facing north with a diamond, and one beside it with a stick. */
    private static BlocksLevel chests(ChestType first) throws ReflectiveOperationException {
        BlockState state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, first);
        BlockPos beside = LEFT.relative(first == ChestType.SINGLE ? Direction.EAST : ChestBlock.getConnectedDirection(state));
        BlockState other = state.setValue(ChestBlock.TYPE, first.getOpposite());
        Map<BlockPos, BlockEntity> tiles = new HashMap<>();
        var level = BlocksLevel.of(new HashMap<>(Map.of(LEFT, state, beside, other))).withWorldData().withServer();
        level.madeTiles = tiles;
        level.entities = new java.util.ArrayList<>();
        var one = new ChestBlockEntity(LEFT, state);
        one.setItem(0, new ItemStack(Items.DIAMOND));
        var two = new ChestBlockEntity(beside, other);
        two.setItem(0, new ItemStack(Items.STICK));
        one.setLevel(level);
        two.setLevel(level);
        tiles.put(LEFT, one);
        tiles.put(beside, two);
        return level;
    }

    @Test
    void aDoubleChestIsOneInventory() throws ReflectiveOperationException {
        var world = WorldBridge1122.wrap(chests(ChestType.LEFT));
        var found = TileEntityHopper.getInventoryAtPosition(world, 1.5D, 64.5D, 1.5D);
        assertEquals(54, found.getSizeInventory());
    }

    @Test
    void twoSingleChestsStayTwo() throws ReflectiveOperationException {
        var world = WorldBridge1122.wrap(chests(ChestType.SINGLE));
        var found = TileEntityHopper.getInventoryAtPosition(world, 1.5D, 64.5D, 1.5D);
        assertEquals(27, found.getSizeInventory());
    }

    @Test
    void onlyTheHalvesAreJoined() throws ReflectiveOperationException {
        BlockState left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
        var level = BlocksLevel.of(Map.of(LEFT, left));
        var at = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(1, 64, 1);
        BlockPos half = LEFT.relative(ChestBlock.getConnectedDirection(left)), away = LEFT.relative(ChestBlock.getConnectedDirection(left).getOpposite());
        assertTrue(BlockChest.mcc$joined(level, at, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(half.getX(), half.getY(), half.getZ())));
        assertFalse(BlockChest.mcc$joined(level, at, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(away.getX(), away.getY(), away.getZ())));
    }

    /** A mod's own cart. */
    public static class Wagon extends legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartChest {
        public Wagon(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }
    }

    @Test
    void aModsOwnCartIsAnInventory() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var wagon = HostedMob1122.thing(Wagon.class, level);
        assertTrue(legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.HAS_INVENTORY.apply(wagon));
        wagon.mcc$entity.discard();
        assertFalse(legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.HAS_INVENTORY.apply(wagon));
    }

    @Test
    void nothingThereIsNull() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        level.entities = new java.util.ArrayList<>();
        assertNull(TileEntityHopper.getInventoryAtPosition(WorldBridge1122.wrap(level), 1.5D, 64.5D, 1.5D));
    }
}
