package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Monsters1122;

/** What a shot does is the game's damage of that kind of shot, with the shot and who fired it: shields stop it and the death names the shooter. */
class ShotDamage1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static void is(ResourceKey<DamageType> kind, String type, boolean fire, boolean fired) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var shot = HostedMob1122.in(Monsters1122.Zombie.class, level);
        var shooter = fired ? HostedMob1122.in(Monsters1122.Zombie.class, level) : shot;
        DamageSource source = new EntityDamageSourceIndirect(type, shot, shooter).setProjectile();
        if (fire) source.setFireDamage();
        var modern = source.mcc$modern(level);
        assertTrue(modern.is(kind), type + " is " + modern.typeHolder().unwrapKey().orElseThrow());
        assertSame(shot.mcc$entity, modern.getDirectEntity());
        assertSame(shooter.mcc$entity, modern.getEntity());
    }

    @Test
    void theKindsOfShots() throws ReflectiveOperationException {
        is(DamageTypes.FIREBALL, "fireball", true, true);
        is(DamageTypes.UNATTRIBUTED_FIREBALL, "onFire", true, false);
        is(DamageTypes.MOB_PROJECTILE, "mob", false, true);
        is(DamageTypes.THROWN, "thrown", false, true);
    }

    /** The original's attackEntityFrom threw the victim back only when there was an attacker, and away from it; the game's own falling anvil throws back without one. */
    @Test
    void onlyAnAttackerThrowsBack() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var noKnockback = net.minecraft.tags.DamageTypeTags.NO_KNOCKBACK;
        for (DamageSource s : new DamageSource[] {DamageSource.ANVIL, DamageSource.FALLING_BLOCK, new DamageSource("radiation")})
            assertTrue(s.mcc$modern(level).is(noKnockback), s.damageType);
        assertFalse(level.damageSources().anvil(null).is(noKnockback), "the game's own stays as it is");
        var shot = HostedMob1122.in(Monsters1122.Zombie.class, level);
        var shooter = HostedMob1122.in(Monsters1122.Zombie.class, level);
        var hit = new EntityDamageSourceIndirect("thrown", shot, shooter).setProjectile().mcc$modern(level);
        assertFalse(hit.is(noKnockback));
        shooter.mcc$entity.setPosRaw(3, 0, 5);
        shot.mcc$entity.setPosRaw(1, 0, 1);
        assertArrayEquals(new double[] {2, 4}, org.kylebeep.legacyconnector.v1_20_1.migrate.DamageRules1201.pushedFrom(
                (net.minecraft.world.entity.LivingEntity) shot.mcc$entity, hit));
    }
}
