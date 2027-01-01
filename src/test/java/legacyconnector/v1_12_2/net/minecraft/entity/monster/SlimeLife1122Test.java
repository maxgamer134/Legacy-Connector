package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's slime and magma cube of 1.12.2, and where the mobs with a spawn rule of their own appear. */
class SlimeLife1122Test {
    private static final class Air extends World {
        List<Entity> spawned;
        List<String> particles;

        Air() {
            super((LevelAccessor) null);
        }

        @Override public boolean spawnEntity(Entity entity) { return spawned.add(entity); }
        @Override public void spawnParticle(EnumParticleTypes type, double x, double y, double z, double vx, double vy, double vz, int... data) { particles.add(type.name()); }
    }

    private static final class Victim extends EntityPlayer {
        List<Float> hits;

        Victim() {
            super(null, null);
        }

        @Override public boolean attackEntityFrom(DamageSource source, float amount) { hits.add(amount); return false; }
    }

    private static class Green extends EntitySlime {
        final World home;
        int sounds;

        Green(World world) {
            super(world);
            home = world;
        }

        @Override public EntitySlime createInstance() { return new Green(home); }
        @Override public boolean canEntityBeSeen(Entity entity) { return true; }
        @Override public double getDistanceSq(Entity entity) { return 1.0; }
        @Override public void playSound(SoundEvent sound, float volume, float pitch) { sounds++; }
    }

    private static final class Cube extends EntityMagmaCube {
        Cube(World world) {
            super(world);
        }

        @Override public boolean canEntityBeSeen(Entity entity) { return true; }
        @Override public double getDistanceSq(Entity entity) { return 0.0; }
        @Override public void playSound(SoundEvent sound, float volume, float pitch) {}
    }

    private Air air;
    private Victim victim;

    @BeforeAll static void boot() {
        GameForTests.boot();
    }

    @BeforeEach void world() throws Exception {
        air = Allocated.of(Air.class);
        air.spawned = new ArrayList<>();
        air.particles = new ArrayList<>();
        victim = Allocated.of(Victim.class);
        victim.hits = new ArrayList<>();
    }

    @Test void aKilledSlimeFallsApartIntoItsOwnKind() {
        var slime = new Green(air);
        slime.setSlimeSize(4, true);
        slime.setDead();
        assertTrue(air.spawned.isEmpty(), "one that is taken away whole leaves none");
        slime.setHealth(0.0F);
        slime.setDead();
        assertTrue(air.spawned.size() >= 2 && air.spawned.size() <= 4, "two to four: " + air.spawned.size());
        for (Entity part : air.spawned) assertEquals(2, assertInstanceOf(Green.class, part).getSlimeSize());
        air.spawned.clear();
        slime.setSlimeSize(1, true);
        slime.setHealth(0.0F);
        slime.setDead();
        assertTrue(air.spawned.isEmpty());
    }

    @Test void itHurtsWhoeverItTouches() {
        var slime = new Green(air);
        slime.setSlimeSize(2, true);
        slime.onCollideWithPlayer(victim);
        slime.setSlimeSize(1, true);
        slime.onCollideWithPlayer(victim);
        assertEquals(List.of(2.0F), victim.hits);
        var cube = new Cube(air);
        cube.setSlimeSize(1, true);
        cube.onCollideWithPlayer(victim);
        assertEquals(List.of(2.0F, 3.0F), victim.hits);
    }

    @Test void itSplashesWhereItLands() {
        var slime = new Green(air);
        slime.setSlimeSize(2, true);
        slime.mcc$moved(air, false);
        slime.mcc$moved(air, true);
        assertEquals(java.util.Collections.nCopies(16, "SLIME"), air.particles);
        assertEquals(1, slime.sounds);
        slime.mcc$moved(air, true);
        assertEquals(16, air.particles.size());
    }

    /** Its tasks steer it through its own helper, which a mod may cast to nothing else. */
    @Test void itTurnsAndHops() {
        var slime = new Green(air);
        slime.setSlimeSize(2, true);
        var helper = assertInstanceOf(EntitySlime.SlimeMoveHelper.class, slime.getMoveHelper());
        assertEquals(4, legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(slime.tasks).size());
        assertEquals(2, legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(slime.targetTasks).size());
        Entity.mcc$set$onGround(slime, true);
        helper.setDirection(60.0F, false);
        helper.setSpeed(1.0);
        helper.onUpdateMoveHelper();
        assertEquals(60.0F, Entity.mcc$get$rotationYaw(slime), 1.0E-4F);
        assertEquals(1, slime.sounds, "the first jump comes at once");
        helper.setSpeed(1.0);
        helper.onUpdateMoveHelper();
        assertEquals(1, slime.sounds, "the next one waits");
    }

