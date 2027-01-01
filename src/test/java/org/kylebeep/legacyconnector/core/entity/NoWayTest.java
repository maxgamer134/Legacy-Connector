package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_13_2.migrate.Goals1132;

/** A mob that is shut in has no path in the old game, so its tasks do what they do without one (a pet behind glass teleports to its owner). */
class NoWayTest {
    static Path found, walked;
    static PathNavigation navigation;

    /** The game's navigation, whose search answers {@link #found}. */
    static class Finds extends GroundPathNavigation {
        Finds() {
            super(null, null);
        }

        @Override public Path createPath(BlockPos to, int distance) { return found; }
        @Override public Path createPath(Entity to, int distance) { return found; }

        @Override public boolean moveTo(Path path, double speed) {
            walked = path;
            return path != null;
        }
    }

    static final class Climbs extends Finds {
        @Override public boolean moveTo(Entity to, double speed) { return true; }
    }

    static final class Walker extends Zombie {
        Walker() {
            super(null);
        }

        @Override public PathNavigation getNavigation() { return NoWayTest.navigation; } // the bare name is the mob's own field
    }

    static final class Mob1122 extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        Mob1122() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    static final class Mob1710 extends legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving {
        Mob1710() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    private static Path path(int points, boolean reached) {
        return new Path(IntStream.range(0, points).mapToObj(i -> new Node(i, 64, 0)).toList(), new BlockPos(9, 64, 0), reached);
    }

    static Mob walker;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        walker = Allocated.of(Walker.class);
        Allocated.set(walker, Entity.class, "dimensions", EntityDimensions.fixed(0.6F, 1.8F));
        Allocated.set(walker, Entity.class, "position", net.minecraft.world.phys.Vec3.ZERO);
    }

    @BeforeEach
    void walks() throws ReflectiveOperationException {
        navigation = Allocated.of(Finds.class);
        walked = path(3, true);
    }

    @Test
    void theOldSearchesAnswers() {
        assertNull(OldPaths.orNone(null));
        assertNull(OldPaths.orNoneThere(null));
        assertNull(OldPaths.orNone(path(1, false)));
        assertNull(OldPaths.orNoneThere(path(1, false)));
        assertNotNull(OldPaths.orNone(path(1, true)), "1.7.10 answered a path to the block the mob stands on");
        assertNull(OldPaths.orNoneThere(path(1, true)), "1.12.2 did not");
        for (boolean reached : List.of(true, false)) {
            assertNotNull(OldPaths.orNone(path(2, reached)));
            assertNotNull(OldPaths.orNoneThere(path(2, reached)), "part of the way is a way");
        }
    }

    @Test
    void aMobOf1122() throws ReflectiveOperationException {
        var mob = Allocated.of(Mob1122.class);
        Allocated.set(mob, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", walker);
        var own = Allocated.of(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateGround.class);
        Allocated.set(own, legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate.class, "entity", mob);
        found = path(1, false);
        Path before = walked;
        assertFalse(own.tryMoveToEntityLiving(mob, 1.0D));
        assertEquals(before, walked, "the old path stays");
        assertNull(own.getPathToEntityLiving(mob));
        assertFalse(own.tryMoveToXYZ(9, 64, 0, 1.0D));
        assertNull(walked, "the old path is given up");
        found = path(2, false);
        assertTrue(own.tryMoveToEntityLiving(mob, 1.0D));
        assertTrue(own.tryMoveToXYZ(9, 64, 0, 1.0D));
        assertNotNull(own.getPathToEntityLiving(mob));
    }

    @Test
    void aMobOf1710() throws ReflectiveOperationException {
        var mob = Allocated.of(Mob1710.class);
        Allocated.set(mob, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$entity", walker);
        var own = Allocated.of(legacyconnector.v1_7_10.net.minecraft.pathfinding.PathNavigate.class);
        Allocated.set(own, legacyconnector.v1_7_10.net.minecraft.pathfinding.PathNavigate.class, "theEntity", mob);
        found = path(1, false);
        assertFalse(own.tryMoveToXYZ(9, 64, 0, 1.0D));
        assertNull(own.getPathToXYZ(9, 64, 0));
        found = path(1, true);
        assertTrue(own.tryMoveToXYZ(0, 64, 0, 1.0D));
        found = path(2, false);
        assertTrue(own.tryMoveToXYZ(9, 64, 0, 1.0D));
    }

    @Test
    void aMobOf1132() throws ReflectiveOperationException {
        found = path(1, false);
        Path before = walked;
        assertFalse(Goals1132.moveTo(navigation, walker, 1.0D));
        assertEquals(before, walked);
        assertFalse(Goals1132.moveTo(navigation, 9, 64, 0, 1.0D));
        assertNull(walked);
        found = path(2, false);
        assertTrue(Goals1132.moveTo(navigation, walker, 1.0D));
        found = path(1, false);
        assertTrue(Goals1132.moveTo(Allocated.of(Climbs.class), walker, 1.0D), "a climber has its own way to an entity");
    }
}
