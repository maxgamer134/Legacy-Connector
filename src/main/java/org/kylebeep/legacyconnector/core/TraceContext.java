package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The collision context of one legacy {@code World.rayTraceBlocks}. The old game asked every block on the line for its {@code collisionRayTrace} and went on
 * when the answer was null; the modern clip asks for shapes. A block with a trace of its own answers here through {@link #ask}: "not met" is an empty shape
 * (the clip goes on to the next cell), a hit is a full one (the clip stops in this cell) and is kept, so the caller gets the block's own hit back.
 *
 * @param <H> the version's hit class
 */
public abstract class TraceContext<H> implements CollisionContext {
    private final Level level;
    private final Vec3 from, to;
    private Map<BlockPos, H> hits; // of this one trace, on one thread

    protected TraceContext(Level level, Vec3 from, Vec3 to) {
        this.level = level;
        this.from = from;
        this.to = to;
    }

    /** The shape that stands for the block's own answer; {@code trace} gets the line in the block's frame, starting where it enters the cell. */
    public final VoxelShape ask(BlockPos pos, BiFunction<Vec3, Vec3, H> trace) {
        // a block on a ship is stored in the ship's plot (see WorldPositions)
        Vec3 a = WorldPositions.toFrame(level, pos, from), b = WorldPositions.toFrame(level, pos, to);
        H hit = trace.apply(entry(pos, a, b), b);
        if (hit == null) return Shapes.empty();
        if (a != from && !a.equals(from)) moved(hit, level);
        if (hits == null) hits = new HashMap<>();
        hits.put(pos.immutable(), hit);
        return Shapes.block();
    }

    /** The hit was found in a ship's frame: its point is to be given where it shows in the world. */
    protected abstract void moved(H hit, Level level);

    /** The own hit of the block the clip stopped at, or null when that block has no trace of its own. */
    public final H at(BlockPos pos) {
        return hits == null ? null : hits.get(pos);
    }

    /** A look from {@code eye} that the game says ended at {@code at}, a block further, so that it goes through what it met there; null without a direction. */
    public static Vec3 through(Vec3 eye, Vec3 at) {
        Vec3 way = at.subtract(eye);
        return way.lengthSqr() < 1e-9 ? null : at.add(way.normalize());
    }

    /** Where the line enters the cell, exactly on its face (the old walk set that coordinate to the face); its start when that lies in the cell. */
    public static Vec3 entry(BlockPos pos, Vec3 from, Vec3 to) {
        double[] a = {from.x, from.y, from.z}, d = {to.x - from.x, to.y - from.y, to.z - from.z};
        int[] cell = {pos.getX(), pos.getY(), pos.getZ()};
        int axis = -1;
        double at = 0, face = 0;
        for (int i = 0; i < 3; i++) {
            if (a[i] >= cell[i] && a[i] <= cell[i] + 1 || d[i] == 0) continue;
            double side = d[i] > 0 ? cell[i] : cell[i] + 1, t = (side - a[i]) / d[i];
            if (t < 0 || t > 1 || axis >= 0 && t <= at) continue;
            axis = i;
            at = t;
            face = side;
        }
        if (axis < 0) return from;
        for (int i = 0; i < 3; i++) a[i] = i == axis ? face : a[i] + d[i] * at;
        return new Vec3(a[0], a[1], a[2]);
    }

    /** Whether the context is that of an arrow, a thrown thing or a fireball of the game: such an entity never collides by its box, its step is a line. */
    public static boolean flies(CollisionContext context) {
        return context instanceof EntityCollisionContext ec && (ec.getEntity() instanceof AbstractArrow || ec.getEntity() instanceof ThrowableProjectile
                || ec.getEntity() instanceof AbstractHurtingProjectile);
    }

    /**
     * The part of the cell behind the face that was hit: a line along {@code way} enters it exactly at {@code hit}. Null when that cannot be said (the hit is
     * outside the cell, or the face looks the way the line goes).
     */
    public static VoxelShape behind(BlockPos pos, Vec3 hit, Direction side, Vec3 way) {
        if (hit == null || side == null) return null;
        Direction.Axis axis = side.getAxis();
        int out = side.getAxisDirection().getStep();
        double at = axis.choose(hit.x - pos.getX(), hit.y - pos.getY(), hit.z - pos.getZ());
        if (out * axis.choose(way.x, way.y, way.z) >= 0) return null;
        double low = out > 0 ? 0 : at, high = out > 0 ? at : 1;
        if (low < -1.0E-6D || high > 1 + 1.0E-6D || high - low < 1.0E-4D) return null;
        low = Math.max(0, low);
        high = Math.min(1, high);
        return switch (axis) {
            case X -> Shapes.box(low, 0, 0, high, 1, 1);
            case Y -> Shapes.box(0, low, 0, 1, high, 1);
            case Z -> Shapes.box(0, 0, low, 1, 1, high);
        };
    }

    /**
     * The shape that stands for a block's own hit at {@code at}: the bounds its trace {@code left} count only where the line meets them at the hit, since many
     * blocks with several parts set them back to the whole cube before they answer; else what lies behind the face that was hit. Null when neither says it.
     */
    public static VoxelShape hitPart(BlockPos pos, VoxelShape left, Vec3 from, Vec3 to, Vec3 at, int side) {
        var met = left.clip(from, to, pos);
        if (met != null && (at == null || met.getLocation().distanceToSqr(at) < 1.0E-6D)) return left;
        VoxelShape part = at == null || side < 0 || side > 5 ? null : behind(pos, at, Direction.from3DDataValue(side), to.subtract(from));
        return part == null && met != null ? left : part; // no part: the line began inside one, or the hit names no place in this cell
    }

    @Override
    public boolean isDescending() {
        return CollisionContext.empty().isDescending();
    }

    @Override
    public boolean isAbove(VoxelShape shape, BlockPos pos, boolean canAscend) {
        return CollisionContext.empty().isAbove(shape, pos, canAscend);
    }

    @Override
    public boolean isHoldingItem(Item item) {
        return false;
    }

    @Override
    public boolean canStandOnFluid(FluidState above, FluidState below) {
        return false;
    }
}
