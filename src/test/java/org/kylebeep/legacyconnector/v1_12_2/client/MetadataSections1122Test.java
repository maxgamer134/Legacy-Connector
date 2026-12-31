package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod registers its own sections of .mcmeta files with {@code Minecraft.metadataSerializer}: 1.12.2's resource manager read the files with that very one. */
class MetadataSections1122Test {
    @Test
    void theResourceManagerReadsWithTheGamesSerializer() {
        GameForTests.boot();
        var game = Minecraft.getMinecraft();
        assertSame(game.metadataSerializer, assertInstanceOf(SimpleReloadableResourceManager.class, game.getResourceManager()).rmMetadataSerializer);
    }
}
