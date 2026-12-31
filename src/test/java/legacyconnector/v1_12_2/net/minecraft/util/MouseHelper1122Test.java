package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The mouse motion a 1.12.2 mod asks for: whole pixels, up is positive, nothing lost between two calls. */
class MouseHelper1122Test {
    @Test
    void countsWholePixels() {
        MouseHelper helper = new MouseHelper();
        org.kylebeep.legacyconnector.core.client.MouseMotion.HELPER_1122.forget();
        helper.mcc$moved(100.0D, 200.0D);
        assertEquals(0, helper.deltaX);
        helper.mcc$moved(110.4D, 194.4D);
        assertEquals(10, helper.deltaX);
        assertEquals(5, helper.deltaY);
        helper.mcc$moved(111.1D, 193.8D);
        assertEquals(1, helper.deltaX);
        assertEquals(1, helper.deltaY);
    }

    @Test
    void askingTakesTheMotionFromTheCamera() {
        legacyconnector.v1_7_10.net.minecraft.util.MouseHelper.mcc$polled();
        assertTrue(legacyconnector.v1_7_10.net.minecraft.util.MouseHelper.mcc$isConsumed());
    }
}
