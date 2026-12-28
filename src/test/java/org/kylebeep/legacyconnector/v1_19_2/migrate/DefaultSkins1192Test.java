package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.junit.jupiter.api.Test;

/** The 1.16-1.19.2 default skin members {@link DefaultSkins1192} answers, on the 1.21.1 classes. */
class DefaultSkins1192Test {
    @Test
    void steveAndAlexAreTheWideSteveAndTheSlimAlexOfTheNewSet() {
        assertEquals("minecraft:textures/entity/player/wide/steve.png", DefaultSkins1192.steve().toString());
        assertEquals("minecraft:textures/entity/player/slim/alex.png", DefaultSkins1192.alex().toString());
    }

    @Test
    void isAlexDefaultFollowsTheModelTheGameDraws() {
        boolean slim = false, wide = false;
        for (int i = 0; i < 64; i++) {
            UUID id = new UUID(i * 7919L, i * 104729L);
            boolean alex = DefaultSkins1192.isAlexDefault(id);
            assertEquals(DefaultPlayerSkin.get(id).model() == PlayerSkin.Model.SLIM, alex, id.toString());
            slim |= alex;
            wide |= !alex;
        }
        assertTrue(slim && wide, "both models occur");
    }
}
