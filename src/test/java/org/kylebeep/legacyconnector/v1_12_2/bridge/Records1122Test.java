package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemRecord;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Discs1122;

/** 1.12.2's jukebox took every disc, whatever its sound. */
class Records1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static SoundEvent sound(String domain, String path) {
        return new SoundEvent(new ResourceLocation(domain, path));
    }

    @Test
    void aDiscWithASoundOfTheGameHasASongOfItsOwn() {
        var game = sound("minecraft", "entity.pig.ambient");
        var first = new Discs1122.Plain("first", game);
        var second = new Discs1122.Plain("second", game);
        assertNotNull(Records1122.songKey(first));
        assertNotNull(Records1122.songKey(second));
        assertNotEquals(Records1122.songKey(first), Records1122.songKey(second), "two discs with one sound");
        assertSame(second, ItemRecord.getBySound(game), "the last one by its sound, as in 1.12.2");
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        Records1122.contribute(out);
        var songs = out.entrySet().stream().filter(e -> e.getKey().contains("lctestdiscs")).toList();
        assertEquals(2, songs.stream().filter(e -> e.getKey().endsWith("/first.json") || e.getKey().endsWith("/second.json")).count(), out.keySet().toString());
        var song = songs.stream().filter(e -> e.getKey().endsWith("/first.json")).findFirst().orElseThrow();
        assertTrue(new String(song.getValue().get(), StandardCharsets.UTF_8).contains("minecraft:entity.pig.ambient"));
    }

    @Test
    void aDiscThatPlaysItselfIsLeftToItsCode() {
        assertNull(Records1122.songKey(new Discs1122.Own("own", sound("minecraft", "entity.cow.ambient"))));
    }

    /** Jukeboxes in saved worlds name the songs. */
    @Test
    void theSongOfAModsOwnSoundKeepsItsName() {
        var key = Records1122.songKey(new Discs1122.Plain("third", sound("lctestdiscs", "tune")));
        assertNotNull(key);
        assertTrue(key.location().getPath().endsWith("tune"), key.toString());
    }

    /** {@code RenderGlobal.playRecord} asked the disc for its name when it began to play; the song of the data pack has one text. */
    @Test
    void aDiscSaysItsNameWhenItPlays() {
        String[] says = {"first"};
        var disc = new Discs1122.Plain("named", sound("lctestdiscs", "named")) {
            @Override
            public String getRecordNameLocal() {
                return says[0];
            }
        };
        var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK.holderOwner();
        var song = net.minecraft.core.Holder.Reference.<net.minecraft.world.item.JukeboxSong>createStandAlone((net.minecraft.core.HolderOwner) registry, Records1122.songKey(disc));
        var inThePack = net.minecraft.network.chat.Component.literal("pack");
        assertEquals("first", org.kylebeep.legacyconnector.core.client.DiscNames.now(inThePack, song).getString());
        says[0] = "second";
        assertEquals("second", org.kylebeep.legacyconnector.core.client.DiscNames.now(inThePack, song).getString());
        var game = net.minecraft.core.Holder.Reference.<net.minecraft.world.item.JukeboxSong>createStandAlone((net.minecraft.core.HolderOwner) registry, net.minecraft.world.item.JukeboxSongs.CAT);
        assertSame(inThePack, org.kylebeep.legacyconnector.core.client.DiscNames.now(inThePack, game));
    }
}
