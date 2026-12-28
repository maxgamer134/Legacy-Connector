package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

/** 1.16's {@code TextureManager.getTexture(id)}: a lookup that answers null for an unregistered id and registers nothing. */
class TextureLookup1165Test {
    @Test
    void anUnregisteredIdAnswersNullAndStaysUnregistered() throws Exception {
        TextureManager manager = new TextureManager(ResourceManager.Empty.INSTANCE);
        Identifier key = Identifier.fromNamespaceAndPath("example", "example_textures_misc_black.png");
        assertNull(ClientCalls1165.getTexture(manager, key));
        java.lang.reflect.Field byPath = TextureManager.class.getDeclaredField("byPath");
        byPath.setAccessible(true);
        assertFalse(((java.util.Map<?, ?>) byPath.get(manager)).containsKey(key), "the lookup registered a texture");
    }

    @Test
    void theRowRoutesTheLegacyLookupThroughTheHelper() throws Exception {
        assertTrue(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.16.5/mc-calls.tsv")).stream()
                .anyMatch(l -> l.startsWith("net/minecraft/client/renderer/texture/TextureManager\tgetTexture\t(Lnet/minecraft/resources/ResourceLocation;)")
                        && l.contains("ClientCalls1165\tgetTexture")));
    }
}
