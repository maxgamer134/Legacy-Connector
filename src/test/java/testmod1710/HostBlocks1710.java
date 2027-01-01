package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;

/** Mod blocks (outside the layer's packages) for BlockHooks1710Test. */
public final class HostBlocks1710 {
    private HostBlocks1710() {}

    public static class Plain extends Block {
        public Plain() {
            super(Material.rock);
        }
    }

    /** A bed and no normal cube, though it looks like one. */
    public static class SleepingBag extends Plain {
        public Boolean occupied;

        @Override
        public boolean isBed(IBlockAccess world, int x, int y, int z, EntityLivingBase player) {
            return true;
        }

        @Override
        public int getBedDirection(IBlockAccess world, int x, int y, int z) {
            return 3;
        }

        @Override
        public ChunkCoordinates getBedSpawnPosition(IBlockAccess world, int x, int y, int z, EntityPlayer player) {
            return new ChunkCoordinates(x + 2, y, z);
        }

        @Override
        public void setBedOccupied(IBlockAccess world, int x, int y, int z, EntityPlayer player, boolean occupied) {
            this.occupied = occupied;
        }

        @Override
        public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
            return y > 0;
        }
    }

    /** Gives power, and is a normal cube by position all the same. */
    public static class PowerStorage extends Plain {
        @Override
        public boolean canProvidePower() {
            return true;
        }

        @Override
        public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
            return true;
        }
    }

    /** Burns only from above, and says so to Forge alone: no number of the fire's table. */
    public static class Thatch extends Plain {
        @Override
        public boolean isFlammable(IBlockAccess world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
            return face == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
        }
    }

    /** The same in the shape of Forge 1.6.4, which brought the metadata. */
    public static class OldThatch extends Plain {
        @Override
        public boolean isFlammable(IBlockAccess world, int x, int y, int z, int metadata, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
            return metadata == 0 && face == legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
        }
    }

    /** A small box on a block that says nothing else about its shape. */
    public static class SmallBox extends Block {
        public SmallBox() {
            super(Material.rock);
            setBlockBounds(0.25F, 0, 0.25F, 0.75F, 0.75F, 0.75F);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    /** Drawn as a normal block, of a material one walks through. */
    public static class Weed extends Block {
        public Weed() {
            super(Material.plants);
        }
    }

    /** The same block, which says it is no full cube. */
    public static class SmallNoCube extends SmallBox {
        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }
    }
}
