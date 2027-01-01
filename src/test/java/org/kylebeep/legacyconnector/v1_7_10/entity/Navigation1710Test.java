package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Where a wide mob may stand at the edge of water and lava: 1.7.10's func_82565_a, asked for the cells one block below the mob. */
class Navigation1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    private static final class Walker extends LegacyMobHost {
        private boolean avoidsWater;
        private boolean inLava;

        private Walker() {
            super(null, null, null);
        }

        @Override
        public float getPathfindingMalus(PathType type) {
            return type == PathType.WATER ? avoidsWater ? -1.0F : 0.0F : type.getMalus();
        }

        @Override
        public boolean isInLava() {
            return inLava;
        }

        @Override
        public BlockPos blockPosition() {
            return new BlockPos(0, 100, -20);
        }
    }

    /** Floor at y 99: the liquid from z 0 to z 2, a hole at z 6, stone everywhere else. */
    private static final class Floor extends PathfindingContext {
        private PathType liquid;

        private Floor() {
            super(null, null);
        }

        @Override
        public PathType getPathTypeFromState(int x, int y, int z) {
            if (y > 99 || z == 6) return PathType.OPEN;
            return z >= 0 && z <= 2 ? liquid : PathType.BLOCKED;
        }

        @Override
        public CollisionGetter level() {
            return (CollisionGetter) java.lang.reflect.Proxy.newProxyInstance(Floor.class.getClassLoader(), new Class<?>[] {CollisionGetter.class},
                    (p, m, a) -> switch (m.getName()) {
                        case "getBlockState" -> Blocks.AIR.defaultBlockState();
                        case "getMinBuildHeight" -> 0;
                        default -> throw new UnsupportedOperationException(m.getName());
                    });
        }
    }

    private static boolean stands(NodeEvaluator search, PathType liquid, boolean avoids, boolean inLava, int width, int z) throws ReflectiveOperationException {
        var mob = Allocated.of(Walker.class);
        mob.avoidsWater = avoids;
        mob.inLava = inLava;
        var floor = Allocated.of(Floor.class);
        Allocated.set(floor, PathfindingContext.class, "mutablePos", new BlockPos.MutableBlockPos());
        floor.liquid = liquid;
        search.mob = mob;
        for (var size : List.of("entityWidth", "entityDepth", "entityHeight")) Allocated.set(search, NodeEvaluator.class, size, width);
        return mob.getPathfindingMalus(search.getPathTypeOfMob(floor, 0, 100, z, mob)) >= 0.0F;
    }

    private static boolean stands(PathType liquid, boolean avoids, boolean inLava, int width, int z) throws ReflectiveOperationException {
        return stands(new Navigation1710.Walk(), liquid, avoids, inLava, width, z);
    }

    @Test
    void theLowCornerOfAWideMobDecidesAtWater() throws ReflectiveOperationException {
        assertEquals(true, stands(new WalkNodeEvaluator(), PathType.WATER, true, false, 2, 2)); // the modern search: ground under the far half is enough
        assertEquals(false, stands(PathType.WATER, true, false, 2, 2)); // low corner over water, far half on ground
        assertEquals(true, stands(PathType.WATER, true, false, 2, -1)); // low corner on ground, far half over water
        assertEquals(true, stands(PathType.WATER, true, false, 2, 3));
    }

    @Test
    void aFreeCellLeavesTheAnswerToTheNext() throws ReflectiveOperationException {
        assertEquals(true, stands(PathType.WATER, true, false, 2, 6));
        assertEquals(true, stands(PathType.WATER, true, false, 2, 5));
    }

    @Test
    void waterCarriesAMobThatDoesNotAvoidIt() throws ReflectiveOperationException {
        assertEquals(true, stands(PathType.WATER, false, false, 2, 2));
    }

    @Test
    void lavaShutsThePlaceUntilTheMobIsInIt() throws ReflectiveOperationException {
        assertEquals(false, stands(PathType.LAVA, false, false, 2, 2));
        assertEquals(true, stands(PathType.LAVA, false, false, 2, -1));
        assertEquals(true, stands(PathType.LAVA, false, true, 2, 2));
    }

    @Test
    void aNarrowMobIsAnsweredAsBefore() throws ReflectiveOperationException {
        for (int z = -2; z < 8; z++) {
            for (var liquid : List.of(PathType.WATER, PathType.LAVA)) {
                assertEquals(stands(new WalkNodeEvaluator(), liquid, true, false, 1, z), stands(liquid, true, false, 1, z), liquid + " " + z);
            }
        }
    }

    /** The block's material tells what a cell is, and the first cell that is not free decides: blocks of a mod under a mob of two blocks. */
    @Test
    void aModsBlockUnderTheLowCorner() throws Exception {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var blocks = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(net.minecraft.core.registries.BuiltInRegistries.BLOCK);
        try {
            var loose = low(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
            var firm = low(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron);
            var water = Blocks.WATER.defaultBlockState();
            var stone = Blocks.STONE.defaultBlockState();
            var mob = Allocated.of(Walker.class);
            var cells = under(mob, loose, firm, water, stone);
            assertEquals(List.of(PathType.OPEN, PathType.BLOCKED, PathType.WATER, PathType.BLOCKED), List.of(cells.getPathTypeFromState(0, 99, 0),
                    cells.getPathTypeFromState(0, 99, 1), cells.getPathTypeFromState(1, 99, 0), cells.getPathTypeFromState(1, 99, 1)));
            assertEquals(false, standsOn(loose, water, stone, stone), "free, then water");
            assertEquals(true, standsOn(firm, water, stone, stone), "ground first");
            assertEquals(true, standsOn(loose, stone, water, stone), "free, then ground");
        } finally {
            blocks.restore();
        }
    }

    /** Has a box half a block high whatever its material. */
    private static net.minecraft.world.level.block.state.BlockState low(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        var state = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(new testmod1710.Asked1710.Low(material)).block().defaultBlockState();
        state.initCache();
        return state;
    }

    /** The four cells under the mob in the order 1.7.10 looked at them. The game's last question for a cell, asked here at once: a unit test has no fluid types. */
    private static PathfindingContext under(Walker mob, net.minecraft.world.level.block.state.BlockState... under) throws ReflectiveOperationException {
        var at = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int i = 0; i < 4; i++) at.put(new BlockPos(i / 2, 99, i % 2), under[i]);
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(at);
        return new PathfindingContext(level, mob) {
            @Override
            public PathType getPathTypeFromState(int x, int y, int z) {
                var state = level.getBlockState(new BlockPos(x, y, z));
                if (state.is(Blocks.WATER)) return PathType.WATER;
                return state.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND) ? PathType.OPEN : PathType.BLOCKED;
            }
        };
    }

    /** Whether a mob of two blocks that avoids water may stand there. */
    private static boolean standsOn(net.minecraft.world.level.block.state.BlockState... under) throws ReflectiveOperationException {
        var mob = Allocated.of(Walker.class);
        mob.avoidsWater = true;
        var search = new Navigation1710.Walk();
        search.mob = mob;
        for (var size : List.of("entityWidth", "entityDepth", "entityHeight")) Allocated.set(search, NodeEvaluator.class, size, 2);
        return mob.getPathfindingMalus(search.getPathTypeOfMob(under(mob, under), 0, 100, 0, mob)) >= 0.0F;
    }

    /** A path a mod asks the world for, for a mob that has just jumped or was set into the air: from the ground it can drop to. */
    @Test
    void groundWithinTheDropCarriesASearch() throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState(),
                new BlockPos(0, 66, 0), Blocks.SHORT_GRASS.defaultBlockState()));
        assertEquals(true, Navigation1710.groundBelow(level, new BlockPos(0, 65, 0), 3));
        assertEquals(true, Navigation1710.groundBelow(level, new BlockPos(0, 68, 0), 3), "three cells down, through grass");
        assertEquals(false, Navigation1710.groundBelow(level, new BlockPos(0, 69, 0), 3), "too deep");
        assertEquals(false, Navigation1710.groundBelow(level, new BlockPos(1, 65, 0), 3));
    }

    @Test
    void aHostedMobSearchesThatWay() throws ReflectiveOperationException {
        var mob = Allocated.of(Walker.class);
        Allocated.set(mob, LivingEntity.class, "attributes", new AttributeMap(AttributeSupplier.builder().add(Attributes.FOLLOW_RANGE, 16).build()));
        assertInstanceOf(Navigation1710.Walk.class, mob.createNavigation(null).getNodeEvaluator());
    }
}
