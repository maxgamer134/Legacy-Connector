package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's {@code SoundManager.playingSounds} held every sound that played, the game's own too. */
class PlayingSounds1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void theGamesOwnSoundIsNamed() {
        SoundInstance fuse = new SimpleSoundInstance(ResourceLocation.parse("entity.creeper.primed"), SoundSource.HOSTILE, 1.0F, 1.0F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, 2.5D, false);
        var first = LegacySounds1122.playing(List.of(fuse), s -> false);
        assertEquals(1, first.size());
        assertEquals("entity.creeper.primed", first.keySet().iterator().next().getSoundLocation().getPath());
        assertEquals(first, LegacySounds1122.playing(List.of(fuse), s -> s == fuse), "asked again it is the same one, with the same source name");
        // a mod takes it out of the map: it plays on, but the sound manager no longer has it
        LegacySounds1122.takeOut(first.keySet().iterator().next());
        assertEquals(java.util.Map.of(), LegacySounds1122.playing(List.of(fuse), s -> s == fuse));
        assertEquals(1, LegacySounds1122.playing(List.of(new SimpleSoundInstance(ResourceLocation.parse("entity.creeper.primed"), SoundSource.HOSTILE, 1.0F, 1.0F,
                RandomSource.create(1L), false, 0, SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, 2.5D, false)), s -> false).size(), "the next one of the same kind is listed");
    }

    /** What legacy code keeps of the old engine: a removal of any kind reaches the store. */
    @Test
    void whatIsTakenOutOfTheViewReachesTheStore() {
        var store = new java.util.LinkedHashMap<>(java.util.Map.of("a", 1));
        store.put("b", 2);
        store.put("c", 3);
        java.util.Map<String, Integer> view = new org.kylebeep.legacyconnector.core.client.LiveMap<>(() -> new java.util.LinkedHashMap<>(store), store::get, store::remove);
        assertEquals(1, view.remove("a"));
        view.values().remove(2);
        assertEquals(java.util.Map.of("c", 3), store);
        view.clear();
        assertEquals(java.util.Map.of(), store);
    }
}
