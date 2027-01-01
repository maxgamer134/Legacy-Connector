package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Cavern1122;
import testmod1122.PlainInventoryTile1122;

/** {@code PlayerInteractionManager.processRightClickBlock} for a spectator: the inventory of the tile entity, a chest's through its block. */
class SpectatorClicks1122Test {
    private static final BlockPos AT = new BlockPos(3, 60, 3);

    private static final class Room extends Cavern1122 {
        TileEntity tile;

        Room() {
            super(1);
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return pos.equals(AT) ? tile : null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theInventoryIsLookedInto() {
        var room = new Room();
        room.setBlockState(AT, Blocks.STONE.getDefaultState(), 2);
        room.tile = new PlainInventoryTile1122();
        assertSame(room.tile, SpectatorClicks1122.inventory(room, AT));
        room.tile = new TileEntity() {};
        assertNull(SpectatorClicks1122.inventory(room, AT), "nothing in it");
    }

    @Test
    void aChestUnderAStoneStaysShut() {
        var room = new Room();
        room.setBlockState(AT, Blocks.CHEST.getDefaultState(), 2);
        room.tile = new TileEntityChest();
        assertSame(room.tile, SpectatorClicks1122.inventory(room, AT));
        room.setBlockState(AT.up(), Blocks.STONE.getDefaultState(), 2);
        assertNull(SpectatorClicks1122.inventory(room, AT));
    }
}
