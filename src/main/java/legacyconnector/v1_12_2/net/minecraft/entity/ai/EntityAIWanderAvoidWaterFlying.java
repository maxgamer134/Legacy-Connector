package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** Flies onto trees near by, or to land when there is none. */
public class EntityAIWanderAvoidWaterFlying extends EntityAIWanderAvoidWater {
    public EntityAIWanderAvoidWaterFlying(EntityCreature creature, double speed) {
        super(creature, speed);
    }

    @Override
    protected Vec3d getPosition() {
        Vec3d to = null;
        if (entity.isInWater() || entity.isOverWater()) to = RandomPositionGenerator.getLandPos(entity, 15, 15);
        if (entity.getRNG().nextFloat() >= probability) to = getTreePos();
        return to == null ? super.getPosition() : to;
    }

    private Vec3d getTreePos() {
        var world = Entity.mcc$get$world(entity);
        double px = entity.mcc$x(), py = entity.mcc$y(), pz = entity.mcc$z();
        BlockPos own = new BlockPos(entity);
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (BlockPos at : BlockPos.MutableBlockPos.getAllInBoxMutable(MathHelper.floor(px - 3.0D), MathHelper.floor(py - 6.0D), MathHelper.floor(pz - 3.0D),
                MathHelper.floor(px + 3.0D), MathHelper.floor(py + 6.0D), MathHelper.floor(pz + 3.0D))) {
            if (own.equals(at)) continue;
            var block = world.getBlockState(below.setPos(at).move(EnumFacing.DOWN)).getBlock();
            if (!(block instanceof BlockLeaves || block == Blocks.LOG || block == Blocks.LOG2)) continue;
            if (world.isAirBlock(at) && world.isAirBlock(above.setPos(at).move(EnumFacing.UP))) return new Vec3d(at.getX(), at.getY(), at.getZ());
        }
        return null;
    }
}
