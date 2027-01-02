package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.audio.ISound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.MovingSound;
import legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomSound;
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
import org.kylebeep.legacyconnector.RunningGame;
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
        write("radiomod", """
                {"tv": {"legacy_category": "master", "sounds": ["radiomod:tv"]}, "growl": {"legacy_category": "hostile", "sounds": ["radiomod:growl"]},
                 "song": {"legacy_category": "record", "sounds": ["radiomod:song"]}, "plain": {"legacy_category": "master", "sounds": ["radiomod:plain"]}}""");
        // a folder that is not named as the mod; and what the mod says of the game's own sounds
        write("radio_sounds", """
                {"wave": {"legacy_category": "weather", "sounds": ["radio_sounds:wave"]}}""");
        write("minecraft", """
                {"random.pop": {"legacy_category": "hostile", "sounds": ["radiomod:pop"]}, "random.click": {"replace": true, "legacy_category": "ambient",
                 "sounds": ["radiomod:click"]}, "mob.beaver.say": {"legacy_category": "neutral", "sounds": ["radiomod:beaver"]}}""");
        Map<String, String> keys = new HashMap<>(), categories = new HashMap<>();
        var read = SoundBridge.class.getDeclaredMethod("readSounds", Path.class, Set.class, Map.class, Map.class);
        read.setAccessible(true);
        read.invoke(null, dir, Set.of("radiomod"), keys, categories);
        assertNull(keys.get("wave")); // no bare name for it: the game looked for that one in minecraft
        categoriesBefore = swap("modSoundCategories", categories);
        keysBefore = swap("modSoundKeys", keys);
    }

    private static void write(String folder, String json) throws Exception {
        Files.writeString(Files.createDirectory(dir.resolve(folder)).resolve("sounds.json"), json);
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
        // the sound's place is looked up in the client's world
        try (var game = new RunningGame()) {
            return LegacySounds1122.instance(sound).getSource();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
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

    @Test
    void theGamesOwnGoWhereItsSoundsJsonPutThem() {
        assertEquals(SoundSource.BLOCKS, slider(PositionedSoundRecord.create(id("random.explode"), 1, 2, 3)));
        assertEquals(SoundSource.HOSTILE, slider(PositionedSoundRecord.create(id("mob.zombie.say"), 1, 2, 3)));
        assertEquals(SoundSource.AMBIENT, slider(new PositionedSoundRecord(id("fireworks.largeBlast"), 1, 1, 1, 2, 3)));
        // 1.7.10 asks the same table
        assertEquals(SoundSource.NEUTRAL, SoundBridge.legacySource("step.stone", SoundSource.BLOCKS));
        assertEquals(SoundSource.PLAYERS, SoundBridge.legacySource("minecraft:random.orb", SoundSource.BLOCKS));
        assertEquals(SoundSource.BLOCKS, SoundBridge.legacySource("random.nothing", SoundSource.BLOCKS));
    }

    @Test
    void aModChangesOneOfTheGamesOwnOnlyByReplacingIt() {
        assertEquals(SoundSource.PLAYERS, SoundBridge.legacySource("random.pop", null));
        assertEquals(SoundSource.AMBIENT, SoundBridge.legacySource("random.click", null));
        assertEquals(SoundSource.NEUTRAL, SoundBridge.legacySource("mob.beaver.say", null));
    }

    @Test
    void theFolderIsTheOneTheSoundNames() {
        assertEquals(SoundSource.WEATHER, slider(PositionedSoundRecord.create(id("radio_sounds:wave"), 1, 2, 3)));
        assertEquals(SoundSource.WEATHER, SoundBridge.legacySource("radio_sounds:wave", SoundSource.BLOCKS));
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
        for (String name : List.of("radiomod:growl", "radiomod:unheard")) {
            Redirects189.playSoundEffect(world, 1, 2, 3, name, 1, 1);
            Redirects189.playSoundAtEntity(world, cow, name, 1, 1);
            Redirects189.playSound(world, player, true, name, 1, 1);
            Redirects189.playSound(world, player, false, name, 1, 1);
            world.playSound(1, 2, 3, name, 1, 1, false);
            world.calls.add("sent " + new SPacketCustomSound(name, 1, 2, 3, 1, 1).getCategory());
        }
        assertEquals(List.of("all HOSTILE", "all HOSTILE", "here HOSTILE", "near HOSTILE", "here HOSTILE", "sent HOSTILE",
                "all BLOCKS", "all NEUTRAL", "here PLAYERS", "near PLAYERS", "here BLOCKS", "sent NEUTRAL"), world.calls);
    }
}
