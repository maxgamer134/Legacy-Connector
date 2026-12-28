package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The {@code jukebox_song} entry written for a legacy {@code RecordItem}. */
class LegacyJukeboxSongsTest {
    @Test
    void songEntryHasTheFieldsOfTheJukeboxSongCodec() {
        JsonObject json = LegacyJukeboxSongs.song(Identifier.fromNamespaceAndPath("mod", "disc_sound"), "item.mod.disc.desc", 2400, 5);
        assertEquals("mod:disc_sound", json.get("sound_event").getAsString());
        assertEquals("item.mod.disc.desc", json.getAsJsonObject("description").get("translate").getAsString());
        assertEquals(120.0f, json.get("length_in_seconds").getAsFloat());
        assertEquals(5, json.get("comparator_output").getAsInt());
    }

    @Test
    void comparatorOutputAndLengthAreClampedToWhatTheCodecAccepts() {
        JsonObject json = LegacyJukeboxSongs.song(Identifier.fromNamespaceAndPath("mod", "s"), "k", 0, 99);
        assertEquals(15, json.get("comparator_output").getAsInt());
        assertEquals(0.05f, json.get("length_in_seconds").getAsFloat());
        assertEquals(0, LegacyJukeboxSongs.song(Identifier.fromNamespaceAndPath("mod", "s"), "k", 20, -3).get("comparator_output").getAsInt());
    }

    /** A disc whose sound event a mod only constructed (never registered) gets its song's event inline, in the shape SoundEvent's codec reads. */
    @Test
    void unregisteredSoundEventIsWrittenInlineAndReadBackBySoundEventCodec() {
        JsonObject inline = LegacyJukeboxSongs.inlineSoundEvent(Identifier.fromNamespaceAndPath("mod", "disc_sound"));
        var decoded = net.minecraft.sounds.SoundEvent.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, inline).getOrThrow();
        assertEquals(Identifier.fromNamespaceAndPath("mod", "disc_sound"), decoded.value().getLocation());
    }

    /** An Ogg page: capture pattern, version 0, header type, granule position, serial, sequence, CRC (unchecked), one segment of the packet. */
    private static byte[] page(long granule, byte[] packet) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(28 + packet.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("OggS".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).put((byte) 0).put((byte) 0).putLong(granule).putInt(1).putInt(0).putInt(0);
        b.put((byte) 1).put((byte) packet.length).put(packet);
        return b.array();
    }

    @Test
    void oggVorbisLengthIsTheLastGranuleOverTheSampleRate() throws Exception {
        java.nio.ByteBuffer id = java.nio.ByteBuffer.allocate(30).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        id.put((byte) 1).put("vorbis".getBytes(java.nio.charset.StandardCharsets.US_ASCII)).putInt(0).put((byte) 2).putInt(44100);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(page(0, id.array()));
        out.write(page(44100L * 5, new byte[40]));
        out.write(page(44100L * 185 + 22050, new byte[40]));
        assertEquals(185.5, LegacyJukeboxSongs.oggVorbisSeconds(out.toByteArray()), 1e-9);
        assertEquals(0.0, LegacyJukeboxSongs.oggVorbisSeconds(new byte[100]));
        assertEquals(0.0, LegacyJukeboxSongs.oggVorbisSeconds(page(0, new byte[40])));
    }
}
