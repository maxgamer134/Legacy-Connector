package legacyconnector.v1_12_2.net.minecraft.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.pathfinder.Node;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's navigator whose setPath only sets {@code currentPath}, as 1.12.2 walked that field: the game's navigation must get the path. */
class NotedPathTest {
    static net.minecraft.world.level.pathfinder.Path walked;
    static double pace;
    static PathNavigation navigation;

    static class Walks extends GroundPathNavigation {
        Walks() {
            super(null, null);
        }

        @Override public boolean moveTo(net.minecraft.world.level.pathfinder.Path path, double speed) {
            walked = path;
            pace = speed;
            return path != null;
        }

        @Override public void setSpeedModifier(double speed) { pace = speed; }
        @Override public net.minecraft.world.level.pathfinder.Path getPath() { return walked; }
        @Override public void stop() { walked = null; }
        @Override public boolean isDone() { return walked == null || walked.isDone(); }
    }

    static final class Walker extends Zombie {
        Walker() {
            super(null);
        }

        @Override public PathNavigation getNavigation() { return NotedPathTest.navigation; }
    }

    static final class Legacy extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        Legacy() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    static final class Noting extends PathNavigateGround {
        Noting() {
            super(null, null);
        }

        @Override public boolean setPath(Path path, double speedIn) {
            currentPath = path;
            speed = speedIn;
            return path != null;
        }

        void forget() {
            currentPath = null;
        }
    }

    /** Notes the path, looks at it (as {@code removeSunnyPath} does) and notes the speed afterwards. */
    static final class LooksFirst extends PathNavigateGround {
        LooksFirst() {
            super(null, null);
        }

        @Override public boolean setPath(Path path, double speedIn) {
            currentPath = path;
            getPath();
            speed = speedIn;
            return true;
        }
    }

    static Mob mob;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        mob = Allocated.of(Walker.class);
    }

    @BeforeEach
    void stands() throws ReflectiveOperationException {
        navigation = Allocated.of(Walks.class);
        walked = null;
        pace = 0;
    }

    private static Noting navigator() throws ReflectiveOperationException {
        return navigator(Noting.class);
    }

    private static <T extends PathNavigate> T navigator(Class<T> type) throws ReflectiveOperationException {
        var legacy = Allocated.of(Legacy.class);
        Allocated.set(legacy, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", mob);
        var navigator = Allocated.of(type);
        Allocated.set(navigator, PathNavigate.class, "entity", legacy);
        return navigator;
    }

    private static Path path() {
        var nodes = IntStream.range(0, 4).mapToObj(i -> new Node(i, 64, 0)).toList();
        return Path.mcc$of(new net.minecraft.world.level.pathfinder.Path(nodes, new BlockPos(3, 64, 0), true));
    }

    @Test
    void aNotedPathIsWalkedAndAClearedOneStops() throws ReflectiveOperationException {
        var navigator = navigator();
        Path path = path();
        assertTrue(navigator.setPath(path, 1.25D));
        assertNull(walked);
        navigator.mcc$sync();
        assertSame(path.mcc$modern(), walked);
        assertEquals(1.25D, pace);
        assertSame(path, navigator.getPath(), "the mod's own object");
        navigator.forget();
        assertTrue(navigator.noPath());
        assertNull(walked);
    }

    @Test
    void aSpeedNotedAfterThePathReachesTheGame() throws ReflectiveOperationException {
        var navigator = navigator(LooksFirst.class);
        Path path = path();
        navigator.setPath(path, 1.25D);
        assertSame(path.mcc$modern(), walked);
        navigator.mcc$sync();
        assertEquals(1.25D, pace);
    }

    @Test
    void theFieldFollowsWhatTheGameWalks() throws ReflectiveOperationException {
        var navigator = navigator();
        walked = path().mcc$modern();
        assertNotNull(navigator.getPath());
        assertSame(walked, navigator.getPath().mcc$modern());
        walked = null;
        assertNull(navigator.getPath());
    }
}
