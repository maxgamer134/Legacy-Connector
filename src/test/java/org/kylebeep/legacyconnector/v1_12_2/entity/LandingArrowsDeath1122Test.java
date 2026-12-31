package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/** EntityLivingBase.updateFallState and onDeathUpdate, EntityArrow.onUpdate and onHit, as the bytecode of 1.12.2 has them. */
class LandingArrowsDeath1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    public static class Ground extends Block {
        int dust = -1;
        int touched;

        public Ground() {
            super(Material.ROCK);
        }

        @Override
        public boolean addLandingEffects(IBlockState state, WorldServer world, BlockPos pos, IBlockState below, EntityLivingBase entity, int count) {
            dust = count;
            return true;
        }

        @Override
        public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
            touched++;
        }
    }

    private static BlockState hosted(Block legacy, String name) {
        legacy.setRegistryName(new ResourceLocation("landing", name));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        return modern.defaultBlockState();
    }

    // ------------------------------------------------------------------ landing

    public static class Beast extends EntityCreature {
        public Beast(World world) {
            super(world);
        }

        @Override
        public int getExperiencePoints(EntityPlayer player) {
            return 7;
        }
    }

    /** The harm of the fall is not asked here. */
    public static class Unhurt extends Beast {
        public Unhurt(World world) {
            super(world);
        }

        @Override
        public void fall(float distance, float damageMultiplier) {}
    }

    @Test
    void theGroundMakesItsOwnDust() throws ReflectiveOperationException {
        var ground = new Ground();
        var state = hosted(ground, "dust");
        var beast = HostedMob1122.in(Unhurt.class, BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData());
        Entity.mcc$set$fallDistance(beast, 3.0F);
        beast.mcc$updateFallState(0.0D, true, ground.getDefaultState(), BlockPos.mcc$of(AT));
        assertEquals(-1, ground.dust, "three blocks are no fall");
        Entity.mcc$set$fallDistance(beast, 10.0F);
        beast.mcc$updateFallState(0.0D, true, ground.getDefaultState(), BlockPos.mcc$of(AT));
        assertEquals((int) (150.0D * Math.min((double) (0.2F + 7.0F / 15.0F), 2.5D)), ground.dust);
        assertEquals(0.0F, Entity.mcc$get$fallDistance(beast));
    }

    // ------------------------------------------------------------------ an arrow in the ground

    public static class Dart extends EntityArrow {
        public Dart(World world) {
            super(world);
        }

        void hit(BlockPos pos) {
            onHit(new RayTraceResult(new Vec3d(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D), EnumFacing.UP, pos));
        }

        boolean stuck() {
            return inGround;
        }

        @Override
        public ItemStack getArrowStack() {
            return new ItemStack(Items.ARROW);
        }
    }

    private static Dart stuck(BlocksLevel level) throws ReflectiveOperationException {
        var dart = HostedMob1122.thing(Dart.class, level, EntityType.ARROW);
        dart.setPosition(AT.getX() + 0.5D, AT.getY() + 1.3D, AT.getZ() + 0.5D);
        dart.hit(BlockPos.mcc$of(AT));
        assertTrue(dart.stuck());
        return dart;
    }

    @Test
    void itStaysWhileItsBlockIsTheSame() throws ReflectiveOperationException {
        var dart = stuck(BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withServer().withWorldData());
        dart.setPosition(AT.getX() + 0.5D, AT.getY() + 3.0D, AT.getZ() + 0.5D);
        dart.onUpdate();
        assertTrue(dart.stuck(), "the same block with the same metadata is enough");
    }

    @Test
    void itStaysWhileItTouchesAnyBlock() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withServer().withWorldData();
        var dart = stuck(level);
        level.put(AT, Blocks.DIRT.defaultBlockState());
        dart.setPosition(AT.getX() + 0.5D, AT.getY() + 1.0D, AT.getZ() + 0.5D);
        dart.onUpdate();
        assertTrue(dart.stuck(), "another block, and it touches it");
        dart.setPosition(AT.getX() + 0.5D, AT.getY() + 3.0D, AT.getZ() + 0.5D);
        dart.onUpdate();
        assertFalse(dart.stuck(), "another block, and it touches nothing");
    }

    @Test
    void theBlockItHitsIsTouchedByIt() throws ReflectiveOperationException {
        var ground = new Ground();
        stuck(BlocksLevel.of(Map.of(AT, hosted(ground, "target"))).withServer().withWorldData());
        assertEquals(1, ground.touched);
    }

    // ------------------------------------------------------------------ the experience of the dead

    public static class Ghost extends Beast {
        public Ghost(World world) {
            super(world);
        }

        @Override
        public void onDeathUpdate() {
            if (++deathTicks == 20) setDead();
        }

        int deathTicks;
    }

    private static int orbs(BlocksLevel level) {
        return level.added.stream().filter(ExperienceOrb.class::isInstance).mapToInt(e -> ((ExperienceOrb) e).getValue()).sum();
    }

    private static BlocksLevel dying(Class<? extends Beast> kind, int ticks) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage().withDrops(Blocks.STONE, net.minecraft.world.item.Items.STICK);
        var host = HostedMob1122.host(HostedMob1122.in(kind, level));
        Allocated.set(host, LivingEntity.class, "lastHurtByPlayerTime", 100);
        var loot = LivingEntity.class.getDeclaredMethod("dropAllDeathLoot", net.minecraft.server.level.ServerLevel.class, net.minecraft.world.damagesource.DamageSource.class);
        loot.setAccessible(true);
        loot.invoke(host, level, level.damageSources().generic());
        for (int i = 0; i < ticks; i++) host.tickDeath();
        return level;
    }

    @Test
    void theExperienceComesWhenTheBodyGoes() throws ReflectiveOperationException {
        assertEquals(0, orbs(dying(Beast.class, 0)));
        assertEquals(0, orbs(dying(Beast.class, 19)));
        assertEquals(7, orbs(dying(Beast.class, 20)));
    }

    @Test
    void aModThatEndsItsMobItselfGivesNone() throws ReflectiveOperationException {
        assertEquals(0, orbs(dying(Ghost.class, 20)));
    }
}
