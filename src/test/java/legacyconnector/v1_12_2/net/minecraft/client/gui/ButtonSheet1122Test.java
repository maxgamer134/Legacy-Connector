package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.GuiButtonExt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyWidgets;
import org.kylebeep.legacyconnector.v1_7_10.client.NoPicture;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's buttons leave their sheet bound: a mod's slider draws its handle from it in {@code mouseDragged}. */
class ButtonSheet1122Test {
    private static final net.minecraft.resources.ResourceLocation OTHER = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/gui/icons.png");
    private static final List<String> CALLS = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void anotherPictureIsBound() {
        CALLS.clear();
        RenderContext.bindTexture(OTHER);
    }

    /** Draws its face through a method of its own, as a mod that restyles its buttons. */
    static class Restyled extends GuiButton {
        Restyled(int width, int height) {
            super(1, 10, 20, width, height, "");
        }

        @Override
        public void drawTexturedModalRect(int x, int y, int u, int v, int width, int height) {
            CALLS.add(x + " " + y + " " + u + " " + v + " " + width + " " + height);
        }

        @Override
        public void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            CALLS.add(RenderContext.texture().toString());
        }

        @Override
        public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {}
    }

    /** Draws only its handle itself. */
    static class Slider extends GuiButton {
        Slider() {
            super(1, 10, 20, 150, 20, "");
        }

        @Override
        public void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            CALLS.add(RenderContext.texture().toString());
        }

        @Override
        public void drawCenteredString(FontRenderer font, String text, int x, int y, int color) {}
    }

    static class ForgeSlider extends GuiButtonExt {
        ForgeSlider() {
            super(1, 10, 20, 150, 20, "");
        }

        @Override
        public void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
            CALLS.add(RenderContext.texture().toString());
            throw new Drawn();
        }
    }

    /** Ends the drawing before the label, which needs a font. */
    static class Drawn extends RuntimeException {}

    @Test
    void theTwoHalvesAreDrawnThroughTheButtonsOwnMethod() throws Exception {
        NoPicture.during(() -> new Restyled(100, 20).drawButton(Minecraft.getMinecraft(), 0, 0, 0F));
        assertEquals(List.of("10 20 0 66 50 20", "60 20 150 66 50 20", LegacyWidgets.LOCATION.toString()), CALLS);
        CALLS.clear();
        NoPicture.during(() -> new Restyled(300, 14).drawButton(Minecraft.getMinecraft(), 11, 21, 0F));
        assertEquals(List.of("10 20 0 86 150 14", "160 20 50 86 150 14", LegacyWidgets.LOCATION.toString()), CALLS, "of any size, under the mouse");
    }

    @Test
    void aHandleIsDrawnFromTheButtonsSheet() {
        new Slider().drawButton(Minecraft.getMinecraft(), 0, 0, 0F);
        assertEquals(List.of(LegacyWidgets.LOCATION.toString()), CALLS);
    }

    @Test
    void aHandleOfForgesButtonToo() {
        org.junit.jupiter.api.Assertions.assertThrows(Drawn.class, () -> new ForgeSlider().drawButton(Minecraft.getMinecraft(), 0, 0, 0F));
        assertEquals(List.of(LegacyWidgets.LOCATION.toString()), CALLS);
    }
}
