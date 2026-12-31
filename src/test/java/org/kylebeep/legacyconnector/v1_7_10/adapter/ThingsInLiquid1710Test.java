package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.ModLava1710;

/** What 1.7.10's entities did in a mod's liquid, by their own onUpdate; a liquid without a flow here. */
class ThingsInLiquid1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);

    /** Still, and pushing east when {@code pushes}. */
    static class Pool extends BlockFluidClassic {
        boolean pushes;
        /** Pushes east in the western cell and south in the eastern one. */
        boolean turns;

        Pool(String name, Material material) {
            this(new Fluid(name), material);
        }

        Pool(Fluid fluid, Material material) {
            super(fluid, material);
        }

        @Override
        public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.util.Vec3 vec) {
            if (pushes) vec.xCoord += 5;
            if (turns && x == AT.getX()) vec.xCoord += 5;
            if (turns && x != AT.getX()) vec.zCoord += 5;
        }
    }

    private static Pool water, lava, hot;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        water = hosted(new Pool("thingswater", Material.water));
        lava = hosted(new Pool("thingslava", Material.lava));
        hot = hosted(new Pool(new Fluid("thingshot").setTemperature(1300), Material.water));
    }

    private static <B extends Block> B hosted(B block) {
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        return block;
    }

    private static BlocksLevel level(Block liquid) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, ((net.minecraft.world.level.block.Block) liquid.mcc$modern).defaultBlockState())).withWorldData().withDamage().withServer();
    }

    private static <E extends Entity> E in(Block liquid, BlocksLevel level, E entity) {
        entity.setPos(3.5, 70.5, 5.5);
        entity.xo = 3.5;
        entity.yo = 70.5;
        entity.zo = 5.5;
        entity.tickCount = 1;
        entity.setDeltaMovement(MOVES);
        entity.fallDistance = 6;
        tell(level, AT, entity);
        return entity;
    }

    /** A dropped item is looked after once in each of its ticks, everything else by the blocks it touches. */
    private static void tell(BlocksLevel level, BlockPos at, Entity entity) {
        if (entity instanceof ItemEntity item) ModLava1710.itemTick(item);
        else level.getBlockState(at).entityInside(level, at, entity);
    }

    private static void moves(double x, double y, double z, Entity entity) {
        Vec3 v = entity.getDeltaMovement();
        assertEquals(x, v.x, 1e-6);
        assertEquals(y, v.y, 1e-6);
        assertEquals(z, v.z, 1e-6);
    }

    @Test
    void waterDoesNotSlowWhatTheOldGameDidNotSlow() throws ReflectiveOperationException {
        var level = level(water);
        var item = in(water, level, new ItemEntity(EntityType.ITEM, level));
        moves(0.1, -0.2, 0.3, item);
        assertEquals(6, item.fallDistance, "an item's own handleWaterMovement only pushed");
        moves(0.1, -0.2, 0.3, in(water, level, new ExperienceOrb(EntityType.EXPERIENCE_ORB, level)));
        moves(0.1, -0.2, 0.3, in(water, level, new PrimedTnt(EntityType.TNT, level)));
    }

    /** Forge's fluid blocks did nothing of their own to what is in them, however hot the fluid. */
    @Test
    void aHotLiquidOfTheWaterMaterialNeitherSlowsNorBurns() throws ReflectiveOperationException {
        var item = in(hot, level(hot), new ItemEntity(EntityType.ITEM, level(hot)));
        moves(0.1, -0.2, 0.3, item);
        assertTrue(item.getRemainingFireTicks() <= 0);
    }

    @Test
    void waterPushesThem() throws ReflectiveOperationException {
        var level = level(water);
        water.pushes = true;
        try {
            moves(0.114, -0.2, 0.3, in(water, level, new ItemEntity(EntityType.ITEM, level)));
        } finally {
            water.pushes = false;
        }
    }

    /** 0.8 of the motion in water where it is 0.99 in air; the arrow has done its 0.99 and its fall of 0.05 by then. */
    @Test
    void arrowsAndThrownThingsKeepLessOfTheirMotion() throws ReflectiveOperationException {
        var level = level(water);
        var arrow = in(water, level, new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, level));
        moves(0.1 / 0.99 * 0.8, (-0.2 + 0.05) / 0.99 * 0.8 - 0.05, 0.3 / 0.99 * 0.8, arrow);
        var ball = in(water, level, new net.minecraft.world.entity.projectile.Snowball(EntityType.SNOWBALL, level));
        ball.setDeltaMovement(ball.getDeltaMovement().scale(0.99));
        moves(0.08, -0.16, 0.24, ball);
    }

    /** Tells every block the entity's box touches, in the game's order. */
    private static Vec3 touching(BlocksLevel level, Entity entity, double x, double y) {
        entity.setPos(x, y, 5.5);
        entity.xo = x;
        entity.yo = y;
        entity.zo = 5.5;
        entity.tickCount = 25;
        entity.setDeltaMovement(MOVES);
        if (entity instanceof ItemEntity) {
            tell(level, AT, entity);
            return entity.getDeltaMovement();
        }
        var box = entity.getBoundingBox().deflate(1.0E-7);
        for (var at : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            level.getBlockState(at).entityInside(level, at.immutable(), entity);
        }
        return entity.getDeltaMovement();
    }

    /** Only the cell of the position throws up, whichever cell of lava is met first. */
    @Test
    void lavaThrowsUpWhatLiesAcrossTwoCells() throws ReflectiveOperationException {
        var state = ((net.minecraft.world.level.block.Block) lava.mcc$modern).defaultBlockState();
        var both = BlocksLevel.of(Map.of(AT, state, AT.east(), state)).withWorldData().withDamage().withServer();
        for (double x : new double[] {3.95, 4.05}) {
            assertEquals(0.2 * 0.98, touching(both, new ItemEntity(EntityType.ITEM, both), x, 70.5).y, 1e-6, "item at " + x);
            assertEquals(0.2, touching(both, new ExperienceOrb(EntityType.EXPERIENCE_ORB, both), x, 70.2).y * 0.98 - 0.03, 1e-6, "orb at " + x);
        }
        var west = BlocksLevel.of(Map.of(AT, state)).withWorldData().withDamage().withServer();
        assertEquals(MOVES, touching(west, new ItemEntity(EntityType.ITEM, west), 4.05, 70.5), "its position is beside the lava");
        assertEquals(MOVES, touching(west, new ItemEntity(EntityType.ITEM, west), 3.5, 70.95), "its middle is above the lava");
    }

    @Test
    void lavaThrowsUpItemsAndOrbsAndPushesNothing() throws ReflectiveOperationException {
        var level = level(lava);
        lava.pushes = true;
        try {
            moves(0.1, -0.2, 0.3, in(lava, level, new PrimedTnt(EntityType.TNT, level)));
            var item = new ItemEntity(EntityType.ITEM, level);
            moves(0.1, -0.2, 0.3, in(lava, level, item));
            assertEquals(3, item.fallDistance, "halved a tick, not forgotten");
            var falling = new ItemEntity(EntityType.ITEM, level);
            falling.setPos(3.5, 70.5, 5.5);
            falling.yo = 71.2;
            falling.xo = 3.5;
            falling.zo = 5.5;
            falling.setDeltaMovement(MOVES);
            tell(level, AT, falling);
            assertEquals(0.2 * 0.98, falling.getDeltaMovement().y, 1e-6);
            assertTrue(Math.abs(falling.getDeltaMovement().x) <= 0.2 && Math.abs(falling.getDeltaMovement().z) <= 0.2);
            var orb = in(lava, level, new ExperienceOrb(EntityType.EXPERIENCE_ORB, level));
            assertEquals(0.2, orb.getDeltaMovement().y * 0.98 - 0.03, 1e-6, "its next step");
        } finally {
            lava.pushes = false;
        }
    }

    private static BlockState state(Block block) {
        return ((net.minecraft.world.level.block.Block) block.mcc$modern).defaultBlockState();
    }

    private static BlocksLevel two(BlockState west, BlockState east) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, west, AT.east(), east)).withWorldData().withDamage().withServer();
    }

    /** World.handleMaterialAcceleration added up what every cell gives and took 0.014 of the sum's direction. */
    @Test
    void theFlowOfEveryCellCounts() throws ReflectiveOperationException {
        var level = two(state(water), state(water));
        water.turns = true;
        try {
            double part = 0.014 / Math.sqrt(2);
            var tnt = new PrimedTnt(EntityType.TNT, level);
            touching(level, tnt, 4, 70);
            moves(0.1 + part, -0.2, 0.3 + part, tnt);
            var item = new ItemEntity(EntityType.ITEM, level);
            touching(level, item, 4, 70.5);
            moves(0.1 + part, -0.2, 0.3 + part, item);
        } finally {
            water.turns = false;
        }
    }

    /** Both were asked for in each tick: water put the fire out, then lava lit it again. */
    @Test
    void waterBesideLavaDoesNotHideTheLava() throws ReflectiveOperationException {
        for (boolean waterFirst : new boolean[] {true, false}) {
            var level = two(state(waterFirst ? water : lava), state(waterFirst ? lava : water));
            var arrow = new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, level);
            arrow.fallDistance = 6;
            touching(level, arrow, 4, 70.5);
            moves(0.1 / 0.99 * 0.8, (-0.2 + 0.05) / 0.99 * 0.8 - 0.05, 0.3 / 0.99 * 0.8, arrow);
            assertTrue(arrow.getRemainingFireTicks() > 0, "water first: " + waterFirst);
            assertEquals(0, arrow.fallDistance);
        }
    }

    /** {@code ticksExisted % 25 == 0}, moving or not; on the ground the throw is turned round and only slides. */
    @Test
    void anItemAtRestIsThrownEvery25thTick() throws ReflectiveOperationException {
        var level = level(lava);
        for (boolean ground : new boolean[] {false, true}) {
            var item = new ItemEntity(EntityType.ITEM, level);
            item.setPos(3.5, 70.5, 5.5);
            item.xo = 3.5;
            item.yo = 70.5;
            item.zo = 5.5;
            item.setInvulnerable(true);
            item.setOnGround(ground);
            var thrown = new java.util.ArrayList<Integer>();
            for (int tick = 1; tick <= 60; tick++) {
                item.tickCount = tick;
                item.setDeltaMovement(Vec3.ZERO);
                ModLava1710.itemTick(item);
                if (item.getDeltaMovement().equals(Vec3.ZERO)) continue;
                thrown.add(tick);
                assertEquals(ground ? 0 : 0.2 * 0.98, item.getDeltaMovement().y, 1e-6);
            }
            assertEquals(java.util.List.of(25, 50), thrown);
            assertTrue(item.getRemainingFireTicks() > 0);
        }
    }

    /** A living thing of the modern game, with the view slot a mixin gives it in the game. */
    private static final class Walker extends net.minecraft.world.entity.PathfinderMob implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Walker(net.minecraft.world.level.Level level) {
            super(EntityType.ZOMBIE, level);
        }

        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static Walker walker(BlocksLevel level, double y) {
        var walker = new Walker(level);
        walker.setPos(3.5, y, 5.5);
        walker.xo = 3.5;
        walker.yo = y;
        walker.zo = 5.5;
        walker.setDeltaMovement(MOVES);
        walker.fallDistance = 6;
        return walker;
    }

    /** 0.8 of the motion and 0.02 of a fall; the modern fall of 0.08 follows in the same tick. */
    @Test
    void aLivingThingSinksSlowlyAndClimbsOutAtAWall() throws ReflectiveOperationException {
        var level = level(water);
        var walker = walker(level, 70);
        tell(level, AT, walker);
        moves(0.08, -0.16 - 0.02 + 0.08, 0.24, walker);
        assertEquals(0, walker.fallDistance);
        var low = walker(level, 70.2);
        low.horizontalCollision = true;
        tell(level, AT, low);
        assertEquals(-0.1, low.getDeltaMovement().y, 1e-6, "still water half a block up");
        var high = walker(level, 70.58);
        high.yo = 70.6;
        high.horizontalCollision = true;
        tell(level, AT, high);
        assertEquals(0.3, (high.getDeltaMovement().y - 0.08) * 0.98, 1e-6, "as it moves after the game's own fall and drag");
    }

    /** Mods ask the player and the game's mobs, too. */
    @Test
    void theGamesOwnAnswerForAModsLiquid() throws ReflectiveOperationException {
        var swimmer = EntityBridge.wrap(walker(level(water), 70));
        assertTrue(swimmer.isInWater());
        assertFalse(swimmer.handleLavaMovement());
        var burning = EntityBridge.wrap(walker(level(lava), 70));
        assertTrue(burning.handleLavaMovement());
        assertFalse(burning.isInWater());
        assertFalse(EntityBridge.wrap(walker(level(water), 72)).isInWater());
    }

    /** The game's entities in its own liquids are the game's alone, though mods' liquids exist. */
    @Test
    void nothingIsDoneInTheGamesLiquids() throws ReflectiveOperationException {
        for (var block : java.util.List.of(net.minecraft.world.level.block.Blocks.WATER, net.minecraft.world.level.block.Blocks.LAVA)) {
            var level = two(block.defaultBlockState(), block.defaultBlockState());
            for (int tick : new int[] {1, 25}) {
                var item = in(water, level, new ItemEntity(EntityType.ITEM, level));
                item.tickCount = tick;
                ModLava1710.itemTick(item);
                assertEquals(MOVES, item.getDeltaMovement());
                assertEquals(6, item.fallDistance);
                assertTrue(item.getRemainingFireTicks() <= 0);
            }
            var walker = walker(level, 70);
            var view = EntityBridge.wrap(walker);
            assertEquals(walker.isInWater(), view.isInWater());
            assertEquals(walker.isInLava(), view.handleLavaMovement());
            assertEquals(MOVES, walker.getDeltaMovement());
        }
    }
}
