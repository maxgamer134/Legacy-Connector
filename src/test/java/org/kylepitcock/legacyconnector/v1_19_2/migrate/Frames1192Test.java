package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Stack frames of GuiGraphics answer the name 1.19.2 code compares them with (GuiComponent, LegacyGuiComponent after stage C); others keep theirs. */
class Frames1192Test {
    @Test
    void guiGraphicsFramesReadAsTheGuiHelper() {
        assertEquals(LegacyGuiComponent.class.getName(), Frames1192.legacyName("net.minecraft.client.gui.GuiGraphics"));
        assertEquals("net.minecraft.client.gui.Gui", Frames1192.legacyName("net.minecraft.client.gui.Gui"));
        assertEquals(getClass().getName(), Frames1192.className(new StackTraceElement(getClass().getName(), "m", null, 1)));
        String self = StackWalker.getInstance().walk(s -> s.findFirst().map(Frames1192::className).orElse(null));
        assertEquals(getClass().getName(), self);
    }

    @Test
    void stageCRowsPointAtExistingHelpers() throws Exception {
        String rows;
        try (InputStream in = Frames1192.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.19.2/mc-calls.tsv")) {
            rows = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        if (rows.isEmpty()) return; // the loader's tables are not on this test classpath
        assertTrue(rows.contains("java/lang/StackWalker$StackFrame\tgetClassName\t()Ljava/lang/String;\torg/kylepitcock/legacyconnector/v1_19_2/migrate/Frames1192\tclassName"));
        Frames1192.class.getMethod("className", StackWalker.StackFrame.class);
        Frames1192.class.getMethod("className", StackTraceElement.class);
    }

    @Test
    void minecraftMethodNamesReadAsTheSrgIdTheModNames() throws Exception {
        // renderHotbar had two 1.19.2 ids (Gui's and another class's); a mod's caller list names Gui's
        Frames1192.useTable(new java.io.StringReader("m_93009_\trenderHotbar\nm_193837_\trenderHotbar\nm_93030_\trender\nf_1_\tx\n"));
        String gui = "net.minecraft.client.gui.Gui";
        assertEquals("m_93009_", Frames1192.srgName(gui, "renderHotbar", "Gui:m_93009_ Screen:m_7856_"));
        // the mod names the id without a class: still one of the two
        assertEquals("m_93009_", Frames1192.srgName(gui, "renderHotbar", "m_93009_"));
        // both named, neither with this class: the constants cannot settle it, the name stays (a counted loss)
        assertEquals("renderHotbar", Frames1192.srgName(gui, "renderHotbar", "m_93009_ m_193837_"));
        assertEquals("renderHotbar", Frames1192.srgName(gui, "renderHotbar", ""));
        // a name with one id needs nothing from the mod
        assertEquals("m_93030_", Frames1192.srgName(gui, "render", ""));
        // a mod class, and a method 1.19.2 did not have, keep their names
        assertEquals("renderHotbar", Frames1192.srgName("com.example.Hud", "renderHotbar", "Gui:m_93009_"));
        assertEquals("renderItemHotbar", Frames1192.srgName(gui, "renderItemHotbar", "Gui:m_93009_"));
        assertEquals("m_93009_", Frames1192.methodName(new StackTraceElement(gui, "renderHotbar", null, 1), "Gui:m_93009_"));
    }
}
