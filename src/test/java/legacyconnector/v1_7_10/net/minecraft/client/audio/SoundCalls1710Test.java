package legacyconnector.v1_7_10.net.minecraft.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.LegacyEnums;

/** The old sound classes as mods read and drive them. */
class SoundCalls1710Test {
    private static final class Engine extends net.minecraft.client.sounds.SoundManager {
        int stops;
        int changes;
        SoundSource changed;

        Engine() {
            super(null);
        }

        @Override
        public void stop() {
            stops++;
        }

        @Override
        public void updateSourceVolume(SoundSource source, float volume) {
            changes++;
            changed = source;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theMissingSoundIsTheOldPlaceholder() {
        SoundPoolEntry missing = SoundHandler.missing_sound;
        assertEquals("meta:missing_sound", missing.getSoundPoolEntryLocation().toString());
        assertEquals(0.0D, missing.getPitch());
        assertEquals(0.0D, missing.getVolume());
        assertFalse(missing.isStreamingSound());
    }

    @Test
    void anEntryKeepsWhetherItStreamsAlsoWhenCopied() {
        var streamed = new SoundPoolEntry(new ResourceLocation("a:b"), 1.0D, 1.0D, true);
        assertTrue(streamed.isStreamingSound());
        assertTrue(new SoundPoolEntry(streamed).isStreamingSound());
        assertFalse(new SoundPoolEntry(new ResourceLocation("a:b"), 1.0D, 1.0D, false).isStreamingSound());
    }

    /** Only the master slider at zero stops what is playing. */
    @Test
    void theMasterSliderAtZeroStopsTheSounds() throws Exception {
        try (RunningGame game = new RunningGame()) {
            Engine engine = Allocated.of(Engine.class);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "soundManager", engine);
            SoundHandler.INSTANCE.setSoundLevel(SoundCategory.BLOCKS, 0.0F);
            assertEquals(0, engine.stops);
            assertEquals(1, engine.changes);
            assertEquals(SoundSource.BLOCKS, engine.changed);
            SoundHandler.INSTANCE.setSoundLevel(SoundCategory.MASTER, 0.0F);
            assertEquals(1, engine.stops);
        }
    }

    /** getSoundCategoryVolume answers 1 only for null and MASTER itself; any other category has its own slider's value. */
    @Test
    void aCategoryAModAddedHasItsOwnVolume() {
        SoundCategory added = LegacyEnums.add(SoundCategory.class, "TEST_OWN_VOLUME", "testownvolume", 91);
        var settings = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(null);
        settings.setSoundLevel(added, 0.25F);
        assertEquals(0.25F, SoundManager.INSTANCE.getSoundCategoryVolume(added));
        assertEquals(1.0F, SoundManager.INSTANCE.getSoundCategoryVolume(SoundCategory.MASTER));
        assertEquals(1.0F, SoundManager.INSTANCE.getSoundCategoryVolume(null));
    }

    /** The old URL was "mcsounddomain:" domain ":" path with the names as they are, capitals too. */
    @Test
    void theUrlOfASoundFileKeepsItsCapitals() {
        var url = SoundManager.getURLForSoundResource(new ResourceLocation("MyDomain", "sounds/Music/Track.ogg"));
        assertEquals("mcsounddomain:MyDomain:sounds/Music/Track.ogg", url.toString());
    }
}
