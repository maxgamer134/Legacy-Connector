package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The alias guard of {@link BlockBridge#aliasRenamed} against a model of NeoForge's registry (keys + alias map). */
class AliasRenamedTest {
    private final Set<Identifier> keys = new HashSet<>();
    private final Map<Identifier, Identifier> aliases = new HashMap<>();

    private static Identifier rl(String p) {
        return Identifier.fromNamespaceAndPath("ether", p);
    }

    private Identifier resolve(Identifier id) {
        int guard = 0;
        while (!keys.contains(id) && aliases.containsKey(id) && guard++ < 10) id = aliases.get(id);
        return id;
    }

    private boolean alias(String old, String now) {
        if (!BlockBridge.aliasable(rl(old), rl(now), keys::contains, this::resolve)) return false;
        aliases.put(rl(old), rl(now));
        return true;
    }

    @Test
    void aWholeKeyIsLookedUpAsItIs() {
        org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_US", "tile.aliastest.tank.basic.name", "Portable Tank");
        assertEquals("portable_tank", BlockBridge.ownName("tile.aliastest.tank.basic.name"));
        assertEquals("portable_tank", BlockBridge.ownName("tile.aliastest.tank.basic"));
        assertEquals("cache_basic", BlockBridge.ownName("tile.aliastest.cache.basic.name")); // no English name: not "name"
    }

    @Test
    void samePairTwiceIsAddedOnce() {
        assertTrue(alias("item32", "white_planks")); // the block asks first, the block item again
        keys.add(rl("white_planks"));
        assertFalse(alias("item32", "white_planks"));
        assertEquals(rl("white_planks"), resolve(rl("item32")));
    }

    @Test
    void reverseOrderBothWays() {
        assertTrue(alias("item32", "white_planks"));
        assertFalse(alias("white_planks", "item32")); // would be a loop
        assertEquals(rl("white_planks"), resolve(rl("item32")));
    }

    @Test
    void chainOfThreeAndBackIsRefused() {
        assertTrue(alias("a", "b"));
        assertTrue(alias("b", "c"));
        assertFalse(alias("c", "a"));
        assertEquals(rl("c"), resolve(rl("a")));
    }

    @Test
    void selfAndRegisteredOldAreRefused() {
        assertFalse(alias("x", "x"));
        keys.add(rl("y"));
        assertFalse(alias("y", "z"));
    }
}
