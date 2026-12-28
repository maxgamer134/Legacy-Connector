package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.common.cache.LoadingCache;
import net.minecraft.util.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.portal.PortalForcer;
import net.minecraft.world.phys.Vec3;

/**
 * The portal arithmetic of 1.14 and 1.15, which 1.16 replaced by rectangles ({@code BlockUtil.FoundRectangle}): a portal is a pattern match with a front,
 * an entity remembers where in the portal it went in (a share of the width and of the height) and the front of that portal, and leaves the other portal at
 * the same shares, turned by the angle between the fronts.
 */
public final class Portals1152 {
    private Portals1152() {}

    /** {@code NetherPortalBlock.getPortalShape(level, pos)}: the portal the block belongs to, its front the side with fewer blocks before it; one block, facing north, where there is none. */
    public static BlockPattern.BlockPatternMatch portalShape(LevelReader level, BlockPos pos) {
        LoadingCache<BlockPos, BlockInWorld> cache = BlockPattern.createLevelCache(level, true);
        BlockState state = level.getBlockState(pos);
        Direction.Axis along = state.getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS).orElse(null);
        if (along == null) return new BlockPattern.BlockPatternMatch(pos, Direction.NORTH, Direction.UP, cache, 1, 1, 1);
        BlockUtil.FoundRectangle found = BlockUtil.getLargestRectangleAround(pos, along, 21, Direction.Axis.Y, 21, p -> level.getBlockState(p) == state);
        BlockPattern.BlockPatternMatch best = null;
        int fewest = Integer.MAX_VALUE;
        for (Direction.AxisDirection side : Direction.AxisDirection.values()) {
            BlockPattern.BlockPatternMatch match = match(found, along, side, cache);
            int blocks = 0;
            for (int x = 0; x < match.getWidth(); x++) {
                for (int y = 0; y < match.getHeight(); y++) {
                    if (!match.getBlock(x, y, 1).getState().isAir()) blocks++;
                }
            }
            if (blocks < fewest) {
                fewest = blocks;
                best = match;
            }
        }
        return best;
    }

    /** The rectangle seen from one side. The match's first corner is the top one its width runs away from, towards the front's counter-clockwise side. */
    static BlockPattern.BlockPatternMatch match(BlockUtil.FoundRectangle found, Direction.Axis along, Direction.AxisDirection side, LoadingCache<BlockPos, BlockInWorld> cache) {
        Direction front = Direction.fromAxisAndDirection(along == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, side);
        BlockPos corner = found.minCorner.above(found.axis2Size - 1);
        if (front.getClockWise().getAxisDirection() == Direction.AxisDirection.NEGATIVE) {
            corner = corner.relative(front.getCounterClockWise(), found.axis1Size - 1);
        }
        return new BlockPattern.BlockPatternMatch(corner, front, Direction.UP, cache, found.axis1Size, found.axis2Size, 1);
    }

    /** {@code match.getPortalOutput(front, pos, height, speed, width)}: the place in this portal at the shares an entity entered another one with. */
    public static LegacyPatternPortalInfo1152 output(BlockPattern.BlockPatternMatch match, Direction entered, BlockPos pos, double height, Vec3 speed, double width) {
        Direction front = match.getForwards();
        Direction right = front.getClockWise();
        BlockPos corner = match.getFrontTopLeft();
        double y = corner.getY() + 1 - height * match.getHeight();
        double across = (1.0 - width) * match.getWidth();
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        switch (right) {
            case NORTH -> z = corner.getZ() + 1 - across;
            case SOUTH -> z = corner.getZ() + across;
            case WEST -> x = corner.getX() + 1 - across;
            default -> x = corner.getX() + across;
        }
        Vec3 out;
        if (front.getOpposite() == entered) out = speed;
        else if (front == entered) out = new Vec3(-speed.x, speed.y, -speed.z);
        else if (front.getOpposite() == entered.getClockWise()) out = new Vec3(-speed.z, speed.y, speed.x);
        else out = new Vec3(speed.z, speed.y, -speed.x);
        int angle = (front.get2DDataValue() - entered.getOpposite().get2DDataValue()) * 90;
        return new LegacyPatternPortalInfo1152(new Vec3(x, y, z), out, angle);
    }

    /** {@code entity.getPortalEntranceOffset()}: the shares of the portal's width (x) and height (y) at which the entity stands in the portal it entered. */
    public static Vec3 entranceOffset(Entity entity) {
        BlockPos entrance = org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat.portalEntrancePos(entity);
        if (entrance == null) return null;
        // the entity may be in the other level by now, or in a mod's portal without an axis: the middle, on the ground
        if (!isPortal(entity, entrance)) return new Vec3(0.5, 1.0, 0.0);
        return offset(portalShape(entity.level(), entrance), entity.position());
    }

    private static boolean isPortal(Entity entity, BlockPos pos) {
        return entity.level().getBlockState(pos).hasProperty(BlockStateProperties.HORIZONTAL_AXIS);
    }

    static Vec3 offset(BlockPattern.BlockPatternMatch match, Vec3 at) {
        BlockPos corner = match.getFrontTopLeft();
        boolean alongZ = match.getForwards().getAxis() == Direction.Axis.X;
        double from = alongZ ? corner.getZ() : corner.getX();
        double here = (alongZ ? at.z : at.x) - (match.getForwards().getClockWise().getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 1 : 0);
        double width = Math.abs(Mth.inverseLerp(here, from, from - match.getWidth()));
        double height = Mth.inverseLerp(at.y - 1.0, corner.getY(), corner.getY() - match.getHeight());
        return new Vec3(width, height, 0.0);
    }

    /** {@code entity.getPortalEntranceForwards()}: the front of the portal the entity entered. */
    public static Direction entranceForwards(Entity entity) {
        BlockPos entrance = org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat.portalEntrancePos(entity);
        return entrance == null ? null : portalShape(entity.level(), entrance).getForwards();
    }

    /** {@code forcer.findPortal(pos, speed, front, width, height, player)}: the place in the closest nether portal within 128 blocks, null when there is none. */
    public static LegacyPatternPortalInfo1152 findPortal(PortalForcer forcer, BlockPos pos, Vec3 speed, Direction entered, double width, double height, boolean player) {
        return forcer.findClosestPortalPosition(pos, false, forcer.level.getWorldBorder())
                .map(found -> output(portalShape(forcer.level, found), entered, found, height, speed, width)).orElse(null);
    }

    /** {@code forcer.findAndMoveToPortal(entity, yaw)} (MCP {@code placeInPortal}): moves the entity into the closest portal, false when there is none. */
    public static boolean findAndMoveToPortal(PortalForcer forcer, Entity entity, float yaw) {
        Vec3 offset = entranceOffset(entity);
        Direction entered = entranceForwards(entity);
        // an entity that went through no portal had neither and made the search fail with an exception; the middle of the portal, straight on
        if (offset == null) offset = new Vec3(0.5, 1.0, 0.0);
        if (entered == null) entered = Direction.NORTH;
        LegacyPatternPortalInfo1152 info = findPortal(forcer, entity.blockPosition(), entity.getDeltaMovement(), entered, offset.x, offset.y, entity instanceof net.minecraft.world.entity.player.Player);
        if (info == null) return false;
        entity.setDeltaMovement(info.speed);
        entity.setYRot(yaw + info.angle);
        entity.snapTo(info.pos.x, info.pos.y, info.pos.z, entity.getYRot(), entity.getXRot());
        return true;
    }

    /** {@code forcer.createPortal(entity)} (MCP {@code makePortal}): a nether portal where the entity is. */
    public static boolean createPortal(PortalForcer forcer, Entity entity) {
        BlockPos entrance = org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat.portalEntrancePos(entity);
        Direction.Axis along = entrance == null ? Direction.Axis.X
                : entity.level().getBlockState(entrance).getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS).orElse(Direction.Axis.X);
        forcer.createPortal(entity.blockPosition(), along);
        return true;
    }
}
