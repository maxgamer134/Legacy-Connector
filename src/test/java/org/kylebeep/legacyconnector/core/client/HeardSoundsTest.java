package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * What a sound handler of an old mod is given for a sound the game is about to play, before a file is picked for it. Such handlers look the sound up in the
 * registry by its name and play it again at a part of its volume (thin air, a muffling helmet).
 */
class HeardSoundsTest {
    private static SoundInstance played(String mod, String path) {
        return new SimpleSoundInstance(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(mod, path), SoundSource.NEUTRAL, 0.4F, 1.5F,
                RandomSource.create(1), false, 0, SoundInstance.Attenuation.LINEAR, 1, 2, 3, false);
    }

    @Test
    void itsVolumeAndPitchAreTheOnesItWasStartedWith() throws ReflectiveOperationException {
        GameForTests.boot();
        var heard = org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.legacy(played("minecraft", "entity.cow.ambient"));
        assertEquals(0.4F, heard.getVolume());
        assertEquals(1.5F, heard.getPitch());
        var handler = Allocated.of(legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.class);
        Allocated.set(handler, legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.class, "playing", new java.util.WeakHashMap<>());
        var old = handler.mcc$legacy(played("minecraft", "entity.cow.ambient"));
        assertEquals(0.4F, old.getVolume());
        assertEquals(1.5F, old.getPitch());
    }

    @Test
    void aSoundOfAModForThisGameIsFoundByItsNameButNotListed() {
        GameForTests.boot();
        var name = new ResourceLocation("modernmadeup", "machine.hum");
        assertNull(SoundEvent.REGISTRY.getObject(name));
        var heard = org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.legacy(played("modernmadeup", "machine.hum"));
        assertEquals(name, heard.getSoundLocation());
        Object found = SoundEvent.REGISTRY.getObject(heard.getSoundLocation());
        assertNotNull(found);
        assertSame(found, SoundEvent.REGISTRY.getObject(name));
        assertEquals(name, ((SoundEvent) found).getSoundName());
        boolean listed = false;
        for (Object o : SoundEvent.REGISTRY) listed |= o == found;
        assertFalse(listed);
    }
}
