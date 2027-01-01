package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Drifters1710;

/** A mod's own entities in a mod's water, which 1.7.10 found by its material: numbers from the onUpdate of the game's classes they extend. */
class ModWater1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);

    /** Still, and pushing east when {@code pushes}. */
    static class Pool extends BlockFluidClassic {
        boolean pushes;

        Pool() {
            super(new Fluid("modwaterpool"), Material.water);
        }

        @Override
        public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, Entity entity,
                legacyconnector.v1_7_10.net.minecraft.util.Vec3 vec) {
            if (pushes) vec.xCoord += 5;
        }
    }

    private static Pool pool;
    private static BlockState mods;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        pool = new Pool();
        pool.mcc$modern = LegacyBlockAdapter.create(pool).block();
        mods = ((Block) pool.mcc$modern).defaultBlockState();
    }

    // The mixin that gives entities their view slot is not applied in a unit test.
    private static final class ArrowHost extends LegacyProjectileHost implements LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        ArrowHost(Level level) {
            super((EntityType) EntityType.ARROW, level, null);
        }

        @Override public void mcc$setSize(float width, float height) {}
        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static final class BallHost extends LegacyProjectileHost implements LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        BallHost(Level level) {
            super((EntityType) EntityType.SNOWBALL, level, null);
        }

        @Override public void mcc$setSize(float width, float height) {}
        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static final class ItemHost extends LegacyItemHost implements LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        ItemHost(Level level) {
            super((EntityType) EntityType.ITEM, level, null);
        }

        @Override public void mcc$setSize(float width, float height) {}
        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static final class CrateHost extends LegacyEntityHost implements LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        CrateHost(Level level) {
            super((EntityType) EntityType.TNT, level, null);
        }

        @Override public void mcc$setSize(float width, float height) {}
        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static BlocksLevel level(BlockState filled) throws ReflectiveOperationException {
        return BlocksLevel.of(filled == null ? Map.of() : Map.of(AT, filled)).withWorldData().withDamage().withServer();
    }

    private static <T extends Entity> T hosted(Class<T> type, Class<?> hostClass, net.minecraft.world.entity.Entity host) throws ReflectiveOperationException {
        var legacy = LegacyHosts.construct(type, (LegacyHost) host, host.level());
        assertNotNull(legacy, "constructed");
        Allocated.set(host, hostClass, "legacy", legacy);
        EntityBridge.bind(legacy, host);
        assertTrue(legacy.mcc$hosted());
        host.setPos(3.3, 70.5, 5.3);
        host.setDeltaMovement(MOVES);
        host.fallDistance = 6;
        host.setRemainingFireTicks(41);
        return type.cast(legacy);
    }

    private static Drifters1710.Dart dart(BlockState filled) throws ReflectiveOperationException {
        return hosted(Drifters1710.Dart.class, LegacyProjectileHost.class, new ArrowHost(level(filled)));
    }

    private static void moves(double x, double y, double z, Entity entity) {
        Vec3 v = entity.mcc$entity.getDeltaMovement();
        assertEquals(x, v.x, 1e-6);
        assertEquals(y, v.y, 1e-6);
        assertEquals(z, v.z, 1e-6);
    }

    /** One tick of an arrow whose motion is cut to {@code kept}. */
    private static void arrowKeeps(double kept, BlockState filled) throws ReflectiveOperationException {
        var dart = dart(filled);
        dart.onUpdate();
        moves(0.1 * kept, -0.2 * kept - 0.05, 0.3 * kept, dart);
        assertEquals(filled != null, dart.isInWater());
        assertEquals(filled == null, dart.mcc$entity.getRemainingFireTicks() > 0, "water puts it out");
    }

    @Test
    void anArrowInTheAir() throws ReflectiveOperationException {
        arrowKeeps(0.99, null);
    }

    @Test
    void anArrowInTheGamesWater() throws ReflectiveOperationException {
        arrowKeeps(0.8, Blocks.WATER.defaultBlockState());
    }

    @Test
    void anArrowInAModsWater() throws ReflectiveOperationException {
        arrowKeeps(0.8, mods);
    }

    @Test
    void aThrownThingInAModsWater() throws ReflectiveOperationException {
        var pebble = hosted(Drifters1710.Pebble.class, LegacyProjectileHost.class, new BallHost(level(mods)));
        pebble.onUpdate();
        moves(0.08, -0.16 - 0.03, 0.24, pebble);
        assertTrue(pebble.isInWater());
    }

    /** At the start of the tick, once. */
    @Test
    void theFlowCarriesItAlongOnce() throws ReflectiveOperationException {
        var dart = dart(mods);
        pool.pushes = true;
        try {
            dart.onUpdate();
        } finally {
            pool.pushes = false;
        }
        moves(0.114 * 0.8, -0.2 * 0.8 - 0.05, 0.3 * 0.8, dart);
    }

    /** The box handleWaterMovement looked in: 0.401 off both ends, inside out for an arrow, which finds nothing where no cell lies between. */
    @Test
    void theOldBoxIsLookedIn() throws ReflectiveOperationException {
        var dart = dart(mods);
        assertTrue(ModWater1710.touches(dart));
        dart.mcc$entity.setPos(3.3, 70.7, 5.3);
        assertFalse(ModWater1710.touches(dart));
        dart.mcc$entity.setPos(3.3, 70.95, 5.3);
        assertFalse(ModWater1710.touches(dart), "it looks in the cell above");
        dart.mcc$entity.setPos(2.6, 70.5, 5.3);
        assertFalse(ModWater1710.touches(dart), "beside it");
    }

    /** EntityItem.handleWaterMovement only pushed: no field, no splash, and the fire stayed. */
    @Test
    void anItemIsOnlyPushed() throws ReflectiveOperationException {
        var loot = hosted(Drifters1710.Loot.class, LegacyItemHost.class, new ItemHost(level(mods)));
        pool.pushes = true;
        try {
            loot.mcc$entity.baseTick();
        } finally {
            pool.pushes = false;
        }
        moves(0.114, -0.2, 0.3, loot);
        assertFalse(loot.isInWater());
        assertTrue(loot.mcc$entity.getRemainingFireTicks() > 0);
    }

    @Test
    void anotherEntitySplashesOnceAndForgetsItsFall() throws ReflectiveOperationException {
        var crate = hosted(Drifters1710.Crate.class, LegacyEntityHost.class, new CrateHost(level(mods)));
        var host = crate.mcc$entity;
        host.setPos(3.5, 80, 5.5);
        host.baseTick();
        assertFalse(crate.isInWater());
        assertEquals(6, host.fallDistance);
        host.setPos(3.5, 70.5, 5.5);
        host.baseTick();
        assertTrue(crate.isInWater());
        assertEquals(1, crate.splashes);
        assertEquals(0, host.fallDistance);
        assertTrue(host.getRemainingFireTicks() <= 0);
        host.baseTick();
        assertEquals(1, crate.splashes, "it is in the water already");
        host.setPos(3.5, 80, 5.5);
        host.baseTick();
        assertFalse(crate.isInWater());
    }

    /** What the blocks do to whom they touch at the end of a move is not for a mod's thing in water. */
    @Test
    void theBlockItselfDoesNothingToIt() throws ReflectiveOperationException {
        var dart = dart(mods);
        var level = dart.mcc$entity.level();
        level.getBlockState(AT).entityInside(level, AT, dart.mcc$entity);
        moves(0.1, -0.2, 0.3, dart);
    }

    /** The same method in the game's water, which the modern game would let it splash in and put its fire out. */
    @Test
    void anItemIsOnlyPushedByTheGamesWater() throws ReflectiveOperationException {
        var loot = hosted(Drifters1710.Loot.class, LegacyItemHost.class, new ItemHost(level(Blocks.WATER.defaultBlockState())));
        loot.mcc$entity.baseTick();
        assertFalse(loot.isInWater());
        assertEquals(6, loot.mcc$entity.fallDistance);
        assertTrue(loot.mcc$entity.getRemainingFireTicks() > 0);
    }

    /** The old look for water and the game's look for fluids both run then: another fluid carries the entity along in one of them only. */
    @Test
    void theFlowOfAnotherFluidCarriesOnce() throws ReflectiveOperationException {
        var lava = Blocks.LAVA.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, mods, AT.east(), lava, AT.east(2), lava.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 4)))
                .withWorldData().withDamage().withServer();
        var dart = hosted(Drifters1710.Dart.class, LegacyProjectileHost.class, new ArrowHost(level));
        var plain = new net.minecraft.world.entity.projectile.Arrow(EntityType.ARROW, level);
        for (var arrow : new net.minecraft.world.entity.Entity[] {dart.mcc$entity, plain}) {
            arrow.setPos(4.0, 70.5, 5.5);
            arrow.setDeltaMovement(MOVES);
            arrow.baseTick();
        }
        assertTrue(plain.getDeltaMovement().x > MOVES.x, "the lava flows");
        assertTrue(dart.isInWater());
        assertEquals(0, plain.getDeltaMovement().distanceTo(dart.mcc$entity.getDeltaMovement()), 1e-6);
    }
}
