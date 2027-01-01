package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Discs1710;

/** Which discs of mods get a song of the game. */
class Records1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aDiscWithoutANameHasNoSong() {
        var plain = new Discs1710.Plain("lc_test_song");
        var nameless = new Discs1710.Plain("");
        var own = new Discs1710.Own("lc_test_own");
        assertNotNull(Records1710.songKey(plain));
        assertNull(Records1710.songKey(nameless));
        assertNull(Records1710.songKey(own));
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        Records1710.contribute(out);
        assertEquals(1, out.keySet().stream().filter(k -> k.contains("lc_test_")).count(), out.keySet().toString());
        assertEquals(0, out.keySet().stream().filter(k -> k.endsWith("/.json")).count(), out.keySet().toString());
    }

    /** {@code RenderGlobal.playRecord} asked the disc for its name when it began to play. */
    @Test
    void aDiscSaysItsNameWhenItPlays() {
        String[] says = {"first"};
        var disc = new Discs1710.Plain("lcname_song") {
            @Override
            public String getRecordNameLocal() {
                return says[0];
            }
        };
        var song = Records1710.songKey(disc).location();
        assertEquals("first", Records1710.nameNow(song));
        says[0] = "second";
        assertEquals("second", Records1710.nameNow(song));
        assertNull(Records1710.nameNow(net.minecraft.resources.ResourceLocation.withDefaultNamespace("cat")));
    }
}
