package org.kylebeep.legacyconnector.v1_19_2.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class UnlistedAssets1192Test {
    private static final Identifier LISTED = Identifier.fromNamespaceAndPath("mod", "models/block/listed.json");
    private static final Identifier OVERRIDDEN = Identifier.fromNamespaceAndPath("mod", "models/block/template.json");
    private static final Identifier UNLISTED = Identifier.fromNamespaceAndPath("mod", "models/block/generated.json");
    private static final Identifier ABSENT = Identifier.fromNamespaceAndPath("mod", "models/block/absent.json");

    @Test
    void aFileAnUnlistedPackHasIsReadByIdAndEverythingElseIsTheListedEntry() {
        Map<Identifier, String> listed = new HashMap<>(Map.of(LISTED, "jar", OVERRIDDEN, "jar template"));
        AtomicInteger loads = new AtomicInteger();
        UnlistedAssets1192.Fallback<String> map = new UnlistedAssets1192.Fallback<>(listed, file -> {
            loads.incrementAndGet();
            if (file.equals(OVERRIDDEN)) return "generated over the template";
            if (file.equals(UNLISTED)) return "generated";
            return null;
        });

        assertEquals("jar", map.get(LISTED));
        assertEquals("generated over the template", map.get(OVERRIDDEN), "the unlisted pack's file wins, as the top pack did by id");
        assertEquals("generated", map.get(UNLISTED));
        assertEquals("generated", map.getOrDefault(UNLISTED, "none"));
        assertNull(map.get(ABSENT));
        assertEquals("none", map.getOrDefault(ABSENT, "none"));
        assertTrue(map.containsKey(UNLISTED));
        assertFalse(map.containsKey(ABSENT));
        int after = loads.get();
        map.get(UNLISTED);
        map.get(ABSENT);
        assertEquals(after, loads.get(), "hits and misses are read once");
        assertEquals(2, map.size(), "iteration covers the listed entries only");
    }
}
