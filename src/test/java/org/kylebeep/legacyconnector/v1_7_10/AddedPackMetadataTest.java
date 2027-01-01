package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.pack.OldJsonFiles;

/** Files of packs a mod serves itself, read by the game's own readers of today. */
class AddedPackMetadataTest {
    /** An animation as 1.7.10 read it: a comma after the last frame, a comment, names without quotes, and a size in frames. */
    private static final String ANIMATION = """
            {
              // the suit's glow
              animation: {
                "frametime": 2, "width": 1, "height": 3,
                "frames": [ 0, {"index": 1, "time": 7}, 2, ]
              }
            }
            """;

    private static IResourcePack pack(Map<String, String> files) {
        return (IResourcePack) Proxy.newProxyInstance(IResourcePack.class.getClassLoader(), new Class<?>[] {IResourcePack.class}, (self, method, args) -> {
            if (args == null || args.length == 0 || !(args[0] instanceof legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation id)) return null;
            String text = files.get(id.getResourcePath());
            if (method.getReturnType() == boolean.class) return text != null;
            return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        });
    }

    private static IoSupplier<InputStream> served(String path, String text) {
        return LegacyModPacks.serve(pack(Map.of(path, text)), new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("heroes", path),
                ResourceLocation.fromNamespaceAndPath("heroes", path));
    }

    private static String text(IoSupplier<InputStream> file) throws Exception {
        try (InputStream in = file.get()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test void theGameRefusesTheFileAsItIs() {
        assertThrows(com.google.gson.JsonParseException.class,
                () -> ResourceMetadata.fromJsonStream(new ByteArrayInputStream(ANIMATION.getBytes(StandardCharsets.UTF_8))));
    }

    @Test void theGameReadsTheFileAPackServes() throws Exception {
        try (InputStream in = served("textures/items/suit.png.mcmeta", ANIMATION).get()) {
            AnimationMetadataSection animation = ResourceMetadata.fromJsonStream(in).getSection(AnimationMetadataSection.SERIALIZER).orElseThrow();
            assertEquals(2, animation.getDefaultFrameTime());
            StringBuilder frames = new StringBuilder();
            animation.forEachFrame((index, time) -> frames.append(index).append('/').append(time).append(' '));
            assertEquals("0/2 1/7 2/2 ", frames.toString());
            assertEquals(16, animation.calculateFrameSize(16, 48).width(), "a frame is as wide as the picture, whatever the file says");
            assertEquals(16, animation.calculateFrameSize(16, 48).height());
        }
    }

    @Test void shadersAndBlockstatesWereReadLenientlyToo() throws Exception {
        assertEquals("{\"vertex\":\"a\"}", text(served("shaders/program/a.json", "{/* one */ vertex: 'a'}")));
        assertEquals("{\"variants\":{\"normal\":{\"model\":\"m\"}}}", text(OldJsonFiles.of("blockstates/a.json", bytes("{variants: {normal: {model: 'm'}}}"))));
    }

    @Test void otherFilesStayAsTheyAre() throws Exception {
        for (String path : new String[] {"models/item/a.json", "textures/items/a.png", "recipes/a.json"}) assertEquals("{a: 1}", text(served(path, "{a: 1}")), path);
    }

    @Test void aFileTheOldGameRefusedIsGivenOnUnchanged() throws Exception {
        assertEquals("{\"animation\": [}", text(served("textures/items/a.png.mcmeta", "{\"animation\": [}")));
        // JsonParser.parse(Reader) of Gson 2.2.4 and 2.8.0 is strict again once the value is read, and looks for the end of the file
        assertEquals("{vertex: 'a'} // one", text(served("shaders/program/a.json", "{vertex: 'a'} // one")));
    }

    private static IoSupplier<InputStream> bytes(String text) {
        return () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
