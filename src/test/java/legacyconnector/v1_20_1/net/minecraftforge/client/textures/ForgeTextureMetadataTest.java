package legacyconnector.v1_20_1.net.minecraftforge.client.textures;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import legacyconnector.v1_20_1.net.minecraftforge.client.event.RegisterTextureAtlasSpriteLoadersEvent;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's sprite loader registry and the {@code forge} section of a texture's metadata that names a loader. */
class ForgeTextureMetadataTest {
    private static final ITextureAtlasSpriteLoader LOADER = (name, resource, frameSize, image, animation, forge) -> null;

    @Test
    void aRegisteredLoaderIsFoundByTheMetadataSection() {
        new RegisterTextureAtlasSpriteLoadersEvent("lcmetatest").register("court_floor", LOADER);
        ForgeTextureMetadata meta = ForgeTextureMetadata.SERIALIZER.fromJson(JsonParser.parseString("{\"loader\":\"lcmetatest:court_floor\"}").getAsJsonObject());
        assertSame(LOADER, meta.getLoader());
        assertThrows(IllegalStateException.class, () -> new RegisterTextureAtlasSpriteLoadersEvent("lcmetatest").register("court_floor", LOADER));
    }

    @Test
    void anUnknownLoaderLeavesAPlainSprite() {
        assertNull(ForgeTextureMetadata.SERIALIZER.fromJson(JsonParser.parseString("{\"loader\":\"lcmetatest:nobody\"}").getAsJsonObject()).getLoader());
        assertNull(ForgeTextureMetadata.SERIALIZER.fromJson(JsonParser.parseString("{}").getAsJsonObject()).getLoader());
    }
}
