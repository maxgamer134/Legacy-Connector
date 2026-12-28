package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Clicks on a block shape larger than the block's cell (the upper part of a tall machine, a door leaf over its neighbour), for mods of 1.13 to 1.17.1. Since
 * 1.18.2 the server refuses a click whose point is further than a block from the middle of the block it names; the servers before it (1.14.4 to 1.18.1, by
 * their bytecode) had no such check, so those mods' blocks could be used wherever their shape was hit. Such a click passes when its point lies on the
 * block's own shape. A mod of 1.18.2 or later met the check in its own version and keeps it, as every native block does. The shims use {@link WholeBox}.
 */
public final class FarClicks {
    private static final ClassValue<Boolean> UNCHECKED = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return unchecked(LegacyCallers.sourceVersion(type));
        }
    };

    private FarClicks() {}

    /** The in-place hosted versions whose server had no check (the empty string is a 1.20.1 jar or no translated one). */
    static boolean unchecked(String sourceVersion) {
        String[] v = sourceVersion.split("[^0-9]+");
        if (v.length < 2 || !v[0].equals("1") || v[1].isEmpty()) return false;
        int minor = Integer.parseInt(v[1]);
        int patch = v.length > 2 && !v[2].isEmpty() ? Integer.parseInt(v[2]) : 0;
        return minor >= 13 && (minor < 18 || minor == 18 && patch < 2);
    }

    /** How far from the middle of its block the point of a click may be on each axis: the game's {@code limit}, more when the point is on an old mod's shape. */
    public static double limit(double limit, ServerPlayer player, BlockHitResult hit) {
        return onOwnShape(player, hit) ? Math.max(limit, distance(hit.getBlockPos(), hit.getLocation()) + 1.0E-6) : limit;
    }

    /** Whether the player reaches the block of a click the game's own reach refused: those versions allowed three blocks more, as the shape may come closer than the cell. */
    public static boolean reaches(ServerPlayer player, BlockPos pos, BlockHitResult hit) {
        return hit.getBlockPos().equals(pos) && onOwnShape(player, hit);
    }

    /** The largest distance of {@code at} from the middle of {@code pos} on one axis. */
    static double distance(BlockPos pos, Vec3 at) {
        Vec3 d = at.subtract(Vec3.atCenterOf(pos));
        return Math.max(Math.abs(d.x), Math.max(Math.abs(d.y), Math.abs(d.z)));
    }

    /** Whether the point is outside the cell and on the shape (a packet carries it as floats, hence the margin). */
    static boolean onShape(VoxelShape shape, BlockPos pos, Vec3 at) {
        if (shape.isEmpty() || distance(pos, at) <= 0.5) return false;
        for (AABB box : shape.toAabbs()) if (box.move(pos).inflate(0.01).contains(at)) return true;
        return false;
    }

    private static boolean onOwnShape(ServerPlayer player, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        // far beyond any reach: the block is not looked up (it could be in a chunk that is not loaded)
        if (!player.isWithinBlockInteractionRange(pos, 3.0)) return false;
        BlockState state = player.level().getBlockState(pos);
        return UNCHECKED.get(state.getBlock().getClass()) && onShape(state.getShape(player.level(), pos, CollisionContext.of(player)), pos, hit.getLocation());
    }
}
