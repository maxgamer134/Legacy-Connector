package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyDamageSource1710;
import testmod1710.HostHooks1710;

/** Methods of a 1.7.10 mob that nothing asked: the host asks them when the mod declares them, and keeps the game's answer when it does not. */
class HostHookForwards1710Test {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);
    }

    private static LegacyMobHost host(Object legacy) throws ReflectiveOperationException {
        var host = (LegacyMobHost) unsafe.allocateInstance(LegacyMobHost.class);
        unsafe.putObject(host, unsafe.objectFieldOffset(LegacyMobHost.class.getDeclaredField("legacy")), legacy);
        unsafe.putObject(host, unsafe.objectFieldOffset(LegacyMobHost.class.getDeclaredField("hooks")), new LegacyHookState());
        return host;
    }

    @Test
    void theHostAsksTheModsMethods() throws ReflectiveOperationException {
        var ghost = (HostHooks1710.Ghost) unsafe.allocateInstance(HostHooks1710.Ghost.class);
        var host = host(ghost);
        assertTrue(host.displayFireAnimation());
        assertTrue(host.canRiderInteract());
        assertFalse(host.canBeLeashed());
        assertEquals(77, host.getMaxFallDistance());
        assertEquals("entity.generic.explode", host.getSwimSplashSound().getLocation().getPath());
        assertEquals("entity.generic.explode", host.getSwimHighSpeedSplashSound().getLocation().getPath());
        assertEquals(false, HostForwards1710.inWater(ghost, () -> {}));
        host.pushEntities();
        assertEquals(1, ghost.pushes);
        host.setLastHurtByMob(null);
        assertEquals(1, ghost.attackers);
        assertNull(host.getLastHurtByMob());
    }

    /** The old game went by the inWater field: a method that writes it and answers the value from before decides by what it wrote. */
    @Test
    void theFieldDecidesWhetherTheMobIsInWater() throws ReflectiveOperationException {
        var pirate = (HostHooks1710.Pirate) unsafe.allocateInstance(HostHooks1710.Pirate.class);
        host(pirate);
        pirate.wet = true;
        assertEquals(true, HostForwards1710.inWater(pirate, () -> {}));
        pirate.wet = false;
        assertEquals(false, HostForwards1710.inWater(pirate, () -> {}));
        // neither written nor asked of the game: as before
        var silent = (HostHooks1710.SaysWet) unsafe.allocateInstance(HostHooks1710.SaysWet.class);
        assertEquals(false, HostForwards1710.inWater(silent, () -> {}));
    }

    @Test
    void theGamesOwnMethodSplashesOnce() {
        int[] splashes = {0};
        var call = new org.kylebeep.legacyconnector.core.WaterCall(false, () -> splashes[0]++);
        call.enter();
        call.enter();
        assertTrue(call.inWater);
        assertEquals(1, splashes[0]);
    }

    /** A move of a mob that is not in water asks the mod's method, and never looks for water past it (there is no level here to look in). */
    @Test
    void aMoveAsksTheModForWater() throws ReflectiveOperationException {
        var ghost = (HostHooks1710.Ghost) unsafe.allocateInstance(HostHooks1710.Ghost.class);
        var host = host(ghost);
        host.checkFallDamage(-0.5D, false, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), net.minecraft.core.BlockPos.ZERO);
        assertEquals(1, ghost.waterAsked);
        assertFalse(host.isInWater());
        assertEquals(0.5F, host.fallDistance);
    }

    /** 1.7.10 pushed on the server only; the modern game asks both sides. */
    @Test
    void aClientDoesNotRunTheModsPushing() throws ReflectiveOperationException {
        var ghost = (HostHooks1710.Ghost) unsafe.allocateInstance(HostHooks1710.Ghost.class);
        var host = host(ghost);
        var level = unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class);
        unsafe.putBoolean(level, unsafe.objectFieldOffset(net.minecraft.world.level.Level.class.getDeclaredField("isClientSide")), true);
        unsafe.putObject(host, unsafe.objectFieldOffset(net.minecraft.world.entity.Entity.class.getDeclaredField("level")), level);
        host.pushEntities();
        assertEquals(0, ghost.pushes);
    }

    /** Legacy code that sets the attacker runs the mod's method once; the storing through super does not come back to it. */
    @Test
    void theModsRevengeRunsOnce() throws ReflectiveOperationException {
        var keeper = (HostHooks1710.Grudge) unsafe.allocateInstance(HostHooks1710.Grudge.class);
        var host = host(keeper);
        keeper.mcc$entity = host;
        keeper.setRevengeTarget(null);
        assertEquals(1, keeper.attackers);
        host.setLastHurtByMob(null);
        assertEquals(2, keeper.attackers);
    }

    @Test
    void aModThatSaysNothingKeepsTheGamesAnswers() throws ReflectiveOperationException {
        var plain = (HostHooks1710.Plain) unsafe.allocateInstance(HostHooks1710.Plain.class);
        assertNull(HostForwards1710.rendersOnFire(plain));
        assertNull(HostForwards1710.riderInteract(plain));
        assertNull(HostForwards1710.maxFall(plain));
        assertNull(HostForwards1710.splashSound(plain));
        assertNull(HostForwards1710.inWater(plain, () -> {}));
        assertFalse(HostForwards1710.pushesEntities(plain));
        assertFalse(HostForwards1710.revenge(plain, null));
        // the lead is 1.7.10's own answer: any mob but a monster
        plain.mcc$entity = host(plain);
        assertEquals(Boolean.TRUE, HostForwards1710.leashable(plain));
        assertNotNull(host(plain).getSwimSplashSound());
    }

    @Test
    void aDamageSourceSaysWhetherTheDifficultyCounts() {
        var types = VanillaRegistries.createLookup().lookupOrThrow(Registries.DAMAGE_TYPE);
        var mob = new DamageSource(types.getOrThrow(DamageTypes.EXPLOSION)); // scales always
        var fall = new DamageSource(types.getOrThrow(DamageTypes.GENERIC)); // scales for a mob's hit only
        assertTrue(mob.scalesWithDifficulty());
        assertFalse(new LegacyDamageSource1710(mob, new HostHooks1710.Fair()).scalesWithDifficulty());
        assertFalse(fall.scalesWithDifficulty());
        assertTrue(new LegacyDamageSource1710(fall, new HostHooks1710.Unfair()).scalesWithDifficulty());
        // a mod's own explosion that never asked for it, and one that did
        var plain = new legacyconnector.v1_7_10.net.minecraft.util.DamageSource("spell").setExplosion();
        assertFalse(new LegacyDamageSource1710(mob, plain).scalesWithDifficulty());
        assertTrue(new LegacyDamageSource1710(mob, plain.setDifficultyScaled()).scalesWithDifficulty());
        // an entity's source goes by the entity that hits
        assertFalse(new legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSource("spell", null).setDifficultyScaled().isDifficultyScaled());
    }

    /** A mob's arrow and a mod's plain explosion have types of the game's own, which scale by the modern rule; 1.7.10 asked what hit. */
    @Test
    void thePlainSourcesOfTheGamesTypesDoNotScale() throws ReflectiveOperationException {
        GameForTests.entities();
        var level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerLevel.class);
        var access = new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(types()));
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "damageSources", new net.minecraft.world.damagesource.DamageSources(access));
        var explosion = new legacyconnector.v1_7_10.net.minecraft.util.DamageSource("explosion").setExplosion();
        var modern = explosion.mcc$modern(level);
        assertFalse(modern.scalesWithDifficulty());
        assertTrue(modern.is(DamageTypes.EXPLOSION) || modern.is(DamageTypes.PLAYER_EXPLOSION));
        assertTrue(explosion.setDifficultyScaled().mcc$modern(level).scalesWithDifficulty());
        assertEquals(DamageSource.class, new legacyconnector.v1_7_10.net.minecraft.util.DamageSource("cactus").mcc$modern(level).getClass(), "nothing differs: the game's own");
    }

    private static net.minecraft.core.Registry<net.minecraft.world.damagesource.DamageType> types() {
        var registry = new net.minecraft.core.MappedRegistry<>(Registries.DAMAGE_TYPE, com.mojang.serialization.Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(Registries.DAMAGE_TYPE).listElements()
                .forEach(t -> registry.register(t.key(), t.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        return registry.freeze();
    }

    @Test
    void theModsJumpIsAskedAndMayUseTheGames() throws ReflectiveOperationException {
        var leaper = (HostHooks1710.Leaper) unsafe.allocateInstance(HostHooks1710.Leaper.class);
        var host = host(leaper);
        host.jumpFromGround();
        assertEquals(1, leaper.jumps);
    }

    /** isInWater answered the inWater field, also while the game asked handleWaterMovement. */
    @Test
    void isInWaterIsTheField() throws ReflectiveOperationException {
        var pirate = (HostHooks1710.Pirate) unsafe.allocateInstance(HostHooks1710.Pirate.class);
        host(pirate);
        pirate.wet = true;
        HostForwards1710.inWater(pirate, () -> {});
        assertEquals(java.util.List.of(true), pirate.asked);
    }

    /** The render manager drew an entity with its own light: the mod's, or that of the game's class below it. */
    @Test
    void whatLightsItself() throws ReflectiveOperationException {
        assertEquals(50, HostForwards1710.brightness(new HostHooks1710.Ember(), 0.5F));
        assertEquals(15728880, HostForwards1710.brightness(new HostHooks1710.Torch(), 0.5F));
        assertNull(HostForwards1710.brightness(new HostHooks1710.Plain(), 0.5F));
        for (var type : new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityWither.class, legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze.class,
                legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMagmaCube.class, legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderEye.class}) {
            assertEquals(15728880, HostForwards1710.brightness((legacyconnector.v1_7_10.net.minecraft.entity.Entity) unsafe.allocateInstance(type), 0), type.getName());
        }
        var orb = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) unsafe.allocateInstance(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb.class);
        assertEquals(120, HostForwards1710.brightness(orb, 0), "half of full light in the dark");
    }

    @Test
    void whatIsNeverInLava() throws ReflectiveOperationException {
        assertEquals(false, HostForwards1710.inLava(new HostHooks1710.Ember()));
        assertEquals(false, HostForwards1710.inLava((legacyconnector.v1_7_10.net.minecraft.entity.Entity) unsafe.allocateInstance(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMagmaCube.class)));
        assertNull(HostForwards1710.inLava(new HostHooks1710.Plain()));
        var ember = new HostHooks1710.Ember();
        var host = host(ember);
        unsafe.putBoolean(host, unsafe.objectFieldOffset(net.minecraft.world.entity.Entity.class.getDeclaredField("firstTick")), true); // the game's own answer: no
        ember.mcc$entity = host; // its call of super asks the host again, once
        assertFalse(host.isInLava());
    }

    /** The animals and monsters of a new chunk were placed without a word from the mob; every later one is asked. */
    @Test
    void aNewChunksMobsAreNotAsked() throws ReflectiveOperationException {
        var ember = new HostHooks1710.Ember();
        ember.shy = true;
        var host = host(ember);
        var level = (net.minecraft.world.level.LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {net.minecraft.world.level.LevelAccessor.class}, (p, m, a) -> null);
        assertTrue(host.checkSpawnRules(level, net.minecraft.world.entity.EntitySpawnReason.CHUNK_GENERATION));
        assertFalse(host.checkSpawnRules(level, net.minecraft.world.entity.EntitySpawnReason.NATURAL));
    }

    @Test
    void platesSightAndPushesAskTheMod() throws ReflectiveOperationException {
        var ghost = (HostHooks1710.Ghost) unsafe.allocateInstance(HostHooks1710.Ghost.class);
        var host = host(ghost);
        var other = (HostHooks1710.Ghost) unsafe.allocateInstance(HostHooks1710.Ghost.class);
        assertTrue(host.isIgnoringBlockTriggers());
        assertTrue(host.isInvisibleTo(null));
        assertFalse(HostForwards1710.knockBack(ghost, null, 4.0F, 1.0D, 0.0D)); // a push nobody gave
        assertTrue(HostForwards1710.pushed(ghost, other, 4.0F, 1.0D, 0.0D));
        org.junit.jupiter.api.Assertions.assertSame(other, ghost.knockedBy);
        var silent = (HostHooks1710.SaysWet) unsafe.allocateInstance(HostHooks1710.SaysWet.class);
        assertNull(HostForwards1710.ignoresTriggers(silent));
        assertNull(HostForwards1710.invisibleTo(silent, null));
        assertFalse(HostForwards1710.pushed(silent, other, 4.0F, 1.0D, 0.0D));
    }
}
