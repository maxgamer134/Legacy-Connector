package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITarget;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathNavigate;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathPoint;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.Visibility;

/** Whom 1.7.10's mobs notice, and whom they leave alone because no way leads there. */
class Targeting1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void aSneakingOrInvisiblePlayerIsFoundFromNearer() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(10.0D, 64.0D, 0.0D);
        level.here = List.of(player);
        World world = World.mcc$wrap(level);
        assertNotNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 12.0D));
        assertNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 9.0D));
        player.setShiftKeyDown(true);
        assertNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 12.0D), "9.6 blocks");
        assertNotNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 13.0D), "10.4 blocks");
        player.setShiftKeyDown(false);
        player.setInvisible(true);
        assertNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 100.0D), "without armour 7 of 100 blocks");
        assertNotNull(world.getClosestVulnerablePlayer(4.0D, 64.0D, 0.0D, 100.0D));
    }

    @Test
    void aModernModsHandlerHidesThePlayer() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(10.0D, 64.0D, 0.0D);
        level.here = List.of(player);
        World world = World.mcc$wrap(level);
        double[] factor = {0.5D};
        Visibility.with(e -> e.modifyVisibility(factor[0]), () -> {
            assertNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 16.0D), "8 blocks");
            assertNotNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 21.0D), "10.5 blocks");
            assertNotNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, -1.0D), "half of no limit");
            factor[0] = 0.0D;
            assertNull(world.getClosestVulnerablePlayer(9.5D, 64.0D, 0.0D, 16.0D));
            assertNull(world.getClosestVulnerablePlayer(9.5D, 64.0D, 0.0D, -1.0D), "hidden without a limit too");
        });
        assertNotNull(world.getClosestVulnerablePlayer(0.0D, 64.0D, 0.0D, 16.0D));
    }

    /** 1.4.7 and 1.5.2 built the task with a distance and, last, with whom it may choose. */
    @Test
    void theOldTaskAsksItsSelector() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(10.0D, 64.0D, 0.0D);
        level.here = List.of(player);
        level.entities.add(player);
        var mob = HostedMob1710.in(Plain.class, level);
        mob.setPosition(0.0D, 64.0D, 0.0D);
        var old = legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget.class.getConstructor(legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving.class,
                Class.class, float.class, int.class, boolean.class, boolean.class, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector.class);
        boolean[] wanted = {false};
        legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector = e -> wanted[0];
        var task = old.newInstance(mob, EntityLivingBase.class, 16.0F, 0, false, false, selector);
        assertFalse(task.shouldExecute(), "the selector refuses the player");
        wanted[0] = true;
        assertTrue(task.shouldExecute(), "the selector takes the player");
    }

    /** A handler may hide the player from some mobs only, so it learns which one looks: in the search and in the target task. */
    @Test
    void theHandlerLearnsWhoLooks() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(10.0D, 64.0D, 0.0D);
        level.here = List.of(player);
        level.entities.add(player);
        var fooled = HostedMob1710.in(Plain.class, level);
        var keen = HostedMob1710.in(Plain.class, level);
        fooled.setPosition(0.0D, 64.0D, 0.0D);
        keen.setPosition(0.0D, 64.0D, 0.0D);
        World world = World.mcc$wrap(level);
        assertTrue(new Nearest(fooled).shouldExecute(), "nobody hides the player");
        Visibility.with(e -> {
            if (e.getLookingEntity() == HostedMob1710.host(fooled)) e.modifyVisibility(0.0D);
        }, () -> {
            assertNull(world.getClosestVulnerablePlayerToEntity(fooled, 16.0D));
            assertNotNull(world.getClosestVulnerablePlayerToEntity(keen, 16.0D));
            assertFalse(new Nearest(fooled).shouldExecute());
            assertTrue(new Nearest(keen).shouldExecute());
        });
        Visibility.with(e -> e.modifyVisibility(0.5D), () -> {
            assertFalse(new Nearest(keen).shouldExecute(), "8 blocks");
            player.setPos(7.0D, 64.0D, 0.0D);
            assertTrue(new Nearest(keen).shouldExecute());
        });
    }

    /** Minecraft 1.2.5's search knew the distance and creative mode only. */
    @Test
    void aMobOfMinecraft125LooksAtTheDistanceAlone() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(10.0D, 64.0D, 0.0D);
        player.setShiftKeyDown(true);
        player.setInvisible(true);
        level.here = List.of(player);
        World world = World.mcc$wrap(level);
        var type = new ClassLoader(Plain.class.getClassLoader()) {
            Class<?> again(Class<?> known) {
                try (var in = known.getResourceAsStream("/" + known.getName().replace('.', '/') + ".class")) {
                    byte[] bytes = in.readAllBytes();
                    return defineClass(known.getName(), bytes, 0, bytes.length);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        }.again(Plain.class).asSubclass(EntityCreature.class);
        org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.registerSingleWorld(type);
        var old = HostedMob1710.in(type, level);
        var newer = HostedMob1710.in(Plain.class, level);
        old.setPosition(0.0D, 64.0D, 0.0D);
        newer.setPosition(0.0D, 64.0D, 0.0D);
        assertNotNull(world.getClosestVulnerablePlayerToEntity(old, 12.0D));
        assertNull(world.getClosestVulnerablePlayerToEntity(old, 9.0D));
        assertNull(world.getClosestVulnerablePlayerToEntity(newer, 12.0D), "a mob of a later version beside it");
        Visibility.with(e -> e.modifyVisibility(0.0D), () -> assertNull(world.getClosestVulnerablePlayerToEntity(old, 12.0D)));
    }

    public static class Plain extends EntityCreature {
        public Plain(World world) {
            super(world);
        }
    }

    /** Looks for players up to 16 blocks away, the way in and the sight left aside. */
    private static final class Nearest extends legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget {
        Nearest(EntityCreature owner) {
            super(owner, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 0, false);
        }

        @Override
        public double getTargetDistance() {
            return 16.0D;
        }
    }

    static final class Ways extends PathNavigate {
        PathEntity way;
        int asked;

        private Ways() {
            super(null, null);
        }

        @Override
        public PathEntity getPathToEntityLiving(Entity target) {
            asked++;
            return way;
        }
    }

    public static class Hunter extends EntityCreature {
        Ways ways;

        public Hunter(World world) {
            super(world);
        }

        @Override
        public PathNavigate getNavigator() {
            return ways != null ? ways : super.getNavigator();
        }
    }

    private static final class Hunt extends EntityAITarget {
        Hunt(EntityCreature owner, boolean nearbyOnly) {
            super(owner, false, nearbyOnly);
        }

        boolean suits(EntityLivingBase target) {
            return isSuitableTarget(target, false);
        }

        @Override
        public boolean shouldExecute() {
            return false;
        }
    }

    @Test
    void aHuntForTheReachableAsksForAWay() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var hunter = HostedMob1710.in(Hunter.class, level);
        var prey = HostedMob1710.in(Hunter.class, level);
        prey.setPosition(5.5D, 64.0D, 3.5D);
        hunter.ways = Allocated.of(Ways.class);
        assertTrue(new Hunt(hunter, false).suits(prey), "one that takes any target");
        assertEquals(0, hunter.ways.asked);

        var hunt = new Hunt(hunter, true);
        assertFalse(hunt.suits(prey), "no way");
        assertFalse(hunt.suits(prey));
        assertEquals(1, hunter.ways.asked, "the answer holds for ten ticks and more");
        hunter.ways.way = new PathEntity(new PathPoint[] {new PathPoint(0, 64, 0), new PathPoint(4, 64, 2)});
        assertTrue(new Hunt(hunter, true).suits(prey), "the way ends a block beside it");
        hunter.ways.way = new PathEntity(new PathPoint[] {new PathPoint(0, 64, 0), new PathPoint(3, 64, 3)});
        assertFalse(new Hunt(hunter, true).suits(prey), "the way ends two blocks short");
    }
}
