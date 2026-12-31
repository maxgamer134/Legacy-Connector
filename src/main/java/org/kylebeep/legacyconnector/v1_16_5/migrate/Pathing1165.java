package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201;

/**
 * Forward stage A1, round 10 (entity-ai): 1.16 path finding members that later versions reshaped ({@code forward/1.16.5/mc-calls.tsv} and
 * {@code mc-bridges.tsv}, blocks {@code r10-entity-ai}). 1.16's node evaluators took the mob's footprint and door abilities as arguments of
 * {@code getBlockPathType}; 1.17 kept them in the evaluator, 1.20.5 handed a {@link PathfindingContext} instead of the level.
 */
public final class Pathing1165 {
    private Pathing1165() {
    }

    private static final VarHandle DELAYED = field(PathNavigation.class, "hasDelayedRecomputation", boolean.class);
    private static final VarHandle NAVIGATION_MOB = field(PathNavigation.class, "mob", Mob.class);
    private static final VarHandle LOOK_MOB = field(LookControl.class, "mob", Mob.class);

    private static VarHandle field(Class<?> owner, String name, Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    // ------------------------------------------------------------------ the 1.16 ten-argument getBlockPathType

    /** The context 1.21.1's evaluators read blocks through, over the level a 1.16 caller handed (the mob's level when that is no collision getter). */
    public static PathfindingContext context(BlockGetter level, Mob mob) {
        return new PathfindingContext(level instanceof CollisionGetter getter ? getter : mob.level(), mob);
    }

    /** The footprint 1.16's {@code NodeEvaluator.prepare} gave a mob: its width and height rounded down after adding one. */
    public static int footprintWidth(Mob mob) {
        return Mth.floor(mob.getBbWidth() + 1.0F);
    }

    public static int footprintHeight(Mob mob) {
        return Mth.floor(mob.getBbHeight() + 1.0F);
    }

    /** The door abilities a 1.16 override of the ten-argument method is handed: the evaluator's own (the receiver of the bridge). */
    public static boolean canOpenDoors(Object evaluator) {
        return ((NodeEvaluator) evaluator).canOpenDoors();
    }

    public static boolean canPassDoors(Object evaluator) {
        return ((NodeEvaluator) evaluator).canPassDoors();
    }

    /**
     * {@code super.evaluateBlockPathType(level, canOpenDoors, canEnterDoors, pos, type)}: the body of 1.16.5 to 1.19.2, with the flags it is given. 1.20.1
     * read the evaluator's own flags and no longer took leaves for a blocked block ({@code FacadeCompat.evaluateBlockPathType}).
     */
    public static PathType evaluateBlockPathType(net.minecraft.world.level.pathfinder.WalkNodeEvaluator evaluator, BlockGetter level, boolean canOpenDoors,
            boolean canEnterDoors, BlockPos pos, PathType type) {
        if (type == PathType.DOOR_WOOD_CLOSED && canOpenDoors && canEnterDoors) type = PathType.WALKABLE_DOOR;
        if (type == PathType.DOOR_OPEN && !canEnterDoors) type = PathType.BLOCKED;
        if (type == PathType.RAIL && !(level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock)
                && !(level.getBlockState(pos.below()).getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock)) type = PathType.UNPASSABLE_RAIL;
        return type == PathType.LEAVES ? PathType.BLOCKED : type;
    }

    // ------------------------------------------------------------------ mobs and navigation

    /** {@code mob.canCutCorner(type)} (moved to the navigation in 1.19.4). */
    public static boolean canCutCorner(Mob mob, PathType type) {
        return mob.getNavigation().canCutCorner(type);
    }

    /** {@code navigation.isInLiquid()}: the mob is in water, a bubble column or lava. */
    public static boolean isInLiquid(PathNavigation navigation) {
        var own = AskedOverrides1201.own(navigation, AskedOverrides1201.InLiquid.class, "isInLiquid()Z");
        if (own != null) return own.isInLiquid();
        Mob mob = (Mob) NAVIGATION_MOB.get(navigation);
        return mob.isInWaterOrBubble() || mob.isInLava();
    }

    /** {@code navigation.hasDelayedRecomputation()}: a path recomputation waits for the next tick. */
    public static boolean hasDelayedRecomputation(PathNavigation navigation) {
        return (boolean) DELAYED.get(navigation);
    }

    /** {@code navigation.recomputePath(pos)}: recompute the path when a block changed near its remaining part (1.17 split the test off). */
    public static void recomputePath(PathNavigation navigation, BlockPos pos) {
        if (navigation.shouldRecomputePath(pos)) navigation.recomputePath();
    }

    /** The footprint 1.16 handed {@code canMoveDirectly(from, to, sizeX, sizeY, sizeZ)}, for the bridge of a mod's override (receiver: the navigation). */
    public static int navigationWidth(Object navigation) {
        return footprintWidth((Mob) NAVIGATION_MOB.get(navigation));
    }

    public static int navigationHeight(Object navigation) {
        return footprintHeight((Mob) NAVIGATION_MOB.get(navigation));
    }

    // ------------------------------------------------------------------ look control (1.16 answered angles; 1.19.4 an optional angle)

    /** {@code lookControl.getXRotD()}: the pitch toward the wanted point. */
    public static float xRotD(LookControl control) {
        Mob mob = (Mob) LOOK_MOB.get(control);
        double dx = control.getWantedX() - mob.getX();
        double dy = control.getWantedY() - mob.getEyeY();
        double dz = control.getWantedZ() - mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return (float) (-(Mth.atan2(dy, horizontal) * (180.0F / (float) Math.PI)));
    }

    /** {@code lookControl.getYRotD()}: the yaw toward the wanted point. */
    public static float yRotD(LookControl control) {
        Mob mob = (Mob) LOOK_MOB.get(control);
        double dx = control.getWantedX() - mob.getX();
        double dz = control.getWantedZ() - mob.getZ();
        return (float) (Mth.atan2(dz, dx) * (180.0F / (float) Math.PI)) - 90.0F;
    }

    /** A mod's 1.16 angle override answers 1.21.1's optional angle. */
    public static Optional<Float> someAngle(float angle) {
        return Optional.of(angle);
    }
}
