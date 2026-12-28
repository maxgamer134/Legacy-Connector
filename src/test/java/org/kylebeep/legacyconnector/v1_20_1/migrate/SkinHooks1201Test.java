package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The values the hooks of 1.20.1's skin getters and of setSecondsOnFire leave in 1.21.1's one skin record and fire ticks. */
class SkinHooks1201Test {
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    private static final PlayerSkin SKIN = new PlayerSkin(id("skin"), "url", id("cape"), id("elytra"), PlayerSkin.Model.SLIM, true);

    @Test
    void aHookChangesOnlyItsPart() {
        assertEquals(id("skin"), MixinTargetCompat.textureOfSkin(SKIN));
        assertEquals("slim", MixinTargetCompat.modelNameOfSkin(SKIN));
        assertEquals(new PlayerSkin(id("other"), "url", id("cape"), id("elytra"), PlayerSkin.Model.SLIM, true), MixinTargetCompat.skinWithTexture(id("other"), SKIN));
        assertEquals(new PlayerSkin(id("skin"), "url", id("cape"), id("elytra"), PlayerSkin.Model.WIDE, true), MixinTargetCompat.skinWithModelName("default", SKIN));
        assertNull(MixinTargetCompat.skinWithTexture(null, SKIN));
    }

    @Test
    void onlyAnAnswerWithAPlaceReplacesTheSkin() {
        CallbackInfoReturnable<Object> silent = new CallbackInfoReturnable<>("hook", true, null);
        assertSame(SKIN, MixinTargetCompat.answered(silent, SKIN, "x"));
        CallbackInfoReturnable<Object> answered = new CallbackInfoReturnable<>("hook", true, null);
        answered.setReturnValue("y");
        assertEquals("x", MixinTargetCompat.answered(answered, SKIN, "x"));
        assertSame(SKIN, MixinTargetCompat.answered(answered, SKIN, null));
    }

    @Test
    void unchangedSecondsKeepTheTicks() {
        assertEquals(50, MixinTargetCompat.withSecondsOnFire(50, 3));
        assertEquals(20, MixinTargetCompat.withSecondsOnFire(50, 1));
    }
}
