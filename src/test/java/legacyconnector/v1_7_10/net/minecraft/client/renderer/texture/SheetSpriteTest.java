package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleReloadableResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSectionSerializer;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;

/** A sprite that loads itself: what Forge's own {@code load} did for it in 1.6.4 and in 1.7.10, and the sections of its .mcmeta a mod reads itself. */
class SheetSpriteTest {
    private static final ResourceLocation PLACE = new ResourceLocation("example", "textures/blocks/wire!cross.png");

    @TempDir(cleanup = CleanupMode.NEVER)
    Path dir;
    private final java.util.Map<String, ModJars> jars = new java.util.HashMap<>();

    private static SimpleReloadableResourceManager with(int width, int height, String mcmeta) {
        return new SimpleReloadableResourceManager() {
            @Override
            public IResource getResource(ResourceLocation location) throws IOException {
                if (width == 0) return super.getResource(location); // no such file
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                javax.imageio.ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", png);
                return new SimpleResource(location, new ByteArrayInputStream(png.toByteArray()),
                        mcmeta == null ? null : new ByteArrayInputStream(mcmeta.getBytes(StandardCharsets.UTF_8)), null);
            }
        };
    }

    private TextureAtlasSprite sprite(String version) throws Exception {
        if (!jars.containsKey(version)) jars.put(version, ModJars.hostedAs(dir, version));
        return jars.get(version).get(ModProbes.SheetSprite.class, TextureAtlasSprite.class).getConstructor().newInstance();
    }

    private static boolean cut(TextureAtlasSprite sprite) throws Exception {
        return sprite.getClass().getField("cut").getBoolean(sprite);
    }

    @Test
    void aMissingFileIsTheExceptionTheModWaitsFor() throws Exception {
        TextureAtlasSprite sprite = sprite("1.6.4");
        assertTrue(sprite.hasCustomLoader(null, PLACE));
        assertTrue(sprite.load(with(0, 0, null), PLACE));
        assertTrue(cut(sprite));
        assertEquals(1, sprite.getFrameCount());
        assertEquals(256, sprite.getFrameTextureData(0)[0].length);
    }

    @Test
    void aFileIsRead() throws Exception {
        TextureAtlasSprite sprite = sprite("1.6.4");
        assertTrue(sprite.load(with(32, 32, null), PLACE));
        assertFalse(cut(sprite));
        assertEquals(1, sprite.getFrameCount());
        assertEquals(32 * 32, sprite.getFrameTextureData(0)[0].length);
        TextureAtlasSprite strip = sprite("1.6.4");
        strip.load(with(16, 48, "{\"animation\": {\"frametime\": 3}}"), PLACE);
        assertEquals(3, strip.getFrameCount());
        assertEquals(3, strip.mcc$animation().getFrameTimeSingle(1));
        assertThrows(RuntimeException.class, () -> sprite("1.6.4").load(with(16, 48, null), PLACE));
    }

    @Test
    void forge1710ReadNothing() throws Exception {
        TextureAtlasSprite sprite = sprite("1.7.10");
        assertTrue(sprite.load(with(32, 32, null), PLACE));
        assertEquals(0, sprite.getFrameCount());
        assertFalse(cut(sprite));
    }

    public static final class Sheet implements IMetadataSection {
        int size;
    }

    public static final class SheetReader implements IMetadataSectionSerializer {
        @Override
        public String getSectionName() {
            return "example.sheet";
        }

        @Override
        public Object deserialize(JsonElement json, java.lang.reflect.Type type, JsonDeserializationContext context) {
            Sheet sheet = new Sheet();
            sheet.size = json.getAsJsonObject().get("size").getAsInt();
            return sheet;
        }
    }

    @Test
    void aSectionAModRegisteredIsRead() throws Exception {
        String mcmeta = "{\"example.sheet\": {\"size\": 16}}";
        assertNull(with(16, 16, mcmeta).getResource(PLACE).getMetadata("example.sheet"));
        IMetadataSerializer.mcc$GAME.registerMetadataSectionType(new SheetReader(), Sheet.class);
        try {
            assertEquals(16, assertInstanceOf(Sheet.class, with(16, 16, mcmeta).getResource(PLACE).getMetadata("example.sheet")).size);
        } finally {
            var registered = IMetadataSerializer.class.getDeclaredField("registered");
            registered.setAccessible(true);
            ((java.util.Map<?, ?>) registered.get(IMetadataSerializer.mcc$GAME)).remove("example.sheet");
        }
    }
}
