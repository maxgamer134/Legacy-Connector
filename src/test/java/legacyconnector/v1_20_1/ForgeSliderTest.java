package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_20_1.net.minecraftforge.client.gui.widget.ForgeSlider;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

/** 1.20.1's slider held every click, drag and arrow key to its steps. */
class ForgeSliderTest {
    private static final class Slider extends ForgeSlider {
        int changes;

        Slider(double min, double max, double value, double step, int precision) {
            super(0, 0, 108, 20, Component.empty(), Component.empty(), min, max, value, step, precision, true);
        }

        @Override
        public void applyValue() {
            changes++;
        }

        void drag(double x) {
            onDrag(x, 10, 0, 0);
        }
    }

    @Test
    void theMouseLandsOnASteps() {
        Slider s = new Slider(0, 10, 0, 2, 0);
        s.onClick(4 + 53, 10);
        assertEquals(6.0, s.getValue());
        s.drag(4 + 32);
        assertEquals(4.0, s.getValue());
        assertEquals("4", s.getMessage().getString());
    }

    @Test
    void anArrowKeyGoesOneStepAndIsNotUsedUp() {
        Slider s = new Slider(0, 20, 8, 4, 0);
        assertFalse(s.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0));
        assertEquals(12.0, s.getValue());
        s.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        s.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        assertEquals(4.0, s.getValue());
        // Forge 1.20.1's setValue, which a stepped key press goes through, only wrote the text anew: no applyValue
        assertEquals(0, s.changes);
        s.onClick(4 + 100, 10);
        assertEquals(1, s.changes);
    }

    @Test
    void theTextHasTheStepsDecimals() {
        assertEquals("1.5", new Slider(0, 3, 1.5, 0.5, 0).getValueString());
        assertEquals("1.25", new Slider(0, 3, 1.25, 0, 2).getValueString().replace(',', '.'));
    }
}
