package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Forge tags NeoForge 21.1 kept under {@code neoforge:}: data and keys must meet the tag its constants name, no {@code c:} tag of that name exists. */
class NeoForgeKeptTags1201Test {
    @Test
    void theKeyNamesNeoForgesTag() {
        assertEquals("neoforge:needs_netherite_tool", DataConverter1201.mapTag("forge:needs_netherite_tool"));
        assertEquals("#neoforge:needs_gold_tool", DataConverter1201.mapTag("#forge:needs_gold_tool"));
        assertEquals("neoforge:enchanting_fuels", DataConverter1201.mapTag("forge:enchanting_fuels"));
        assertEquals("c:ingots/iron", DataConverter1201.mapTag("forge:ingots/iron"));
    }

    @Test
    void theFileGoesThere() {
        assertEquals("data/neoforge/tags/block/needs_netherite_tool.json", DataConverter1201.mapPath("data/forge/tags/blocks/needs_netherite_tool.json"));
        assertEquals("data/neoforge/tags/item/enchanting_fuels.json", DataConverter1201.mapPath("data/forge/tags/items/enchanting_fuels.json"));
        assertEquals("data/c/tags/item/ingots/iron.json", DataConverter1201.mapPath("data/forge/tags/items/ingots/iron.json"));
    }
}
