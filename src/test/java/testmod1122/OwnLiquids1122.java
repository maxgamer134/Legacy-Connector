package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;

/** A mod's liquid blocks that no Forge fluid names. */
public final class OwnLiquids1122 {
    private OwnLiquids1122() {}

    /** Stands still or flows by its level. */
    public static class Pond extends BlockLiquid {
        public Pond(Material material) {
            super(material);
        }
    }

    /** Flows one way, whatever is around it. */
    public static class River extends Pond {
        public River() {
            super(Material.WATER);
        }

        @Override
        public Vec3d getFlow(IBlockAccess world, BlockPos pos, IBlockState state) {
            return new Vec3d(0, 0, -1);
        }
    }

    /** Has a model of its own. */
    public static class Modelled extends Pond {
        public Modelled() {
            super(Material.WATER);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.MODEL;
        }
    }
}
