package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mod's slime does besides landing, as 1.7.10's EntitySlime and EntityMagmaCube: it falls apart, hurts and hops. */
class SlimeLife1710Test {
    private static final class Air extends World {
        List<Entity> spawned;
        EntityPlayer near;

        Air() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override public boolean spawnEntityInWorld(Entity entity) { return spawned.add(entity); }
        @Override public EntityPlayer getClosestVulnerablePlayerToEntity(Entity entity, double distance) { return near; }
    }

    private static final class Victim extends EntityPlayer {
        List<Float> hits;

        Victim() {
            super(null, null);
        }

        @Override public boolean attackEntityFrom(DamageSource source, float amount) { return hits.add(amount); }
    }

    private static class Green extends EntitySlime {
        final World home;
        final List<String> sounds = new ArrayList<>();

        Green(World world) {
            super(world);
            home = world;
        }

        @Override public EntitySlime createInstance() { return new Green(home); }
        @Override public boolean canEntityBeSeen(Entity entity) { return true; }
        @Override public double getDistanceSqToEntity(Entity entity) { return 1.0; }
        @Override public void playSound(String name, float volume, float pitch) { sounds.add(name); }
    }

    private static final class Cube extends EntityMagmaCube {
        Cube(World world) {
            super(world);
        }

        @Override public boolean canEntityBeSeen(Entity entity) { return true; }
        @Override public double getDistanceSqToEntity(Entity entity) { return 0.0; }
        @Override public void playSound(String name, float volume, float pitch) {}
    }

    private Air air;
    private Victim victim;

    @BeforeAll static void boot() {
        GameForTests.boot();
    }

    @BeforeEach void world() throws Exception {
        air = Allocated.of(Air.class);
        air.spawned = new ArrayList<>();
        air.rand = new Random(1);
        victim = Allocated.of(Victim.class);
        victim.hits = new ArrayList<>();
    }

    @Test void aKilledSlimeFallsApartIntoItsOwnKind() {
        var slime = new Green(air);
        slime.setSlimeSize(4);
        slime.setDead(); // without a body its health is zero
        assertTrue(air.spawned.size() >= 2 && air.spawned.size() <= 4, "two to four: " + air.spawned.size());
        for (Entity part : air.spawned) assertEquals(2, assertInstanceOf(Green.class, part).getSlimeSize());
        air.spawned.clear();
        slime.setSlimeSize(1);
        slime.setDead();
        assertTrue(air.spawned.isEmpty(), "the smallest leaves nothing");
    }

    @Test void itHurtsWhoeverItTouches() {
        var slime = new Green(air);
        slime.setSlimeSize(2);
        slime.onCollideWithPlayer(victim);
        assertEquals(List.of(2.0F), victim.hits);
        assertEquals(List.of("mob.attack"), slime.sounds);
        slime.setSlimeSize(1);
        slime.onCollideWithPlayer(victim);
        assertEquals(1, victim.hits.size(), "the smallest does not hurt");
        var cube = new Cube(air);
        cube.setSlimeSize(1);
        cube.onCollideWithPlayer(victim);
        assertEquals(List.of(2.0F, 3.0F), victim.hits);
    }

    @Test void itHopsWhenItsDelayIsOver() {
        var slime = new Green(air);
        slime.setSlimeSize(2);
        Entity.mcc$set$onGround(slime, true);
        int waited = 0;
        while (slime.sounds.isEmpty() && waited++ < 40) slime.updateEntityActionState();
        assertEquals(List.of("mob.slime.big"), slime.sounds);
        assertTrue(waited >= 10, "at least ten ticks: " + waited);
        slime.updateEntityActionState();
        assertEquals(1, slime.sounds.size());
    }

    @Test void whatIsTheMagmaCubes() {
        var cube = new Cube(air);
        cube.setSlimeSize(4);
        assertEquals("mob.magmacube.big", cube.getJumpSound());
        assertEquals(12, cube.getTotalArmorValue());
        assertSame(Items.magma_cream, cube.getDropItem());
        assertFalse(cube.isBurning());
        cube.jump();
        assertEquals(0.42F + 0.4F, Entity.mcc$get$motionY(cube), 1.0E-6);
        cube.setSlimeSize(1);
        assertEquals("mob.magmacube.small", cube.getJumpSound());
        var slime = new Green(air);
        slime.setSlimeSize(1);
        assertSame(Items.slime_ball, slime.getDropItem());
        slime.setSlimeSize(2);
        assertNull(slime.getDropItem());
    }

    @Test void theSizeIsSaved() {
        var slime = new Green(air);
        slime.setSlimeSize(4);
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        slime.writeEntityToNBT(tag);
        assertEquals(3, tag.getInteger("Size"));
        var read = new Green(air);
        read.readEntityFromNBT(tag);
        assertEquals(4, read.getSlimeSize());
    }

    /** The hosts ignore the shim's own classes when they look for overrides: these say it themselves. */
    @Test void theHostsAskIt() {
        assertTrue(new Green(air).mcc$answers("setDead"));
        assertFalse(new Green(air).mcc$answers("jump"));
        assertTrue(new Cube(air).mcc$answers("jump"));
    }

    private static final class Pigman extends EntityPigZombie {
        Pigman() { super((World) null); }
    }

    private static final class Cat extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot {
        Cat() { super((World) null); }

        @Override public double mcc$x() { return 0.5; }
        @Override public double mcc$z() { return 0.5; }
    }

