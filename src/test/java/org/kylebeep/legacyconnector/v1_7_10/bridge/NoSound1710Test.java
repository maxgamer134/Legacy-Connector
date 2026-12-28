package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The sound "none", which 1.7.10 did not have and did not play: a mob's step of that name threw on the server. */
class NoSound1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A level that notes the sounds it is asked for, and fails on a sound that is not there, as the game's levels do. */
    private static final class Hearing extends ServerLevel {
        private List<String> heard;

        private Hearing() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        static Hearing on(boolean client) throws ReflectiveOperationException {
            var level = Allocated.of(Hearing.class);
            level.heard = new ArrayList<>();
            var the = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            the.setAccessible(true);
            var unsafe = (sun.misc.Unsafe) the.get(null);
            unsafe.putBoolean(level, unsafe.objectFieldOffset(Level.class.getDeclaredField("isClientSide")), client);
            return level;
        }

        @Override
        public void playSound(Player except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch) {
            heard.add(sound.value().location().toString());
        }

        @Override
        public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distance) {
            heard.add(sound.location().toString());
        }
    }

    @Test
    void noneIsPlayedOnNeitherSide() throws ReflectiveOperationException {
        for (boolean client : new boolean[] {false, true}) {
            var level = Hearing.on(client);
            SoundBridge.play(level, null, 0, 0, 0, "none", 0.15F, 1.0F);
            SoundBridge.play(level, null, 0, 0, 0, "", 1.0F, 1.0F);
            SoundBridge.play(level, null, 0, 0, 0, null, 1.0F, 1.0F);
            assertEquals(List.of(), level.heard, client ? "client" : "server");
            SoundBridge.play(level, null, 0, 0, 0, "mob.cow.say", 1.0F, 1.0F);
            assertEquals(List.of("minecraft:entity.cow.ambient"), level.heard, client ? "client" : "server");
        }
    }

    /** A mod that names "none" for a splash, a block's step or an event's sound wants silence, not the game's own sound. */
    @Test
    void noneInPlaceOfAGameSoundIsSilence() {
        assertEquals(SoundEvents.EMPTY, SoundBridge.soundOrSilence("none"));
        assertNull(SoundBridge.soundOrSilence(""), "names nothing");
        assertNull(SoundBridge.soundOrSilence(null), "names nothing");
        assertEquals(SoundBridge.sound("mob.cow.say"), SoundBridge.soundOrSilence("mob.cow.say"));
    }
}