    @Test void whatIsTheMagmaCubes() {
        var cube = new Cube(air);
        cube.setSlimeSize(4, true);
        assertEquals(EnumParticleTypes.FLAME, cube.getParticleType());
        assertEquals(LootTableList.ENTITIES_MAGMA_CUBE, cube.getLootTable());
        assertFalse(cube.isBurning());
        cube.jump();
        assertEquals(0.42F + 0.4F, Entity.mcc$get$motionY(cube), 1.0E-6);
        cube.mcc$handleJump(true);
        assertEquals(0.22F + 0.2F, Entity.mcc$get$motionY(cube), 1.0E-6);
        cube.setSlimeSize(1, true);
        assertEquals(LootTableList.EMPTY, cube.getLootTable());
        var slime = new Green(air);
        slime.setSlimeSize(1, true);
        assertEquals(LootTableList.ENTITIES_SLIME, slime.getLootTable());
        assertSame(Items.SLIME_BALL, slime.getDropItem());
        slime.setSlimeSize(2, true);
        assertEquals(LootTableList.EMPTY, slime.getLootTable());
        slime.jump();
        assertEquals(0.41999998688697815D, Entity.mcc$get$motionY(slime), 1.0E-9);
    }

    @Test void theTagHasSizeAndGround() {
        var slime = new Green(air);
        slime.setSlimeSize(4, true);
        slime.mcc$moved(air, true);
        var tag = new NBTTagCompound();
        slime.writeEntityToNBT(tag);
        assertEquals(3, tag.getInteger("Size"));
        assertTrue(tag.getBoolean("wasOnGround"));
        var read = new Green(air);
        read.readEntityFromNBT(tag);
        assertEquals(4, read.getSlimeSize());
        assertTrue(EntitySlime.mcc$get$wasOnGround(read));
    }

    @Test void theHostsAskIt() {
        for (String own : new String[] {"setDead", "jump", "applyEntityCollision"}) assertTrue(new Green(air).mcc$answers(own), own);
        assertFalse(new Green(air).mcc$answers("handleJumpLava"));
        assertTrue(new Cube(air).mcc$answers("handleJumpLava"));
    }

    private static final class Pigman extends EntityPigZombie {
        Pigman() { super((World) null); }
    }

    /** A level that knows its difficulty and fails for everything else: the rule asks nothing more. */
    private static LevelAccessor level(Difficulty difficulty) {
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(SlimeLife1122Test.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (p, m, a) -> {
            if (m.getName().equals("getDifficulty")) return difficulty;
            throw new AssertionError("asked for " + m.getName());
        });
    }

    @Test void onlyThePeaceKeepsThemAway() throws Exception {
        for (EntityLivingBase mob : new EntityLivingBase[] {new Pigman(), new Cube(air)}) {
            mob.mcc$entity = Allocated.of(net.minecraft.world.entity.monster.Zombie.class);
            var living = (legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving) mob;
            mob.mcc$worldOverride = level(Difficulty.EASY);
            assertTrue(living.getCanSpawnHere(), mob.getClass().getName());
            mob.mcc$worldOverride = level(Difficulty.PEACEFUL);
            assertFalse(living.getCanSpawnHere(), mob.getClass().getName());
        }
    }

    private static final class Jungle extends World {
        legacyconnector.v1_12_2.net.minecraft.block.Block ground;

        Jungle() { super((LevelAccessor) null); }

        @Override public int getSeaLevel() { return 63; }
        @Override public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            assertEquals(63, pos.getY(), "the block it stands on");
            return ground.getDefaultState();
        }
    }

    @Test void anOcelotStandsOnGrassOrLeavesAboveTheSea() {
        var home = new Jungle();
        var cat = new EntityOcelot(home);
        cat.setPosition(8.5, 64.0, 8.5);
        home.ground = legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS;
        assertTrue(cat.isNotColliding());
        home.ground = legacyconnector.v1_12_2.net.minecraft.init.Blocks.LEAVES;
        assertTrue(cat.isNotColliding());
        home.ground = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        assertFalse(cat.isNotColliding());
        home.ground = legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS;
        cat.setPosition(8.5, 62.0, 8.5);
        assertFalse(cat.isNotColliding(), "below the sea");
    }

    @Test void anOcelotComesTwoTimesInThree() throws Exception {
        var cat = new EntityOcelot(new Jungle());
        int came = 0;
        for (int i = 0; i < 3000; i++) if (cat.getCanSpawnHere()) came++;
        assertTrue(came > 1800 && came < 2200, "of 3000: " + came);
    }

    /** The game's loot tables ask the size of its own slimes only. */
    @Test void theGamesLootTablesKnowItsSize() throws Exception {
        var slime = new Green(air);
        slime.setSlimeSize(1, true);
        var host = Allocated.of(org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122.class);
        Allocated.set(host, org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122.class, "legacy", slime);
        var smallest = net.minecraft.advancements.critereon.MinMaxBounds.Ints.exactly(1);
        assertTrue(org.kylebeep.legacyconnector.v1_12_2.entity.SlimeSizes1122.matches(smallest, host));
        slime.setSlimeSize(2, true);
        assertFalse(org.kylebeep.legacyconnector.v1_12_2.entity.SlimeSizes1122.matches(smallest, host));
        assertTrue(org.kylebeep.legacyconnector.v1_12_2.entity.SlimeSizes1122.matches(net.minecraft.advancements.critereon.MinMaxBounds.Ints.atLeast(2), host));
        assertFalse(org.kylebeep.legacyconnector.v1_12_2.entity.SlimeSizes1122.matches(smallest, Allocated.of(net.minecraft.world.entity.monster.Zombie.class)));
    }
}
