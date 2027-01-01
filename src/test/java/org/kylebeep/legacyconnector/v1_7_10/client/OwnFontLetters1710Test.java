package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** Letters of a font's own sheet wait in the screen's buffers; the colour that is set when they are drawn has to be the one of their text. */
class OwnFontLetters1710Test {
    private static final class Screen extends GuiGraphics {
        int drawn;

        private Screen() {
            super(null, null);
        }

        @Override
        public void flush() {
            drawn++;
        }
    }

    private Object thread;

    private static java.lang.reflect.Field renderThread() throws Exception {
        var f = RenderSystem.class.getDeclaredField("renderThread");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void here() throws Exception {
        thread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
    }

    @AfterEach
    void back() throws Exception {
        RenderContext.mcc$glyphsWait(null);
        renderThread().set(null, thread);
    }

    @Test
    void drawnBeforeTheColourChanges() throws Exception {
        var screen = Allocated.of(Screen.class);
        RenderContext.beginCapture();
        try {
            RenderContext.mcc$glyphsWait(screen);
            assertEquals(0, screen.drawn);
            RenderContext.color(1, 1, 1, 1);
            assertEquals(1, screen.drawn);
            RenderContext.color(1, 0, 0, 1);
            assertEquals(1, screen.drawn, "nothing waits any more");
            RenderContext.mcc$glyphsWait(screen);
            RenderContext.mcc$glyphsDone();
            assertEquals(2, screen.drawn, "the end of the text");
        } finally {
            RenderContext.endCapture();
        }
    }
}
