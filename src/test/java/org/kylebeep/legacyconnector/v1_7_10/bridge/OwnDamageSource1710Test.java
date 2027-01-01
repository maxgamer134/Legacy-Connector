package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyDamageSource1710;

/** Events and mobs get the damage source a mod made, whichever type of the game the layer picked for the damage. */
class OwnDamageSource1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static net.minecraft.world.damagesource.DamageSource game(String type) {
        return new net.minecraft.world.damagesource.DamageSource(Holder.direct(new DamageType(type, 0)));
    }

    @Test
    void aModsSourceComesBack() {
        DamageSource own = new DamageSource("radiation").setDamageBypassesArmor();
        for (String picked : new String[] {"generic", "cactus", "inFire", "magic", "anvil", "fallingBlock", "explosion"})
            assertSame(own, EventBridge1710.legacySource(new LegacyDamageSource1710(game(picked), own)), picked);
    }

    @Test
    void theGamesSourcesAreTheConstants() {
        assertSame(DamageSource.generic, EventBridge1710.legacySource(game("generic")));
        assertSame(DamageSource.inFire, EventBridge1710.legacySource(game("inFire")));
        assertSame(DamageSource.onFire, EventBridge1710.legacySource(game("onFire")));
        assertSame(DamageSource.fall, EventBridge1710.legacySource(game("fall")));
        assertSame(DamageSource.outOfWorld, EventBridge1710.legacySource(game("genericKill")));
        assertSame(DamageSource.anvil, EventBridge1710.legacySource(game("anvil")));
        assertSame(DamageSource.fallingBlock, EventBridge1710.legacySource(game("fallingStalactite")));
        assertEquals("sweetBerryBush", EventBridge1710.legacySource(game("sweetBerryBush")).getDamageType());
        assertTrue(DamageSource.inFire.isFireDamage());
    }
}
