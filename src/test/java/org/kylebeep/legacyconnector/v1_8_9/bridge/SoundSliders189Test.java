package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MovingSound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge;

/** 1.8.9 took a sound's volume slider from its event in sounds.json, whichever way the sound was played. */
class SoundSliders189Test {
    @TempDir
    static Path dir;
    private static Object keysBefore, categoriesBefore;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        // as the loader writes a mod's sounds.json
        Path json = Files.writeString(dir.resolve("sounds.json"), """
                {"tv": {"legacy_category": "master", "sounds": ["radiomod:tv"]}, "growl": {"legacy_category": "hostile", "sounds": ["radiomod:growl"]},
                 "song": {"legacy_category": "record", "sounds": ["radiomod:song"]}, "plain": {"sounds": ["radiomod:plain"]}}""");
        Map<String, String> keys = new HashMap<>(), categories = new HashMap<>();
        var read = SoundBridge.class.getDeclaredMethod("readSoundKeys", Path.class, String.class, Map.class, Map.class, boolean.class);
        read.setAccessible(true);
        read.invoke(null, json, "radiomod", keys, categories, false);
        categoriesBefore = swap("modSoundCategories", categories);
        keysBefore = swap("modSoundKeys", keys);
    }

    @AfterAll
    static void putBack() throws Exception {
        swap("modSoundKeys", keysBefore);
        swap("modSoundCategories", categoriesBefore);
    }

    private static Object swap(String name, Object value) throws Exception {
        var field = SoundBridge.class.getDeclaredField(name);
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, value);
        return before;
    }

    private static ResourceLocation id(String name) {
        return new ResourceLocation(name);
    }

    private static SoundSource slider(ISound sound) {
        return LegacySounds1122.instance(sound).getSource();
    }

    @Test
    void aSoundAtAPlaceIsNotUnderTheRecords() {
        assertEquals(SoundSource.MASTER, slider(PositionedSoundRecord.create(id("radiomod:tv"), 1, 2, 3)));
        assertEquals(SoundSource.HOSTILE, slider(PositionedSoundRecord.create(id("radiomod:growl"), 1, 2, 3)));
        assertEquals(SoundSource.RECORDS, slider(PositionedSoundRecord.create(id("radiomod:song"), 1, 2, 3)));
    }

    @Test
    void everyOtherWayToMakeASoundAsksTheEventToo() {
        assertEquals(SoundSource.HOSTILE, slider(PositionedSoundRecord.create(id("radiomod:growl"))));
        assertEquals(SoundSource.HOSTILE, slider(PositionedSoundRecord.create(id("radiomod:growl"), 1.0F)));
        assertEquals(SoundSource.HOSTILE, slider(new PositionedSoundRecord(id("radiomod:growl"), 1, 1, 1, 2, 3)));
        assertEquals(SoundSource.HOSTILE, slider(new MovingSound(id("radiomod:growl")) {
            @Override
            public void update() {}
        }));
    }

    @Test
    void theGamesOwnKeepTheirs() {
        assertEquals(SoundSource.RECORDS, slider(PositionedSoundRecord.create(id("records.cat"), 1, 2, 3)));
        assertEquals(SoundSource.MUSIC, slider(PositionedSoundRecord.create(id("music.game"))));
        assertEquals(SoundSource.MASTER, slider(PositionedSoundRecord.create(id("gui.button.press"), 1.0F)));
    }

    /** A 1.8 mod's own ISound: it has no getCategory. */
    private record Own(ResourceLocation getSoundLocation) implements ISound {
        @Override
        public boolean canRepeat() {
            return false;
        }

        @Override
        public int getRepeatDelay() {
            return 0;
        }

        @Override
        public float getVolume() {
            return 1;
        }

        @Override
        public float getPitch() {
            return 1;
        }

        @Override
        public float getXPosF() {
            return 1;
        }

        @Override
        public float getYPosF() {
            return 2;
        }

        @Override
        public float getZPosF() {
            return 3;
        }

        @Override
        public AttenuationType getAttenuationType() {
            return AttenuationType.LINEAR;
        }
    }

    @Test
    void aSoundOfTheModsOwnClassHasItsEventsToo() {
        assertEquals(SoundSource.HOSTILE, slider(new Own(id("radiomod:growl"))));
        assertEquals(SoundSource.MASTER, slider(new Own(id("radiomod:plain"))));
    }

    private static final class Noted extends WorldClient {
        final List<String> calls = new ArrayList<>();

        Noted() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public void playSound(double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch, boolean distanceDelay) {
            calls.add("here " + category);
        }

        @Override
        public void playSound(EntityPlayer player, double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch) {
            calls.add("near " + category);
        }

        @Override
        public void mcc$playSound(Entity of, EntityPlayer player, double x, double y, double z, SoundEvent sound, SoundCategory category, float volume, float pitch) {
            calls.add("all " + category);
        }
    }

    @Test
    void theWorldsSoundsAskTheEventFirst() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var player = EntityBridge1122.wrap(AServerPlayer.of(level, net.minecraft.world.level.GameType.SURVIVAL));
        var cow = EntityBridge1122.wrap(new Cow(EntityType.COW, level));
        var world = new Noted();
        for (String name : List.of("radiomod:growl", "radiomod:plain")) {
            Redirects189.playSoundEffect(world, 1, 2, 3, name, 1, 1);
            Redirects189.playSoundAtEntity(world, cow, name, 1, 1);
            Redirects189.playSound(world, player, true, name, 1, 1);
            Redirects189.playSound(world, player, false, name, 1, 1);
        }
        assertEquals(List.of("all HOSTILE", "all HOSTILE", "here HOSTILE", "near HOSTILE", "all BLOCKS", "all NEUTRAL", "here PLAYERS", "near PLAYERS"), world.calls);
    }
}
