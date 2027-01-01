package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateFlying;
import legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateSwimmer;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.Target;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Hosted mobs look for a path through as many places as their own game's search did. */
class Navigation1122Test {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);
    }

    /** An endless corridor: every place has one more behind it, and the target is never reached. */
    private static final class Corridor extends NodeEvaluator {
        int visited;

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
        }

        @Override
        public void done() {
        }

        @Override
        public Node getStart() {
            return new Node(0, 0, 0);
        }

        @Override
        public Target getTarget(double x, double y, double z) {
            return new Target(new Node((int) x, (int) y, (int) z));
        }

        @Override
        public int getNeighbors(Node[] neighbors, Node node) {
            visited++;
            neighbors[0] = new Node(node.x + 1, 0, 0);
            return 1;
        }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            return PathType.WALKABLE;
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            return PathType.WALKABLE;
        }
    }

    private static class Region extends PathNavigationRegion {
        Region(Level level) {
            super(level, BlockPos.ZERO, BlockPos.ZERO);
        }

        @Override
        public ProfilerFiller getProfiler() {
            return InactiveProfiler.INSTANCE;
        }
    }

    private static int visited(java.util.function.Function<NodeEvaluator, PathFinder> search) throws ReflectiveOperationException {
        var corridor = new Corridor();
        search.apply(corridor).findPath((Region) unsafe.allocateInstance(Region.class), null, Set.of(new BlockPos(3900, 0, 0)), 4000, 0, 1);
        return corridor.visited;
    }

    private static PathFinder search(NodeEvaluator evaluator, int offered, String version) {
        return new Navigation1122.Search(evaluator, offered) {
            @Override
            String sourceVersion(Mob mob) {
                return version;
            }
        };
    }

    @Test
    void aSearchEndsAfterTwoHundredPlacesWhateverTheMobsRange() throws ReflectiveOperationException {
        int limit = visited(e -> new PathFinder(e, 200));
        for (var version : List.of("", "1.9.4", "1.10.2", "1.11.2")) {
            for (int offered : new int[] {0, 96, 448}) assertEquals(limit, visited(e -> search(e, offered, version)), version + " offered " + offered);
        }
    }

    /** Two ways to (3, 0, 3): three corners, a little worse to walk on, or along the two sides. */
    private static final class Corners extends NodeEvaluator {
        private final Map<BlockPos, Node> nodes = new java.util.HashMap<>();

        private Node at(int x, int z) {
            return nodes.computeIfAbsent(new BlockPos(x, 0, z), p -> {
                var node = new Node(x, 0, z);
                if (x == z && x < 3) node.costMalus = 0.1F;
                return node;
            });
        }

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
        }

        @Override
        public void done() {
        }

        @Override
        public Node getStart() {
            return at(0, 0);
        }

        @Override
        public Target getTarget(double x, double y, double z) {
            return new Target(at((int) x, (int) z));
        }

        @Override
        public int getNeighbors(Node[] neighbors, Node node) {
            int n = 0;
            if (node.x == node.z && node.x < 3) neighbors[n++] = at(node.x + 1, node.z + 1);
            if (node.z == 0 && node.x < 3) neighbors[n++] = at(node.x + 1, 0);
            if (node.x == 3 && node.z < 3) neighbors[n++] = at(3, node.z + 1);
            return n;
        }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            return PathType.WALKABLE;
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            return PathType.WALKABLE;
        }
    }

    private static net.minecraft.world.level.pathfinder.Path way(PathFinder search, BlockPos to) throws ReflectiveOperationException {
        return search.findPath((Region) unsafe.allocateInstance(Region.class), null, Set.of(to), 100, 0, 1);
    }

    /** {@code PathPoint.distanceManhattan} measured the steps: a corner costs as much as the two steps around it. */
    @Test
    void aCornerIsNoShortCut() throws ReflectiveOperationException {
        var to = new BlockPos(3, 0, 3);
        assertEquals(4, way(new PathFinder(new Corners(), 200), to).getNodeCount(), "the game of today cuts the corners");
        var path = way(search(new Corners(), 0, ""), to);
        assertEquals(7, path.getNodeCount());
        assertEquals(to, path.getNode(6).asBlockPos());
        assertEquals(new BlockPos(3, 0, 0), path.getNode(3).asBlockPos());
    }

    @Test
    void thereIsNoPathWhereEveryStepLeadsAway() throws ReflectiveOperationException {
        var behind = new BlockPos(-5, 0, 0);
        assertNotNull(way(new PathFinder(new Corridor(), 200), behind), "the game of today: a path of the place it stands on");
        assertNull(way(search(new Corridor(), 0, ""), behind));
    }

    @Test
    void aMobOf189KeepsWhatTheGameAllows() throws ReflectiveOperationException {
        for (var version : List.of("1.8", "1.8.9")) {
            for (int offered : new int[] {96, 256, 448, 640}) {
                assertEquals(visited(e -> new PathFinder(e, offered)), visited(e -> search(e, offered, version)), version + " offered " + offered);
            }
        }
    }

    public static class Walker extends EntityLiving {
        public Walker() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    private static void set(Class<?> owner, String field, Object target, Object value) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static MobHost1122 host() throws ReflectiveOperationException {
        var host = (MobHost1122) unsafe.allocateInstance(MobHost1122.class);
        set(LivingEntity.class, "attributes", host, new AttributeMap(net.minecraft.world.entity.ai.attributes.AttributeSupplier.builder().add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE, 28).build()));
        return host;
    }

    private static PathFinder search(PathNavigation navigation) throws ReflectiveOperationException {
        var f = PathNavigation.class.getDeclaredField("pathFinder");
        f.setAccessible(true);
        return (PathFinder) f.get(navigation);
    }

    @Test
    void everyNavigationOfAHostedMobSearchesThatWay() throws ReflectiveOperationException {
        var ground = host().createNavigation(null);
        assertInstanceOf(Navigation1122.Ground.class, ground);
        assertInstanceOf(Navigation1122.Search.class, search(ground));
        var evaluator = PathNavigation.class.getDeclaredField("nodeEvaluator");
        evaluator.setAccessible(true);
        assertInstanceOf(Navigation1122.Walk.class, evaluator.get(ground));
        org.junit.jupiter.api.Assertions.assertTrue(((NodeEvaluator) evaluator.get(ground)).canPassDoors());

        var sync = MobHost1122.class.getDeclaredMethod("syncNavigation");
        sync.setAccessible(true);
        for (var kind : Map.of(PathNavigateFlying.class, Navigation1122.Flying.class, PathNavigateSwimmer.class, Navigation1122.Water.class).entrySet()) {
            var host = host();
            var legacy = unsafe.allocateInstance(Walker.class);
            set(EntityLiving.class, "navigator", legacy, unsafe.allocateInstance(kind.getKey()));
            set(MobHost1122.class, "legacy", host, legacy);
            sync.invoke(host);
            assertInstanceOf(kind.getValue(), host.getNavigation());
            assertInstanceOf(Navigation1122.Search.class, search(host.getNavigation()));
        }
    }

    private static Node node(int x, int z, PathType type, float malus) {
        var node = new Node(x, 0, z);
        node.type = type;
        node.costMalus = malus;
        return node;
    }

    /** {@code WalkNodeProcessor.findPathOptions}: a corner is offered only between two places that are open or worse than plain ground. */
    @Test
    void freeGroundHasNoCorners() {
        var today = new Navigation1122.Walk() {
            @Override
            boolean straight() {
                return false;
            }
        };
        var walk = new Navigation1122.Walk();
        var root = node(0, 0, PathType.WALKABLE, 0);
        Node free = node(1, 0, PathType.WALKABLE, 0), free2 = node(0, 1, PathType.WALKABLE, 0), edge = node(1, 0, PathType.OPEN, 0),
                edge2 = node(0, 1, PathType.OPEN, 0), worse = node(0, 1, PathType.DANGER_OTHER, 8), blocked = node(0, 1, PathType.BLOCKED, -1);
        org.junit.jupiter.api.Assertions.assertTrue(today.isDiagonalValid(root, free, free2), "a 1.8.9 mob");
        org.junit.jupiter.api.Assertions.assertFalse(walk.isDiagonalValid(root, free, free2));
        org.junit.jupiter.api.Assertions.assertFalse(walk.isDiagonalValid(root, edge, free2));
        org.junit.jupiter.api.Assertions.assertTrue(walk.isDiagonalValid(root, edge, edge2));
        org.junit.jupiter.api.Assertions.assertTrue(walk.isDiagonalValid(root, edge, worse));
        org.junit.jupiter.api.Assertions.assertFalse(walk.isDiagonalValid(root, edge, blocked), "nobody squeezes past a blocked place");
    }
}
