package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** 1.19 system messages chose chat or the action bar by chat type; 1.21.1 by the overlay flag. */
class ChatTypeOverlay1192Test {
    private static ResourceKey<?> type(String path) {
        return ResourceKey.create(Registries.CHAT_TYPE, Identifier.withDefaultNamespace(path));
    }

    @Test
    void gameInfoIsTheActionBar() {
        assertTrue(LinkGaps1192.overlay(type("game_info")));
    }

    @Test
    void everyOtherTypeIsChat() {
        assertFalse(LinkGaps1192.overlay(type("system")));
        assertFalse(LinkGaps1192.overlay(type("chat")));
        assertFalse(LinkGaps1192.overlay(ResourceKey.create(Registries.CHAT_TYPE, Identifier.fromNamespaceAndPath("somemod", "game_info"))));
        assertFalse(LinkGaps1192.overlay(null));
    }

    /** 1.19.2 packed a tropical fish's look in one int: shape in the low byte, pattern in the next (the colours above). */
    @Test
    void tropicalFishVariantBytes() {
        int variant = 0x0E_03_01_01 & 0xFFFFFFFF;
        org.junit.jupiter.api.Assertions.assertEquals(1, LinkGaps1192.getBaseVariant(variant));
        org.junit.jupiter.api.Assertions.assertEquals(1, LinkGaps1192.getPatternVariant(variant));
        org.junit.jupiter.api.Assertions.assertEquals(0, LinkGaps1192.getBaseVariant(0x0500));
        org.junit.jupiter.api.Assertions.assertEquals(5, LinkGaps1192.getPatternVariant(0x0500));
    }
}
