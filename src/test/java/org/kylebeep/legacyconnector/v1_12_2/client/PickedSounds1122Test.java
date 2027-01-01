package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.Sound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.SoundEventAccessor;
import legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler;
import legacyconnector.v1_12_2.net.minecraft.client.audio.SoundManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.sound.SoundSetupEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.12.2's SoundManager.playSound asked a sound: createAccessor, then getSound; PositionedSound answers its volume and pitch times the file's. */
class PickedSounds1122Test {
    private static final ResourceLocation NAME = new ResourceLocation("testmod", "hum");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Hum extends PositionedSound {
        final List<String> asked = new ArrayList<>();
        boolean known = true;

        Hum() {
            super(NAME, SoundCategory.BLOCKS);
            volume = 0.5F;
            pitch = 2.0F;
        }

        @Override
        public SoundEventAccessor createAccessor(SoundHandler handler) {
            asked.add("event");
            if (!known) return null;
            sound = new Sound("testmod:hum1", 0.5F, 0.25F, 1, Sound.Type.FILE, true);
            return new SoundEventAccessor(NAME, null);
        }

        @Override
        public Sound getSound() {
            asked.add("file");
            return super.getSound();
        }
    }

    @Test
    void theSoundPicksItsFile() {
        var hum = new Hum();
        assertEquals(0.5F, hum.getVolume(), "no file yet");
        var played = new ArrayList<net.minecraft.client.resources.sounds.Sound>();
        assertNotNull(LegacySounds1122.picked(hum, net.minecraft.resources.ResourceLocation.parse("testmod:hum"), played::add));
        assertEquals(List.of("event", "file"), hum.asked);
        assertEquals("testmod:hum1", played.get(0).getLocation().toString());
        assertEquals(16, played.get(0).getAttenuationDistance());
        assertEquals(true, played.get(0).shouldStream());
        // once, in what the sound itself answers
        assertEquals(0.25F, hum.getVolume());
        assertEquals(0.5F, hum.getPitch());
        assertEquals(1.0F, played.get(0).getVolume().sample(net.minecraft.util.RandomSource.create()));
    }

    @Test
    void aSoundWithoutAnEventDoesNotPlay() {
        var hum = new Hum();
        hum.known = false;
        var played = new ArrayList<net.minecraft.client.resources.sounds.Sound>();
        assertNull(LegacySounds1122.picked(hum, net.minecraft.resources.ResourceLocation.parse("testmod:hum"), played::add));
        assertEquals(List.of(), played);
        assertEquals(List.of("event"), hum.asked);
    }

    public static final class Hears {
        final List<Object> managers = new ArrayList<>();

        @SubscribeEvent
        public void setup(SoundSetupEvent event) {
            managers.add(event.getManager());
        }
    }

    private static final class Mine extends SoundManager {
        final List<ISound> played = new ArrayList<>();

        Mine(SoundHandler handler) {
            super(handler, null);
        }

        @Override
        public void playSound(ISound sound) {
            played.add(sound);
        }
    }

    /** A mod's own manager is set up like the game's, and hears what is played once it stands in the handler. */
    @Test
    void aModsManagerTakesOver() {
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            var handler = new SoundHandler();
            assertSame(SoundManager.mcc$INSTANCE, SoundHandler.mcc$get$sndManager(handler));
            var mine = new Mine(handler);
            assertEquals(List.of(mine), mod.managers);
            SoundHandler.mcc$set$sndManager(handler, mine);
            var hum = new Hum();
            handler.playSound(hum);
            assertEquals(List.of(hum), mine.played);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
