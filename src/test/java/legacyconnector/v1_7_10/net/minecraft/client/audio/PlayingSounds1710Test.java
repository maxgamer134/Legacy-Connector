package legacyconnector.v1_7_10.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's {@code SoundManager.playingSounds} held every sound that played, the game's own too. */
class PlayingSounds1710Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @Test
    void theGamesOwnSoundIsNamed() {
        SoundInstance fuse = new SimpleSoundInstance(ResourceLocation.parse("entity.creeper.primed"), SoundSource.HOSTILE, 1.0F, 1.0F, RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 1.5D, 64.0D, 2.5D, false);
        var first = SoundHandler.INSTANCE.mcc$playingSounds(List.of(fuse), s -> false);
        assertEquals(1, first.size());
        ISound view = first.values().iterator().next();
        assertEquals("creeper.primed", view.getPositionedSoundLocation().getResourcePath());
        // asked again it is the same one, known by now
        assertSame(view, SoundHandler.INSTANCE.mcc$playingSounds(List.of(fuse), s -> s == view).values().iterator().next());
        // a mod takes it out of the map: it plays on, but the sound manager no longer has it
        SoundHandler.INSTANCE.mcc$takeOut(view);
        assertEquals(java.util.Map.of(), SoundHandler.INSTANCE.mcc$playingSounds(List.of(fuse), s -> s == view));
    }
}
