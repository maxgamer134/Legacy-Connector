package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

/** A mod that moves the player's eye over some ticks: what the camera holds of it, against the game's own easing of the eye height. */
class EasedEyeTest {
    /** 1.21.1's {@code Camera}: the eye height it shows between two ticks. */
    private static final class GameCamera {
        float eyeHeight, eyeHeightOld;

        void tick(float eye) {
            eyeHeightOld = eyeHeight;
            eyeHeight += (eye - eyeHeight) * 0.5F;
        }

        float shown(float partial) {
            return eyeHeightOld + partial * (eyeHeight - eyeHeightOld);
        }
    }

    @Test
    void whatTheCameraHoldsOfTheChangeIsTakenOff() {
        GameCamera camera = new GameCamera(), plain = new GameCamera();
        EasedEye eased = new EasedEye();
        float change = 0.0F;
        for (int tick = 0; tick < 60; tick++) {
            // eight ticks down to a third of the height, a while there, eight ticks up again
            if (tick >= 20 && tick < 28) change -= 0.135F;
            if (tick >= 40 && tick < 48) change += 0.135F;
            camera.tick(1.62F + change);
            plain.tick(1.62F);
            eased.tick(change, true);
            for (float partial : new float[] {0.0F, 0.25F, 0.5F, 1.0F})
                assertEquals(plain.shown(partial), camera.shown(partial) - eased.held(partial, change), 1.0E-5F, "tick " + tick + " + " + partial);
        }
    }

    /** A hero who grew back: the mod writes the normal eye and takes its renderer out in one tick, while the camera still holds a part of the change. */
    @Test
    void theViewStaysAtTheEyeWhenTheModTakesItsRendererOut() {
        GameCamera camera = new GameCamera();
        EasedEye eased = new EasedEye();
        float change = 0.0F;
        for (int tick = 0; tick < 60; tick++) {
            if (tick >= 20 && tick < 30) change += 0.152F - (tick == 20 ? 1.52F : 0.0F);
            if (tick == 30) change = 0.0F;
            boolean renderer = tick >= 20 && tick < 30;
            camera.tick(1.62F + change);
            eased.tick(change, renderer);
            if (tick < 30) continue;
            for (float partial : new float[] {0.0F, 0.5F, 1.0F})
                assertEquals(1.62F, camera.shown(partial) - eased.lag(partial, change), 1.0E-3F, "tick " + tick + " + " + partial);
        }
    }

    /** A mod that only writes the eye height (no renderer of its own) keeps the game's soft camera. */
    @Test
    void withoutAModsRendererTheGamesEasingStays() {
        EasedEye eased = new EasedEye();
        for (int i = 0; i < 5; i++) eased.tick(-0.8F, false);
        eased.tick(0.0F, false);
        assertEquals(0.0F, eased.lag(0.5F, 0.0F), 0.0F);
    }

    @Test
    void aCameraPutAtTheEyeHoldsAllOfIt() {
        assertEquals(-0.54F, new EasedEye().held(0.3F, -0.54F), 0.0F);
    }

    /** The camera asks with every tick and frame: without a 1.7.10 mod neither the game nor the player's legacy object is touched (there is no game here). */
    @Test
    void withoutAModOfThisVersionNothingIsLookedUp() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var entity = (net.minecraft.world.entity.Entity) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(net.minecraft.world.entity.item.ItemEntity.class);
        Field answer = LegacyRendererOverrides.class.getDeclaredField("legacyPresent");
        answer.setAccessible(true);
        Object before = answer.get(null);
        answer.set(null, Boolean.FALSE);
        try {
            assertEquals(0.0F, LegacyRendererOverrides.eyeChange(entity), 0.0F);
            assertEquals(0.0F, LegacyRendererOverrides.eyeChange(null), 0.0F);
        } finally {
            answer.set(null, before);
        }
    }

    @Test
    void anOrdinaryPlayerHasNone() {
        EasedEye eased = new EasedEye();
        for (int i = 0; i < 5; i++) eased.tick(0.0F, false);
        assertEquals(0.0F, eased.held(0.5F, 0.0F), 0.0F);
    }
}
