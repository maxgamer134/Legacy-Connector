package legacyconnector.v1_7_10.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import org.junit.jupiter.api.Test;

/** World.markTileEntityForRemoval of 1.7.10: told onChunkUnload and out of the ticking list with the next updateEntities, not before. */
class MarkedTiles1710Test {
    private static final class Unloading extends TileEntity {
        int unloads;

        @Override
        public void onChunkUnload() {
            unloads++;
        }
    }

    private static final class Bare extends World {
        boolean loaded = true;

        Bare() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override
        public boolean doChunksNearChunkExist(int x, int y, int z, int range) {
            assertEquals(17, range);
            return loaded;
        }
    }

    @Test
    void aMarkedTileEntityLeavesTheListAfterTheTick() {
        var world = new Bare();
        var tile = new Unloading();
        World.mcc$get$loadedTileEntityList(world).add(tile);
        world.markTileEntityForRemoval(tile);
        assertEquals(0, tile.unloads);
        assertTrue(World.mcc$get$loadedTileEntityList(world).contains(tile));
        world.updateEntities();
        assertEquals(1, tile.unloads);
        assertFalse(World.mcc$get$loadedTileEntityList(world).contains(tile));
        assertFalse(tile.isInvalid());
        world.updateEntities();
        assertEquals(1, tile.unloads);
    }

    @Test
    void lightIsNotCheckedBesideUnloadedChunks() {
        var world = new Bare();
        world.loaded = false;
        assertFalse(world.updateLightByType(EnumSkyBlock.Block, 1, 64, 1));
    }
}