    /** Air over a floor at y 63; it fails for the light and everything else no rule here asks. */
    private static net.minecraft.world.level.LevelAccessor level(net.minecraft.world.Difficulty difficulty, net.minecraft.world.level.block.Block floor) {
        return (net.minecraft.world.level.LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(SlimeLife1710Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.LevelAccessor.class}, (p, m, a) -> switch (m.getName()) {
                    case "getDifficulty" -> difficulty;
                    case "hasChunk" -> true;
                    case "getBlockState" -> (((net.minecraft.core.BlockPos) a[0]).getY() < 64 ? floor : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState();
                    default -> throw new AssertionError("asked for " + m.getName());
                });
    }

    private static void place(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving mob, net.minecraft.world.level.LevelAccessor level) throws Exception {
        var body = Allocated.of(net.minecraft.world.entity.monster.zombie.Zombie.class);
        Allocated.set(body, net.minecraft.world.entity.Entity.class, "bb", new net.minecraft.world.phys.AABB(0.2, 64, 0.2, 0.8, 65.5, 0.8));
        mob.mcc$entity = body;
        mob.mcc$worldOverride = level;
        Allocated.set(mob, Entity.class, "mcc$worldProxy", Allocated.of(Air.class));
    }

    @Test void onlyThePeaceKeepsThemAway() throws Exception {
        var stone = net.minecraft.world.level.block.Blocks.STONE;
        for (var mob : new legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving[] {new Pigman(), new Cube(air)}) {
            place(mob, level(net.minecraft.world.Difficulty.EASY, stone));
            assertTrue(mob.getCanSpawnHere(), mob.getClass().getName());
            place(mob, level(net.minecraft.world.Difficulty.PEACEFUL, stone));
            assertFalse(mob.getCanSpawnHere(), mob.getClass().getName());
        }
    }

    @Test void anOcelotComesTwoTimesInThreeOnGrass() throws Exception {
        var cat = new Cat();
        int[] came = new int[2];
        for (int floor = 0; floor < 2; floor++) {
            place(cat, level(net.minecraft.world.Difficulty.EASY, floor == 0 ? net.minecraft.world.level.block.Blocks.GRASS_BLOCK : net.minecraft.world.level.block.Blocks.STONE));
            for (int i = 0; i < 3000; i++) if (cat.getCanSpawnHere()) came[floor]++;
        }
        assertTrue(came[0] > 1800 && came[0] < 2200, "of 3000: " + came[0]);
        assertEquals(0, came[1]);
    }

    private static final class Meadow extends World {
        int light;
        legacyconnector.v1_7_10.net.minecraft.block.Block ground;

        Meadow() { super((net.minecraft.world.level.LevelAccessor) null); }

        @Override public int getFullBlockLightValue(int x, int y, int z) {
            assertEquals(64, y, "where its feet are");
            return light;
        }

        @Override public legacyconnector.v1_7_10.net.minecraft.block.Block getBlock(int x, int y, int z) {
            assertEquals(63, y, "the block it stands on");
            return ground;
        }
    }

    private static final class Cow extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal {
        Cow() { super((World) null); }

        @Override public double mcc$x() { return 0.5; }
        @Override public double mcc$y() { return 64; }
        @Override public double mcc$z() { return 0.5; }
        @Override public legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable mate) { return null; }
    }

    @Test void anAnimalWantsGrassLightAndRoom() throws Exception {
        var cow = new Cow();
        var meadow = Allocated.of(Meadow.class);
        var open = level(net.minecraft.world.Difficulty.EASY, net.minecraft.world.level.block.Blocks.GRASS_BLOCK);
        place(cow, open);
        Allocated.set(cow, Entity.class, "mcc$worldProxy", meadow);
        for (var ground : List.of(legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone)) {
            meadow.ground = ground;
            meadow.light = 9;
            assertEquals(ground == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass, cow.getCanSpawnHere());
            meadow.light = 8;
            assertFalse(cow.getCanSpawnHere());
        }
        meadow.ground = legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass;
        meadow.light = 15;
        cow.mcc$worldOverride = (net.minecraft.world.level.LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.LevelAccessor.class}, (p, m, a) -> m.getName().equals("getBlockState")
                        ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : java.lang.reflect.Proxy.getInvocationHandler(open).invoke(open, m, a));
        assertFalse(cow.getCanSpawnHere(), "no room");
    }

    /** A mod's own spawner in its populate event makes a mob of the full level: while this thread generates a chunk, the region answers for it. */
    @Test void aMobMadeWhileAChunkIsGeneratedReadsTheRegion() throws Exception {
        var full = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData().withServer();
        var stone = net.minecraft.world.level.block.Blocks.STONE;
        for (var mob : new legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving[] {new Pigman(), new Cube(air)}) {
            for (boolean room : new boolean[] {true, false}) {
                place(mob, null);
                Allocated.set(mob.mcc$entity, net.minecraft.world.entity.Entity.class, "level", full);
                assertNull(mob.mcc$region(), "no chunk is generated here");
                var region = region(full, room ? net.minecraft.world.level.block.Blocks.AIR : stone);
                var before = World.mcc$enterRegion(region);
                try {
                    assertSame(region, mob.mcc$region());
                    assertEquals(room, mob.getCanSpawnHere(), mob.getClass().getName());
                } finally {
                    World.mcc$leaveRegion(before);
                }
                assertNull(mob.mcc$region(), "over");
            }
        }
    }

    private static net.minecraft.world.level.WorldGenLevel region(net.minecraft.server.level.ServerLevel full, net.minecraft.world.level.block.Block inside) {
        return (net.minecraft.world.level.WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(SlimeLife1710Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.WorldGenLevel.class}, (p, m, a) -> switch (m.getName()) {
                    case "getLevel" -> full;
                    case "getDifficulty" -> net.minecraft.world.Difficulty.EASY;
                    case "hasChunk" -> true;
                    case "getBlockState" -> inside.defaultBlockState();
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    case "toString" -> "region of " + inside;
                    default -> throw new AssertionError("asked for " + m.getName());
                });
    }
}
