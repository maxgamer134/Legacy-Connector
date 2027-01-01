package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The name of an entity in a tag a mod has: its colour stays while the mod leaves the name alone, and goes when the mod writes the name without it. */
class SavedNameTest {
    private static final Component RED = Component.literal("Red").withStyle(ChatFormatting.RED);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static CompoundTag saved() {
        var tag = new CompoundTag();
        tag.putString("CustomName", Component.Serializer.toJson(RED, RegistryAccess.EMPTY));
        return tag;
    }

    private static Component present(CompoundTag tag) {
        var out = SavedName.present(tag, RegistryAccess.EMPTY);
        assertEquals(java.util.Set.of("CustomName"), out.getAllKeys());
        return Component.Serializer.fromJson(out.getString("CustomName"), RegistryAccess.EMPTY);
    }

    @Test
    void aNameWrittenWithoutItsColourHasNone() {
        var tag = saved();
        SavedName.old(tag, RegistryAccess.EMPTY);
        assertEquals("\u00a7cRed", tag.getString("CustomName"));
        assertEquals(RED, present(tag), "left alone");
        tag.putString("CustomName", "Red");
        assertEquals(Component.literal("Red"), present(tag));
        assertEquals(Component.literal("Red"), SavedName.name(tag, RegistryAccess.EMPTY));
        assertFalse(SavedName.same(tag, RED, "Red"));
    }

    /** What an earlier build wrote: the name without its colour was the one the mod had got. */
    @Test
    void aTagOfAnEarlierBuildKeepsItsColour() {
        var tag = saved();
        tag.putString("LegacyConnectorName", tag.getString("CustomName"));
        tag.putString("CustomName", "Red");
        assertTrue(SavedName.isOld(tag));
        assertEquals(RED, present(tag));
        tag.putString("CustomName", "Blue");
        assertEquals(Component.literal("Blue"), present(tag));
        SavedName.forget(tag);
        assertTrue(tag.isEmpty());
    }

    @Test
    void anotherSaveIntoATagOfAnEarlierBuildIsOfThisOne() {
        var tag = saved();
        tag.putString("LegacyConnectorName", tag.getString("CustomName"));
        SavedName.forget(tag);
        tag.merge(saved());
        SavedName.old(tag, RegistryAccess.EMPTY);
        tag.putString("CustomName", "Red");
        assertEquals(Component.literal("Red"), present(tag));
    }
}
