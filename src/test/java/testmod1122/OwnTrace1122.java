package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** A mod's block with a trace of its own. */
public final class OwnTrace1122 {
    private OwnTrace1122() {}

    /** Hit from the south only, as a panel that lets everything through the other way; the hit names a part. */
    public static class OneWay extends Block {
        public RayTraceResult last;

        public OneWay() {
            super(Material.ROCK);
        }

        @Override
        public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
            last = end.z < start.z ? rayTrace(pos, start, end, new AxisAlignedBB(0, 0, 0, 1, 1, 0.5)) : null;
            if (last != null) last.subHit = 4;
            return last;
        }
    }
}
