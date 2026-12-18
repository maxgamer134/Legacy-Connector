package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 TNT minecart (a view ignites and counts down as the modern one). */
public class EntityMinecartTNT extends EntityMinecart {
    public EntityMinecartTNT(World world) {
        super(world);
    }

    public EntityMinecartTNT(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    protected EntityMinecartTNT(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    @Override
    public Type getType() {
        return Type.TNT;
    }

    /** 1.12's countdown field (a hosted cart counts it itself; a view reads the modern cart's fuse). */

    public static int mcc$get$minecartTNTFuse(EntityMinecartTNT c) {
        return c.getFuseTicks();
    }

    public static void mcc$set$minecartTNTFuse(EntityMinecartTNT c, int v) {
        c.mcc$fuse = v;
    }

    private int mcc$fuse = -1;

    public void ignite() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartTNT t && !mcc$hosted()) t.primeFuse();
        else mcc$fuse = 80;
    }

    public int getFuseTicks() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartTNT t && !mcc$hosted()) return t.getFuse();
        return mcc$fuse;
    }

    public boolean isIgnited() {
        if (mcc$entity instanceof net.minecraft.world.entity.vehicle.MinecartTNT t && !mcc$hosted()) return t.isPrimed();
        return mcc$fuse > -1;
    }

    /** 1.12: a lit cart does not resist on or under a rail. */
    @Override
    public float getExplosionResistance(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return !isIgnited() || !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)
                && !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(world, pos.up()) ? super.getExplosionResistance(explosion, world, pos, state) : 0.0F;
    }

    /** 1.12: a lit cart leaves rails (and the block under one) standing. */
    @Override
    public boolean canExplosionDestroyBlock(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, float power) {
        return !isIgnited() || !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state)
                && !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(world, pos.up()) ? super.canExplosionDestroyBlock(explosion, world, pos, state, power) : false;
    }
}
