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
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.7.10's entities did in a mod's liquid, by their own onUpdate; a liquid without a flow here. */
class ThingsInLiquid1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);

    /** Still, and pushing east when {@code pushes}. */
    static class Pool extends BlockFluidClassic {
        boolean pushes;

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
        }
    }

    private static Pool water, lava, hot;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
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
        level.getBlockState(AT).entityInside(level, AT, entity);
        return entity;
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
            var item = in(water, level, new ItemEntity(EntityType.ITEM, level));
            moves(0.1, -0.2, 0.3, item); // the look for water at the start of its tick pushes, not the touch
            org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710.depth(item, true);
            moves(0.114, -0.2, 0.3, item);
        } finally {
            water.pushes = false;
        }
    }

    /** They lose their motion in their own update, which finds the water by itself: here it would be lost twice. */
    @Test
    void theTouchLeavesArrowsAndThrownThingsAlone() throws ReflectiveOperationException {
        var level = level(water);
        moves(0.1, -0.2, 0.3, in(water, level, new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, level)));
        moves(0.1, -0.2, 0.3, in(water, level, new net.minecraft.world.entity.projectile.Snowball(EntityType.SNOWBALL, level)));
        moves(0.1, -0.2, 0.3, in(water, level, new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level)));
    }

    /** Tells every block the entity's box touches, in the game's order. */
    private static Vec3 touching(BlocksLevel level, Entity entity, double x, double y) {
        entity.setPos(x, y, 5.5);
        entity.xo = x;
        entity.yo = y;
        entity.zo = 5.5;
        entity.tickCount = 25;
        entity.setDeltaMovement(MOVES);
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
            assertEquals(0.2, touching(both, new ItemEntity(EntityType.ITEM, both), x, 70.5).y, 1e-6, "item at " + x);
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
            level.getBlockState(AT).entityInside(level, AT, falling);
            assertEquals(0.2, falling.getDeltaMovement().y, 1e-6);
            assertTrue(Math.abs(falling.getDeltaMovement().x) <= 0.2 && Math.abs(falling.getDeltaMovement().z) <= 0.2);
            var orb = in(lava, level, new ExperienceOrb(EntityType.EXPERIENCE_ORB, level));
            assertEquals(0.2, orb.getDeltaMovement().y * 0.98 - 0.03, 1e-6, "its next step");
        } finally {
            lava.pushes = false;
        }
    }

    private static <E extends Entity> E at(BlocksLevel level, double y, E entity) {
        entity.setPos(3.5, y, 5.5);
        entity.xo = 3.5;
        entity.yo = y;
        entity.zo = 5.5;
        entity.tickCount = 1;
        entity.setDeltaMovement(MOVES);
        level.getBlockState(AT).entityInside(level, AT, entity);
        return entity;
    }

    /** EntityBoat.onUpdate: five slices of the box, 0.125 lower than it is; 0.04 is what the game's boat falls before its next move. */
    @Test
    void aBoatFloats() throws ReflectiveOperationException {
        var level = level(water);
        moves(0.1, -0.2 * 0.95 / 2 + 0.007 + 0.04, 0.3, at(level, 70.3, new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level)));
        // three of five in the water
        moves(0.1, -0.2 * 0.95 + 0.04 * (0.6 * 2 - 1) + 0.04, 0.3, at(level, 70.85, new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level)));
    }

    /** Beside a wall the current goes down: Entity.onEntityUpdate takes it up before EntityBoat.onUpdate halves the fall, and once a tick. */
    @Test
    void theCurrentPushesABoatBeforeTheWaterLifts() throws ReflectiveOperationException {
        var down = hosted(new Pool("thingsdown", Material.water) {
            @Override
            public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
                    legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.util.Vec3 vec) {
                vec.yCoord -= 6;
            }
        });
        var level = level(down);
        double y = (-0.2 * 0.95 - 0.014) / 2 + 0.007 + 0.04;
        var boat = at(level, 70.3, new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level));
        moves(0.1, y, 0.3, boat);
        assertTrue(org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710.depth(boat, true) > 0);
        moves(0.1, y, 0.3, boat);
    }

    private static <E extends net.minecraft.world.entity.LivingEntity> E unhurt(E entity) {
        entity.setInvulnerable(true);
        return entity;
    }

    /** moveEntityWithHeading in lava: 0.5 of the motion and a fall of 0.02; what the game's air does to it next (LivingEntity.travel) comes on top of nothing. */
    @Test
    void aLivingThingHasTheLavasMotionOnly() throws ReflectiveOperationException {
        var level = level(lava);
        var pig = at(level, 70.3, unhurt(new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level)));
        assertEquals(-0.2 * 0.5 - 0.02, (pig.getDeltaMovement().y - pig.getGravity()) * 0.98, 1e-6);
        assertEquals(0.1 * 0.5, pig.getDeltaMovement().x * 0.91, 1e-6);
        assertEquals(0.3 * 0.5, pig.getDeltaMovement().z * 0.91, 1e-6);
        var swims = unhurt(new net.minecraft.world.entity.animal.Pig(EntityType.PIG, level));
        swims.setJumping(true);
        assertEquals(-0.2 * 0.5 - 0.02 + 0.04, (at(level, 70.3, swims).getDeltaMovement().y - swims.getGravity()) * 0.98, 1e-6);
    }

    /** EntityFlying.moveEntityWithHeading: half of the motion in lava and no fall, so no lift against one either. */
    @Test
    void aFlyingMobIsSlowedAndNotLifted() throws ReflectiveOperationException {
        var level = level(lava);
        var ghast = at(level, 70.3, unhurt(new net.minecraft.world.entity.monster.Ghast(EntityType.GHAST, level)));
        assertEquals(-0.2 * 0.5, ghast.getDeltaMovement().y * 0.91, 1e-6);
        assertEquals(0.1 * 0.5, ghast.getDeltaMovement().x * 0.91, 1e-6);
    }

    /** The old lift leaves room for the game's fall only, so the game's own lift has to stay out wherever the old one works, and nowhere else. */
    @Test
    void theGamesOwnLiftStaysOutOfAModsWater() throws ReflectiveOperationException {
        var level = level(water);
        var boat = new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level);
        for (double y : new double[] {70.3, 70.85}) {
            boat.setPos(3.5, y, 5.5);
            assertTrue(org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710.moves(boat), "in the water at " + y);
        }
        boat.setPos(3.5, 71.0, 5.5);
        assertFalse(org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710.moves(boat), "above it");
        var plain = BlocksLevel.of(Map.of(AT, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState()));
        var other = new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, plain);
        other.setPos(3.5, 70.3, 5.5);
        assertFalse(org.kylebeep.legacyconnector.v1_7_10.bridge.BoatWater1710.moves(other), "the game's water lifts it itself");
        // what the mixin names
        assertEquals(void.class, net.minecraft.world.entity.vehicle.Boat.class.getDeclaredMethod("floatBoat").getReturnType());
        for (String field : new String[] {"status", "oldStatus"})
            assertEquals(net.minecraft.world.entity.vehicle.Boat.Status.class, net.minecraft.world.entity.vehicle.Boat.class.getDeclaredField(field).getType());
    }

    /** EntityFishHook.onUpdate: lifted by the slices in the water, 0.8 of the fall, 0.9 of all; the game's hook goes on with 0.92 and a fall of 0.03. */
    @Test
    void aFishingHookFloats() throws ReflectiveOperationException {
        var level = level(water);
        for (double[] c : new double[][] {{70.5, 1}, {70.88, 0.6}}) {
            var hook = at(level, c[0], new net.minecraft.world.entity.projectile.FishingHook(EntityType.FISHING_BOBBER, level));
            Vec3 next = hook.getDeltaMovement().scale(0.92).add(0, -0.03, 0);
            assertEquals(0.1 * 0.92 * 0.9, next.x, 1e-6);
            assertEquals((-0.2 + 0.04 * (c[1] * 2 - 1)) * 0.8 * 0.92 * 0.9, next.y, 1e-6);
            assertEquals(0.3 * 0.92 * 0.9, next.z, 1e-6);
        }
    }

    /** A liquid that pulls down whatever touches it, block by block, as thick oil does. */
    static final class Thick extends Pool {
        Thick() {
            super("thingsthick", Material.water);
        }

        @Override
        public void onEntityCollidedWithBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
            Entity e = entity.mcc$entity;
            Vec3 v = e.getDeltaMovement();
            double down = Math.min(0, v.y);
            e.setDeltaMovement(v.x, (down < -0.05 ? down * 0.05 : down) - 0.05, v.z);
        }
    }

    /** The game's boat with what the mixin gives an entity. */
    private static final class ThickBoat extends net.minecraft.world.entity.vehicle.Boat implements org.kylebeep.legacyconnector.core.LiquidLast {
        private boolean telling;
        private Runnable waiting;

        ThickBoat(net.minecraft.world.level.Level level) {
            super(EntityType.BOAT, level);
        }

        @Override
        public boolean legacyconnector$telling() {
            return telling;
        }

        @Override
        public void legacyconnector$setTelling(boolean telling) {
            this.telling = telling;
        }

        @Override
        public Runnable legacyconnector$waiting() {
            return waiting;
        }

        @Override
        public void legacyconnector$setWaiting(Runnable motion) {
            waiting = motion;
        }
    }

    private static double pulled(double y) {
        y = Math.min(0, y);
        return (y < -0.05 ? y * 0.05 : y) - 0.05;
    }

    /** EntityBoat.onUpdate: moveEntity, in which all four cells pull, then 0.95 and the lift. The boat of today asks its blocks twice in a tick. */
    @Test
    void aThickLiquidPullsBeforeTheWaterLifts() throws ReflectiveOperationException {
        var thick = hosted(new Thick());
        var state = ((net.minecraft.world.level.block.Block) thick.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state, AT.east(), state, AT.south(), state, AT.south().east(), state)).withWorldData().withDamage().withServer();
        var boat = new ThickBoat(level);
        boat.setPos(4, 70.3, 6);
        boat.setDeltaMovement(MOVES);
        Runnable blocks = () -> {
            for (var at : new BlockPos[] {AT, AT.south(), AT.east(), AT.south().east()}) level.getBlockState(at).entityInside(level, at, boat);
        };
        double y = pulled(pulled(pulled(pulled(MOVES.y)))) * 0.95 / 2 + 0.007 + 0.04;
        org.kylebeep.legacyconnector.core.LiquidLast.tell(boat, blocks);
        moves(0.1, y, 0.3, boat);
        org.kylebeep.legacyconnector.core.LiquidLast.tell(boat, blocks);
        moves(0.1, y, 0.3, boat);
        assertTrue(boat.waiting == null && !boat.telling);
    }

    /** The game itself tells the blocks through {@code Entity.checkInsideBlocks}, which has to keep its name for the mixin. */
    @Test
    void theMixinIsListed() throws Exception {
        try (var in = ThingsInLiquid1710Test.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("\"EntityLiquidLastMixin\""));
        }
        assertEquals(void.class, Entity.class.getDeclaredMethod("checkInsideBlocks").getReturnType());
    }
}
