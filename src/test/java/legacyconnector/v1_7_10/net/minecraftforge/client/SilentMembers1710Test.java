package legacyconnector.v1_7_10.net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_7_10.net.minecraft.client.shader.ShaderLinkHelper;
import org.junit.jupiter.api.Test;

/** Members of 1.7.10 that did nothing or answered null here; the expected answers are the original classes' code. */
class SilentMembers1710Test {
    @Test
    void theShaderHelperIsThereOnceItWasAskedFor() throws Exception {
        var field = ShaderLinkHelper.class.getDeclaredField("staticShaderLinkHelper");
        field.setAccessible(true);
        field.set(null, null);
        assertNull(ShaderLinkHelper.getStaticShaderLinkHelper());
        ShaderLinkHelper.setNewStaticShaderLinkHelper();
        assertNotNull(ShaderLinkHelper.getStaticShaderLinkHelper());
    }

    @Test
    void commandsOfTheClientAreListedGrey() {
        assertArrayEquals(new String[] {"\u00a77/one\u00a7r", "\u00a77/two\u00a7r"}, ClientCommandHandler.mcc$shown(List.of("one", "two"), true));
        assertArrayEquals(new String[] {"\u00a77word\u00a7r"}, ClientCommandHandler.mcc$shown(List.of("word"), false));
        assertNull(ClientCommandHandler.mcc$shown(List.of(), true));
        assertNull(ClientCommandHandler.mcc$shown(null, true));
    }

    @Test
    void theColourBufferHoldsTheFourNumbers() throws Exception {
        var method = RenderHelper.class.getDeclaredMethod("setColorBuffer", float.class, float.class, float.class, float.class);
        method.setAccessible(true);
        var buffer = (java.nio.FloatBuffer) method.invoke(null, 1F, 2F, 3F, 4F);
        assertEquals(4, buffer.remaining());
        assertEquals("1.0 2.0 3.0 4.0", buffer.get(0) + " " + buffer.get(1) + " " + buffer.get(2) + " " + buffer.get(3));
    }

    @Test
    void theChatKnowsWhichLinksItOpens() throws Exception {
        var field = legacyconnector.v1_7_10.net.minecraft.client.gui.GuiChat.class.getDeclaredField("supportedProtocols");
        field.setAccessible(true);
        assertEquals(Set.of("http", "https"), field.get(null));
    }
}
