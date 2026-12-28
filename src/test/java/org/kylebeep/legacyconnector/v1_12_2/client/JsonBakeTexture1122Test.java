package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The texture names a json model asks a mod's texture getter for: 1.12's folders, except for the layer's own textures. */
class JsonBakeTexture1122Test {
    private static String asked(String modern) {
        return JsonBake1122.legacyTexture(Identifier.parse(modern)).toString();
    }

    @Test
    void vanillaAndModTexturesAreAskedByTheir112Folder() {
        assertEquals("minecraft:blocks/lava_still", asked("minecraft:block/lava_still"));
        assertEquals("minecraft:items/apple", asked("minecraft:item/apple"));
        assertEquals("mod:blocks/fluid/cracked", asked("mod:blocks/fluid/cracked"));
    }

    @Test
    void theLayersOwnBlueWaterKeepsItsName() {
        assertEquals("legacyconnector:block/water_still_legacy", asked("legacyconnector:block/water_still_legacy"));
        assertEquals("legacyconnector:block/water_still_legacy", Sprites1122.modernName(asked("legacyconnector:block/water_still_legacy")).toString());
    }
}
