package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The name of the parrot on a shoulder is plain text for an old mod and a text component for the game. */
class SavedName1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static CompoundTag named(String name) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:parrot");
        tag.putString("CustomName", name);
        return tag;
    }

    @Test
    void bothWays() {
        var saved = named(Component.Serializer.toJson(Component.literal("Polly"), RegistryAccess.EMPTY));
        assertEquals("\"Polly\"", saved.getString("CustomName"));
        var old = SavedName1122.toLegacy(saved, RegistryAccess.EMPTY);
        assertEquals("Polly", old.getString("CustomName"));
        assertEquals("minecraft:parrot", old.getString("id"));
        assertEquals("\"Polly\"", saved.getString("CustomName"), "the player's own tag is left alone");
        assertEquals(saved, SavedName1122.toModern(old));
        assertEquals("{a}", Component.Serializer.fromJson(SavedName1122.toModern(named("{a}")).getString("CustomName"), RegistryAccess.EMPTY).getString());
        assertFalse(SavedName1122.toModern(named("")).contains("CustomName"));
        assertTrue(SavedName1122.toLegacy(new CompoundTag(), RegistryAccess.EMPTY).isEmpty());
    }
}
