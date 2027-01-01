package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A renderer that throws between setTranslation(x, y, z) and setTranslation(0, 0, 0) must not shift what is drawn after it. */
class TessellatorShift1710Test {
    @AfterEach
    void nothingStaysShifted() {
        Tessellator.mcc$get$instance().setTranslation(0, 0, 0);
    }

    private static void failing(double x, double y, double z) {
        double[] shift = Tessellator.mcc$shift();
        try {
            Tessellator.mcc$get$instance().setTranslation(x, y, z);
            throw new IllegalStateException("the renderer");
        } catch (IllegalStateException e) {
            Tessellator.mcc$takeBack(shift);
        }
    }

    @Test
    void theShiftOfAFailedRendererIsTakenBack() {
        failing(-120, 64, 300);
        assertArrayEquals(new double[] {0, 0, 0}, Tessellator.mcc$shift());
    }

    @Test
    void theShiftOfTheDrawAroundItStays() {
        Tessellator.mcc$get$instance().setTranslation(1, 2, 3);
        failing(-120, 64, 300);
        assertArrayEquals(new double[] {1, 2, 3}, Tessellator.mcc$shift());
    }
}
