package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockBush;
import legacyconnector.v1_7_10.net.minecraft.block.BlockCactus;
import legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** A 1.7.10 mod's plants, soils and tile blocks, each answering only one of the game's questions itself. */
public final class LostKinds1710 {
    private LostKinds1710() {}

    public static class Bush extends BlockBush {
        public Bush() {
            super(Material.plants);
        }
    }

    /** Stays wherever it says, not where its soil says. */
    public static class Choosy extends Bush {
        public boolean stays;

        @Override
        public boolean canBlockStay(World world, int x, int y, int z) {
            return stays;
        }
    }

    public static class NetherPlant extends Bush {
        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Nether;
        }
    }

    public static class Cactus extends BlockCactus {
        public Cactus() {
            super();
        }
    }

    public static class Soil extends Block {
        public Soil() {
            super(Material.rock);
        }

        @Override
        public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection direction, IPlantable plantable) {
            return true;
        }
    }

    public static class Plain extends Block {
        public Plain() {
            super(Material.rock);
        }
    }

    /** Says it has a tile entity by the form with metadata only. */
    public static class ByMeta extends Plain {
        @Override
        public boolean hasTileEntity(int metadata) {
            return true;
        }
    }

    public static class Provider extends Plain implements ITileEntityProvider {
        @Override
        public TileEntity createNewTileEntity(World world, int metadata) {
            return null;
        }
    }
}
