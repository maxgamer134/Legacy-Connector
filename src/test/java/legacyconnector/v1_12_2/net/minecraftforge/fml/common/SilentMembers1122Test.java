package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_12_2.net.minecraftforge.server.permission.context.WorldContext;
import org.junit.jupiter.api.Test;

/** Members of 1.12.2 that did nothing or answered null here; the expected answers are the original classes' code. */
class SilentMembers1122Test {
    private static ByteArrayInputStream file(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aLanguageFileWithEscapesIsReadAsProperties() throws Exception {
        Map<String, String> into = new HashMap<>();
        assertNull(FMLCommonHandler.instance().loadLanguage(into, file("# a note\n#PARSE_ESCAPES\na.b=one\\ntwo\nc=\u00e9\n")));
        assertEquals(Map.of("a.b", "one\ntwo", "c", "\u00e9"), into);
    }

    @Test
    void anyOtherLanguageFileComesBackWhole() throws Exception {
        Map<String, String> into = new HashMap<>();
        String text = "# PARSE\na.b=one\\ntwo\n";
        assertArrayEquals(text.getBytes(StandardCharsets.UTF_8), FMLCommonHandler.instance().loadLanguage(into, file(text)).readAllBytes());
        assertEquals(Map.of(), into);
    }

    @Test
    void aPatternLayerAModMakesItselfIsUsed() throws Exception {
        BufferedImage made = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        MinecraftForgeClient.registerImageLayerSupplier(new ResourceLocation("some", "layer.png"), () -> made);
        assertSame(made, MinecraftForgeClient.getImageLayer(new ResourceLocation("some", "layer.png"), null));
    }

    @Test
    void aWorldContextNeedsItsWorld() {
        assertEquals("World can't be null in WorldContext!", assertThrows(NullPointerException.class, () -> new WorldContext(null)).getMessage());
    }
}
