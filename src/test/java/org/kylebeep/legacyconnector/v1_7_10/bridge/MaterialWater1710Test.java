package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacySwim;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** 1.7.10's "is this water" (Entity.handleWaterMovement, isInsideOfMaterial) and the motion of a living thing in it (moveEntityWithHeading). */
class MaterialWater1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    static final class Pool extends BlockFluidClassic {
        Pool(String name, Material material) {
            super(new Fluid(name), material);
        }

        @Override
        public void velocityToAddToEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.util.Vec3 vec) {
            if (x == AT.getX()) vec.xCoord += 5;
            else vec.zCoord += 5;
        }
    }

    private static BlockState water, lava;

    @BeforeAll
    static void boot() {
        GameForTests.entities();
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        water = hosted(new Pool("askedwater", Material.water));
        lava = hosted(new Pool("askedlava", Material.lava));
    }

    private static BlockState hosted(Block block) {
        var modern = LegacyBlockAdapter.create(block).block();
        block.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    private static BlocksLevel level(BlockState state) throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, state)).withWorldData().withDamage().withServer();
    }

    private static <E extends Entity> E at(double y, E entity) {
        entity.setPos(3.5, y, 5.5);
        entity.xo = 3.5;
        entity.yo = y;
        entity.zo = 5.5;
        entity.setDeltaMovement(Vec3.ZERO);
        return entity;
    }

    private static double depth(double y, Entity entity) {
        return MaterialWater1710.depth(at(y, entity), false);
    }

    /** The box counts without its lowest 0.4: whoever has climbed that far out is out. */
    @Test
    void aMobIsInItByTheOldBox() throws ReflectiveOperationException {
        var level = level(water);
        var pig = new Pig(EntityType.PIG, level);
        assertEquals(0.7, depth(70.3, pig), 1e-6);
        for (double y : new double[] {70.0, 70.3, 70.55, 70.59}) {
            double deep = depth(y, pig);
            assertTrue(deep > pig.getFluidJumpThreshold(), "deep enough for the swimming task at " + y);
            assertTrue(LegacySwim.wet(y, deep), "and for a hosted mob's at " + y);
        }
        assertEquals(0, depth(70.65, pig));
        assertEquals(0, depth(71.0, pig));
        assertEquals(0, depth(70.3, new Pig(EntityType.PIG, level(lava))), "lava is not water");
        assertEquals(0, depth(70.3, new Pig(EntityType.PIG, level(Blocks.WATER.defaultBlockState()))), "the game finds its own");
    }

    @Test
    void whatNeverLookedForWaterFindsNone() throws ReflectiveOperationException {
        var level = level(water);
        assertEquals(0, depth(70.1, new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT, level)));
        assertEquals(0, depth(70.1, new net.minecraft.world.entity.vehicle.Minecart(EntityType.MINECART, level)));
        assertTrue(depth(70.95, new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level)) > 0, "an item looked in its whole box");
    }

    @Test
    void theFlowPushesOnlyWhenAsked() throws ReflectiveOperationException {
        var pig = at(70.3, new Pig(EntityType.PIG, level(water)));
        MaterialWater1710.depth(pig, false);
        assertEquals(Vec3.ZERO, pig.getDeltaMovement());
        MaterialWater1710.depth(pig, true);
        assertEquals(0.014, pig.getDeltaMovement().x, 1e-6);
    }

    /** All of these moved by their own motion after Entity.onEntityUpdate had added the current; only a boat halves its fall in between (thingInWater). */
    @Test
    void theCurrentComesFirstForAllButTheBoat() throws ReflectiveOperationException {
        var level = level(water);
        for (Entity e : new Entity[] {new Pig(EntityType.PIG, level), new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level),
                new net.minecraft.world.entity.ExperienceOrb(EntityType.EXPERIENCE_ORB, level)}) {
            MaterialWater1710.depth(at(70.3, e), true);
            assertEquals(0.014, e.getDeltaMovement().x, 1e-6, e.getType().toString());
        }
        for (Entity e : new Entity[] {new net.minecraft.world.entity.vehicle.Boat(EntityType.BOAT, level),
                new net.minecraft.world.entity.vehicle.Minecart(EntityType.MINECART, level), new net.minecraft.world.entity.item.PrimedTnt(EntityType.TNT, level)}) {
            MaterialWater1710.depth(at(70.3, e), true);
            assertEquals(Vec3.ZERO, e.getDeltaMovement(), e.getType().toString());
        }
    }

    @Test
    void theEyesAreInItBelowItsSurface() throws ReflectiveOperationException {
        var level = level(water);
        var pig = new Pig(EntityType.PIG, level);
        assertTrue(eyesAt(70.95, pig));
        assertFalse(eyesAt(71.05, pig));
        level.put(AT, water.setValue(LegacyBlockCore.META, 7)); // the last of eight steps: a quarter full by Forge's reckoning
        assertTrue(eyesAt(70.2, pig));
        assertFalse(eyesAt(70.3, pig));
        level.put(AT, lava);
        assertFalse(eyesAt(70.5, pig));
    }

    private static boolean eyesAt(double y, Entity entity) {
        at(y - entity.getEyeHeight(), entity);
        return MaterialWater1710.eyesIn(entity);
    }

    /** World.handleMaterialAcceleration added up what every cell gives and took 0.014 of the sum's direction. */
    @Test
    void theFlowOfEveryCellCounts() throws ReflectiveOperationException {
        var level = level(water);
        level.put(AT.east(), water);
        var item = new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level);
        item.setPos(4, 70.5, 5.5);
        item.setDeltaMovement(Vec3.ZERO);
        MaterialWater1710.depth(item, true);
        assertEquals(0.014 / Math.sqrt(2), item.getDeltaMovement().x, 1e-6);
        assertEquals(0.014 / Math.sqrt(2), item.getDeltaMovement().z, 1e-6);
    }

    /** Their own handleWaterMovement only pushed: neither splash nor fire nor fall, and no breath to lose. */
    @Test
    void itemsAndOrbsAreOnlyPushed() throws ReflectiveOperationException {
        var level = level(water);
        for (Entity e : new Entity[] {new net.minecraft.world.entity.item.ItemEntity(EntityType.ITEM, level),
                new net.minecraft.world.entity.ExperienceOrb(EntityType.EXPERIENCE_ORB, level)}) {
            assertTrue(MaterialWater1710.onlyPushed(e));
            assertFalse(eyesAt(70.5, e));
        }
        assertFalse(MaterialWater1710.onlyPushed(new Pig(EntityType.PIG, level)));
    }

    /** 0.8 of the motion and a fall of 0.02, after a move by all of it. */
    @Test
    void aLivingThingHasTheOldMotion() throws ReflectiveOperationException {
        var pig = at(70.5, new Pig(EntityType.PIG, level(water)));
        pig.setDeltaMovement(0.02, -0.2, 0.01);
        MaterialWater1710.travel(pig, Vec3.ZERO, false);
        assertEquals(70.3, pig.getY(), 1e-6);
        assertEquals(0.02 * 0.8, pig.getDeltaMovement().x, 1e-6);
        assertEquals(-0.2 * 0.8 - 0.02, pig.getDeltaMovement().y, 1e-6);
        assertEquals(0.01 * 0.8, pig.getDeltaMovement().z, 1e-6);
        pig.setNoGravity(true);
        pig.setDeltaMovement(0, -0.1, 0);
        MaterialWater1710.travel(pig, Vec3.ZERO, false);
        assertEquals(-0.08, pig.getDeltaMovement().y, 1e-6);
    }

    /** At an edge it hops, once the place 0.6 higher is free of blocks and of liquid; deeper down the water above it still counts. */
    @Test
    void itHopsOutAtAnEdge() throws ReflectiveOperationException {
        for (double[] c : new double[][] {{70.55, 0.3}, {70.2, -0.02}}) {
            var level = level(water);
            level.put(AT.east(), Blocks.STONE.defaultBlockState());
            var pig = at(c[0], new Pig(EntityType.PIG, level));
            pig.setDeltaMovement(0.3, 0, 0);
            MaterialWater1710.travel(pig, Vec3.ZERO, false);
            assertTrue(pig.horizontalCollision);
            assertEquals(c[1], pig.getDeltaMovement().y, 1e-6, "from " + c[0]);
        }
    }

    @Test
    void fishBiteInItAndNotInLava() {
        var none = Fluids.EMPTY.defaultFluidState();
        assertTrue(MaterialWater1710.fished(water, none).is(net.minecraft.tags.FluidTags.WATER) || MaterialWater1710.fished(water, none).getType() == Fluids.WATER);
        assertSame(none, MaterialWater1710.fished(lava, none));
        var games = Fluids.LAVA.getSource(false);
        assertSame(games, MaterialWater1710.fished(Blocks.LAVA.defaultBlockState(), games));
        assertTrue(MaterialWater1710.isWater(water));
        assertFalse(MaterialWater1710.isWater(lava));
        assertFalse(MaterialWater1710.isWater(Blocks.STONE.defaultBlockState()));
    }

    /** How often a method of the game calls another: what the mixins count on. */
    private static int calls(String owner, String method, String called, String desc) throws java.io.IOException {
        int[] n = {0};
        try (var in = MaterialWater1710Test.class.getResourceAsStream("/net/minecraft/" + owner + ".class")) {
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String d, String signature, String[] exceptions) {
                    return !name.equals(method) ? null : new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int op, String o, String name, String d, boolean itf) {
                            if ((o + '.' + name).equals(called) && d.startsWith(desc)) n[0]++;
                        }
                    };
                }
            }, ClassReader.SKIP_FRAMES);
        }
        return n[0];
    }

    @Test
    void theGameStillAsksWhereTheMixinsAnswer() throws Exception {
        String e = "net/minecraft/world/entity/", hook = "world/entity/projectile/FishingHook", state = "net/minecraft/world/level/block/state/BlockState";
        for (String m : new String[] {"updateFluidHeightAndDoFluidPushing", "updateFluidOnEyes", "updateSwimming"}) assertEquals(void.class, Entity.class.getDeclaredMethod(m).getReturnType());
        assertEquals(1, calls("world/entity/projectile/AbstractArrow", "tick", e + "projectile/AbstractArrow.getWaterInertia", "()F"));
        assertEquals(1, calls(hook, "tick", "net/minecraft/world/level/Level.getFluidState", ""));
        // hooked, the brake, the pull of a fish, the fall, stopped, the drag
        assertEquals(6, calls(hook, "tick", e + "projectile/FishingHook.setDeltaMovement", "(Lnet/minecraft/world/phys/Vec3;)V"));
        assertEquals(1, calls(hook, "tick", e + "projectile/FishingHook.setDeltaMovement", "(DDD)V"));
        assertEquals(2, calls(hook, "tick", "net/minecraft/world/level/material/FluidState.is", "(Lnet/minecraft/tags/TagKey;)Z"));
        assertEquals(2, calls(hook, "catchingFish", state + ".is", "(Lnet/minecraft/world/level/block/Block;)Z"));
        assertEquals(1, calls(hook, "getOpenWaterTypeForBlock", state + ".getFluidState", ""));
        assertEquals(1, calls("world/level/pathfinder/WalkNodeEvaluator", "getStart", state + ".is", "(Lnet/minecraft/world/level/block/Block;)Z"));
        assertEquals(1, calls("world/level/pathfinder/FlyNodeEvaluator", "getStart", state + ".is", "(Lnet/minecraft/world/level/block/Block;)Z"));
        assertEquals(1, calls("world/entity/ai/navigation/GroundPathNavigation", "getSurfaceY", state + ".is", "(Lnet/minecraft/world/level/block/Block;)Z"));
        assertEquals(1, calls("client/player/LocalPlayer", "aiStep", "net/minecraft/client/player/LocalPlayer.sinkInFluid", ""));
        assertEquals(1, calls("client/renderer/ScreenEffectRenderer", "renderScreenEffect", "net/neoforged/neoforge/client/ClientHooks.renderWaterOverlay", ""));
    }
}
