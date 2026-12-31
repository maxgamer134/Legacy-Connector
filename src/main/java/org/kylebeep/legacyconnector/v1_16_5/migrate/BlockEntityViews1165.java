package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * How far away a block entity is drawn. Until 1.16.5 the block entity said it ({@code getViewDistance()}: 64 blocks; until 1.15.2 MCP
 * {@code getMaxRenderDistanceSquared()}: 4096), since 1.17 its renderer does, so a mod's beam or large machine vanished at 64 blocks. Block entity classes
 * that override the method are marked (mc-bridges.tsv of both stages) and {@link BlockEntityRenderer1165#shouldRender} asks them. Server-safe.
 */
public final class BlockEntityViews1165 {
    private BlockEntityViews1165() {}

    public interface Distance {
        double getViewDistance();
    }

    /** A class of 1.15.2 or older; it has the {@link Distance} mark of the next stage as well. */
    public interface Squared {
        double getViewDistance();
    }

    /** Whether the block entity is drawn for a camera there; {@code usual} is the answer for one that does not say. */
    public static boolean inView(BlockEntity blockEntity, Vec3 camera, boolean usual) {
        double squared;
        if (blockEntity instanceof Squared s) squared = s.getViewDistance();
        else if (blockEntity instanceof Distance d) squared = d.getViewDistance() * d.getViewDistance();
        else return usual;
        return Vec3.atCenterOf(blockEntity.getBlockPos()).distanceToSqr(camera) < squared;
    }

    /** 1.16's {@code blockEntity.getViewDistance()}: the mod's own, else the game's. */
    public static double distance(BlockEntity blockEntity) {
        if (blockEntity instanceof Squared s) return Math.sqrt(s.getViewDistance());
        return blockEntity instanceof Distance d ? d.getViewDistance() : superDistance(blockEntity);
    }

    /** 1.16.5's own answers: 64 blocks; a beacon and an end gateway 256, a structure block 96, a moving piston 68. */
    public static double superDistance(Object blockEntity) {
        if (blockEntity instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity
                || blockEntity instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity) return 256.0;
        if (blockEntity instanceof net.minecraft.world.level.block.entity.StructureBlockEntity) return 96.0;
        return blockEntity instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity ? 68.0 : 64.0;
    }

    /** 1.15's {@code blockEntity.getViewDistance()}: the mod's own, else the game's. */
    public static double squared(BlockEntity blockEntity) {
        return blockEntity instanceof Squared s ? s.getViewDistance() : superSquared(blockEntity);
    }

    public static double superSquared(Object blockEntity) {
        return superDistance(blockEntity) * superDistance(blockEntity);
    }
}
