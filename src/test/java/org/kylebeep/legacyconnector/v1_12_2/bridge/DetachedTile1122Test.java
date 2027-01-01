package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockContainer;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The tile entity a block gets while its chunk asks for its light and has none yet. */
class DetachedTile1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Lamp extends BlockContainer {
        private final boolean broken;
        Lamp(boolean broken) { super(Material.IRON); this.broken = broken; }
        @Override public TileEntity createNewTileEntity(World world, int meta) {
            if (broken) throw new IllegalStateException("no world");
            return new TileEntity() {};
        }
    }

    @Test
    void theBlockMakesItsOwnAtThatPlace() {
        var at = new BlockPos(3, 60, -5);
        var tile = WorldBridge1122.detached(new Lamp(false).getDefaultState(), null, at);
        assertNotNull(tile);
        assertEquals(at, tile.getPos());
    }

    @Test
    void aBlockWithoutOneOrThatFailsHasNone() {
        assertNull(WorldBridge1122.detached(new Block(Material.ROCK).getDefaultState(), null, new BlockPos(0, 0, 0)));
        assertNull(WorldBridge1122.detached(new Lamp(true).getDefaultState(), null, new BlockPos(0, 0, 0)));
        assertNull(WorldBridge1122.detached(null, null, new BlockPos(0, 0, 0)));
    }
}
