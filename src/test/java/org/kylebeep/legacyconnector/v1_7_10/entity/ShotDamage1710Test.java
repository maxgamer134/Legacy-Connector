package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Monsters1710;

/** What a shot does is the game's damage of that kind of shot, with the shot and who fired it: shields stop it and the death names the shooter. */
class ShotDamage1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static void is(ResourceKey<DamageType> kind, String type, boolean fire, boolean fired) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var shot = HostedMob1710.in(Monsters1710.Zombie.class, level);
        var shooter = fired ? HostedMob1710.in(Monsters1710.Zombie.class, level) : shot;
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
}
