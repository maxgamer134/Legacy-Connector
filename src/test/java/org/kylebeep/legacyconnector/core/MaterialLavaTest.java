package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;

/** 1.7.10's lava (1.12.2: MaterialLava1122Test): Entity.handleLavaMovement, EntityLivingBase.moveEntityWithHeading, EntityItem.onUpdate. */
class MaterialLavaTest {
    private static final BlockPos AT = new BlockPos(3, 70, 5);
    private static final Vec3 MOVES = new Vec3(0.1, -0.2, 0.3);
    private static BlockState water, lava;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        water = hosted(new BlockFluidClassic(new Fluid("besidelava"), Material.water));
        lava = hosted(new BlockFluidClassic(new Fluid("foundlava"), Material.lava));
    }

    private static BlockState hosted(Block block) {
        var modern = LegacyBlockAdapter.create(block).block();
        block.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    private static BlocksLevel level(BlockState state) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, state)).withWorldData().withDamage().withServer();
    }

    private static <E extends Entity> E at(double x, double y, E entity) {
        entity.setPos(x, y, 5.5);
        entity.xo = x;
        entity.yo = y;
        entity.zo = 5.5;
        entity.tickCount = 1;
        entity.setDeltaMovement(MOVES);
        return entity;
    }

    private static double depth(double x, double y, Entity entity) {
        return MaterialLava.depth(at(x, y, entity));
    }

    /** The box counts without 0.4 at its bottom and top and 0.1 at its sides. */
    @Test
    void whoIsInItByTheOldBox() throws ReflectiveOperationException {
        var level = level(lava);
        var pig = new Pig(EntityType.PIG, level);
        assertEquals(0.7, depth(3.5, 70.3, pig), 1e-6);
        assertTrue(depth(3.5, 70.59, pig) > pig.getFluidJumpThreshold(), "deep enough to swim up");
        assertEquals(0, depth(3.5, 70.61, pig));
        assertTrue(depth(4.34, 70.3, pig) > 0, "0.11 of it over the lava");
        assertEquals(0, depth(4.36, 70.3, pig), "0.09 of it over the lava");
        assertTrue(depth(3.5, 70.3, new ItemEntity(EntityType.ITEM, level)) > 0);
        assertEquals(0, depth(3.5, 70.3, new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT, level)), "it never looked");
        assertEquals(0, depth(3.5, 70.3, new net.minecraft.world.entity.vehicle.Minecart(EntityType.MINECART, level)), "nor did a cart");
        for (var other : List.of(water, Blocks.LAVA.defaultBlockState(), Blocks.STONE.defaultBlockState()))
            assertEquals(0, depth(3.5, 70.3, new Pig(EntityType.PIG, level(other))), other.toString());
        assertEquals(MOVES, pig.getDeltaMovement(), "lava carries nobody");
    }

    /** Half of the motion and a fall of 0.02, after a move by all of it. */
    @Test
    void aLivingThingHasTheOldMotion() throws ReflectiveOperationException {
        var pig = at(3.5, 70.5, new Pig(EntityType.PIG, level(lava)));
        MaterialWater1710.travel(pig, Vec3.ZERO, true);
        assertEquals(70.3, pig.getY(), 1e-6);
        assertEquals(0.05, pig.getDeltaMovement().x, 1e-6);
        assertEquals(-0.12, pig.getDeltaMovement().y, 1e-6);
        assertEquals(0.15, pig.getDeltaMovement().z, 1e-6);
        // it pushes itself by 0.02, a mob of the game too
        var still = at(3.5, 70.5, new Pig(EntityType.PIG, level(lava)));
        still.setDeltaMovement(Vec3.ZERO);
        MaterialWater1710.travel(still, new Vec3(0, 0, 1), true);
        assertEquals(0.01, still.getDeltaMovement().horizontalDistance(), 1e-6);
    }

    /** It climbs out at a wall as from water, but not while there is lava above. */
    @Test
    void itHopsOutAtAnEdge() throws ReflectiveOperationException {
        for (double[] c : new double[][] {{70.55, 0.3}, {70.2, -0.02}}) {
            var level = level(lava);
            level.put(AT.east(), Blocks.STONE.defaultBlockState());
            var pig = at(3.5, c[0], new Pig(EntityType.PIG, level));
            pig.setDeltaMovement(0.3, 0, 0);
            MaterialWater1710.travel(pig, Vec3.ZERO, true);
            assertTrue(pig.horizontalCollision);
            assertEquals(c[1], pig.getDeltaMovement().y, 1e-6, "from " + c[0]);
        }
    }

    /** {@code ticksExisted % 25 == 0}, moving or not; on the ground the throw is turned round and only slides. */
    @Test
    void anItemAtRestIsThrownEvery25thTick() throws ReflectiveOperationException {
        var level = level(lava);
        for (boolean ground : new boolean[] {false, true}) {
            var item = at(3.5, 70.5, new ItemEntity(EntityType.ITEM, level));
            item.setOnGround(ground);
            var thrown = new ArrayList<Integer>();
            for (int tick = 1; tick <= 60; tick++) {
                item.tickCount = tick;
                item.setDeltaMovement(Vec3.ZERO);
                MaterialLava.itemTick(item);
                if (item.getDeltaMovement().equals(Vec3.ZERO)) continue;
                thrown.add(tick);
                assertEquals(ground ? 0 : 0.2 * 0.98, item.getDeltaMovement().y, 1e-6);
            }
            assertEquals(List.of(25, 50), thrown);
        }
    }

    private static Vec3 ticked(BlocksLevel level, double x, double y, int tick, double from) {
        var item = at(x, y, new ItemEntity(EntityType.ITEM, level));
        item.tickCount = tick;
        item.yo = from;
        MaterialLava.itemTick(item);
        return item.getDeltaMovement();
    }

    /** By the cell its middle is in, when it came into another one. */
    @Test
    void anItemIsThrownByTheCellItsMiddleIsIn() throws ReflectiveOperationException {
        var level = level(lava);
        assertEquals(0.2 * 0.98, ticked(level, 3.5, 70.5, 1, 71.2).y, 1e-6, "it fell in");
        assertEquals(MOVES, ticked(level, 3.5, 70.5, 1, 70.6), "it stayed in its cell");
        assertEquals(MOVES, ticked(level, 4.05, 70.5, 25, 70.5), "its middle is beside the lava");
        assertEquals(MOVES, ticked(level, 3.5, 70.95, 25, 70.95), "its middle is above the lava");
        for (var games : List.of(Blocks.LAVA, Blocks.WATER)) assertEquals(MOVES, ticked(level(games.defaultBlockState()), 3.5, 70.5, 25, 71.2), "the game's own");
    }

    /** PathFinder.func_82565_a: no way leads through it; SpawnerAnimals: nothing spawns in a liquid. */
    @Test
    void aPathFindsLavaAndNothingSpawnsInALiquid() throws ReflectiveOperationException {
        var level = level(lava);
        assertEquals(net.minecraft.world.level.pathfinder.PathType.LAVA, lava.getBlockPathType(level, AT, null));
        assertTrue(water.getBlockPathType(level(water), AT, null) != net.minecraft.world.level.pathfinder.PathType.LAVA);
        for (var liquid : List.of(water, lava)) assertTrue(LegacyBlockAdapter.liquid(liquid));
        assertTrue(!LegacyBlockAdapter.liquid(Blocks.LAVA.defaultBlockState()));
        assertTrue(!LegacyBlockAdapter.liquid(hosted(new Block(Material.rock) {})));
    }

    /** What the mixins count on. */
    @Test
    void theGameStillAsksWhereTheMixinsAnswer() throws Exception {
        for (String asked : new String[] {"isInWater", "isInLava"}) assertEquals(1, calls("net/minecraft/world/entity/item/ItemEntity", "tick", asked), asked);
        assertEquals(boolean.class, net.minecraft.world.level.NaturalSpawner.class.getDeclaredMethod("isValidEmptySpawnBlock", net.minecraft.world.level.BlockGetter.class,
                BlockPos.class, BlockState.class, net.minecraft.world.level.material.FluidState.class, EntityType.class).getReturnType());
        assertEquals(boolean.class, Entity.class.getDeclaredMethod("isEyeInFluid", net.minecraft.tags.TagKey.class).getReturnType());
        try (var in = MaterialLavaTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String listed = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            for (String mixin : new String[] {"ItemModsLiquidMixin", "SpawnInOldLiquidMixin", "EntityModsWater1710Mixin"}) assertTrue(listed.contains('"' + mixin + '"'), mixin);
        }
    }

    private static int calls(String owner, String method, String called) throws java.io.IOException {
        int[] n = {0};
        try (var in = MaterialLavaTest.class.getResourceAsStream('/' + owner + ".class")) {
            new org.objectweb.asm.ClassReader(in).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String d, String signature, String[] exceptions) {
                    return !name.equals(method) ? null : new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int op, String o, String name, String d, boolean itf) {
                            if (o.equals(owner) && name.equals(called)) n[0]++;
                        }
                    };
                }
            }, org.objectweb.asm.ClassReader.SKIP_FRAMES);
        }
        return n[0];
    }
}
