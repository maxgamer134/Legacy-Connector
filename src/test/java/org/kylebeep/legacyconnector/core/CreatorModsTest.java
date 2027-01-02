package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CreatorModsTest {
    private final Set<String> legacy = Set.of("examplemod");

    @Test
    void aCategoryIsFiledUnderItsMod() {
        var mods = java.util.Map.of("examplemod", "Example Mod's Tools", "minecraft", "Minecraft");
        assertEquals("examplemod", CreatorMods.ofCategory("Example Mod's Tools", "page", mods));
        assertEquals("examplemod", CreatorMods.ofCategory("ExampleMod", "page", mods));
        assertEquals("examplemod", CreatorMods.ofCategory("", "examplemod.melting", mods));
        assertEquals("examplemod", CreatorMods.ofCategory(null, "examplemod:melting", mods));
        assertEquals("minecraft", CreatorMods.ofCategory("Minecraft", "minecraft.crafting", mods));
        assertEquals(null, CreatorMods.ofCategory("", "melting", mods));
    }

    @Test
    void aModIdWrittenWithCapitalsIsFound() {
        assertEquals("examplemod", CreatorMods.modern("ExampleMod", id -> id.toLowerCase(Locale.ROOT), legacy::contains));
        // not a legacy mod: the answer stays as it was said
        assertEquals("Some Name", CreatorMods.modern("Some Name", id -> id.toLowerCase(Locale.ROOT), legacy::contains));
    }
}
