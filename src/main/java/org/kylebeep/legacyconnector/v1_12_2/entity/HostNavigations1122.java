package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * The game's navigations of a hosted mob, which ask the mob's 1.12.2 navigator where a mod decides: whether the mob can follow its path right now
 * ({@code canNavigate}), when a point of the path is reached or may be skipped ({@code pathFollow}), and which way it takes when it is sent somewhere. The
 * game's own goals, which stand for tasks of 1.12.2, send the mob through this navigation; there every task went through the mob's navigator, which
 * led to the very block and not to one beside it. They search as {@link Navigation1122} says.
 */
public final class HostNavigations1122 {
    private HostNavigations1122() {}

    public static PathNavigation ground(Mob mob, Level level) {
        return new Navigation1122.Ground(mob, level) {
            @Override
            protected boolean canUpdatePath() {
                return canNavigate(this.mob, super::canUpdatePath);
            }

            @Override
            protected void followThePath() {
                if (!followed(this.mob)) super.followThePath();
            }

            @Override
            public Path createPath(BlockPos pos, int accuracy) {
                return way(this.mob, n -> n.getPathToPos(legacy(pos)), () -> super.createPath(pos, accuracy));
            }

            @Override
            public Path createPath(Entity target, int accuracy) {
                return way(this.mob, n -> n.getPathToEntityLiving(EntityBridge1122.wrap(target)), () -> super.createPath(target, accuracy));
            }

            @Override
            public boolean moveTo(Path path, double speed) {
                return sent(this.mob, true, n -> n.setPath(legacyPath(path), speed), () -> super.moveTo(path, speed));
            }

            @Override
            public boolean moveTo(double x, double y, double z, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToXYZ(x, y, z, speed), () -> super.moveTo(x, y, z, speed));
            }

            @Override
            public boolean moveTo(Entity target, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToEntityLiving(EntityBridge1122.wrap(target), speed), () -> super.moveTo(target, speed));
            }
        };
    }

    static FlyingPathNavigation flying(Mob mob, Level level) {
        return new Navigation1122.Flying(mob, level) {
            @Override
            protected boolean canUpdatePath() {
                return canNavigate(this.mob, super::canUpdatePath);
            }

            @Override
            protected void followThePath() {
                if (!followed(this.mob)) super.followThePath();
            }

            @Override
            public Path createPath(BlockPos pos, int accuracy) {
                return way(this.mob, n -> n.getPathToPos(legacy(pos)), () -> super.createPath(pos, accuracy));
            }

            @Override
            public Path createPath(Entity target, int accuracy) {
                return way(this.mob, n -> n.getPathToEntityLiving(EntityBridge1122.wrap(target)), () -> super.createPath(target, accuracy));
            }

            @Override
            public boolean moveTo(Path path, double speed) {
                return sent(this.mob, true, n -> n.setPath(legacyPath(path), speed), () -> super.moveTo(path, speed));
            }

            @Override
            public boolean moveTo(double x, double y, double z, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToXYZ(x, y, z, speed), () -> super.moveTo(x, y, z, speed));
            }

            @Override
            public boolean moveTo(Entity target, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToEntityLiving(EntityBridge1122.wrap(target), speed), () -> super.moveTo(target, speed));
            }
        };
    }

    static WaterBoundPathNavigation water(Mob mob, Level level) {
        return new Navigation1122.Water(mob, level) {
            @Override
            protected boolean canUpdatePath() {
                return canNavigate(this.mob, super::canUpdatePath);
            }

            @Override
            protected void followThePath() {
                if (!followed(this.mob)) super.followThePath();
            }

            @Override
            public Path createPath(BlockPos pos, int accuracy) {
                return way(this.mob, n -> n.getPathToPos(legacy(pos)), () -> super.createPath(pos, accuracy));
            }

            @Override
            public Path createPath(Entity target, int accuracy) {
                return way(this.mob, n -> n.getPathToEntityLiving(EntityBridge1122.wrap(target)), () -> super.createPath(target, accuracy));
            }

            @Override
            public boolean moveTo(Path path, double speed) {
                return sent(this.mob, true, n -> n.setPath(legacyPath(path), speed), () -> super.moveTo(path, speed));
            }

            @Override
            public boolean moveTo(double x, double y, double z, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToXYZ(x, y, z, speed), () -> super.moveTo(x, y, z, speed));
            }

            @Override
            public boolean moveTo(Entity target, double speed) {
                return sent(this.mob, false, n -> n.tryMoveToEntityLiving(EntityBridge1122.wrap(target), speed), () -> super.moveTo(target, speed));
            }
        };
    }

    private static PathNavigate navigator(Mob mob) {
        return mob instanceof LivingHost1122 host && host.mcc$legacy() instanceof EntityLiving l ? l.getNavigator() : null;
    }

    private static boolean canNavigate(Mob mob, BooleanSupplier game) {
        PathNavigate navigator = navigator(mob);
        Boolean own = navigator == null ? null : navigator.mcc$canNavigate();
        return own != null ? own : game.getAsBoolean();
    }

    private static boolean followed(Mob mob) {
        PathNavigate navigator = navigator(mob);
        return navigator != null && navigator.mcc$follow();
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos legacy(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
    }

    private static legacyconnector.v1_12_2.net.minecraft.pathfinding.Path legacyPath(Path path) {
        return legacyconnector.v1_12_2.net.minecraft.pathfinding.Path.mcc$of(path);
    }

    /** The path a mod's navigator finds, else the game's. */
    private static Path way(Mob mob, Function<PathNavigate, legacyconnector.v1_12_2.net.minecraft.pathfinding.Path> own, Supplier<Path> game) {
        PathNavigate navigator = navigator(mob);
        if (navigator == null || navigator.mcc$toGame() || !navigator.mcc$choosesWays()) return game.get();
        try {
            var path = own.apply(navigator);
            return path == null ? null : path.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(navigator.getClass(), "path finding", e);
            return game.get();
        }
    }

    /** Sends the mob through its navigator; {@code modOnly}: only through one a mod wrote. */
    private static boolean sent(Mob mob, boolean modOnly, Predicate<PathNavigate> own, BooleanSupplier game) {
        PathNavigate navigator = navigator(mob);
        if (navigator == null || navigator.mcc$toGame() || modOnly && !navigator.mcc$choosesWays()) return game.getAsBoolean();
        try {
            boolean goes = own.test(navigator);
            navigator.mcc$sync(); // its setPath may only have noted the path
            return goes;
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(navigator.getClass(), "path finding", e);
            return game.getAsBoolean();
        }
    }
}
