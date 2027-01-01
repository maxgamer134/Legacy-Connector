package legacyconnector.v1_7_10.net.minecraft.client.renderer.culling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The position set is subtracted from each box, wherever the mod counts from. */
class Frustrum1710Test {
    /** Keeps the box it was asked with, which is relative to the viewer. */
    static class Asked extends ClippingHelper {
        double[] box;

        @Override
        public boolean isBoxInFrustum(double x1, double y1, double z1, double x2, double y2, double z2) {
            box = new double[] {x1, y1, z1, x2, y2, z2};
            return false;
        }
    }

    private static Frustrum over(Asked asked) throws Exception {
        var frustum = new Frustrum();
        var helper = Frustrum.class.getDeclaredField("clippingHelper");
        helper.setAccessible(true);
        helper.set(frustum, asked);
        return frustum;
    }

    @Test
    void aBoxCountedFromACornerOfTheModsOwn() throws Exception {
        // the viewer stands at 1000 70 -500, the structure's corner is at 1010 68 -505
        var inWorld = new Asked();
        var frustum = over(inWorld);
        frustum.setPosition(1000, 70, -500);
        assertFalse(frustum.isBoxInFrustum(1010, 68, -505, 1026, 84, -489));
        var fromCorner = new Asked();
        frustum = over(fromCorner);
        frustum.setPosition(1000 - 1010, 70 - 68, -500 + 505);
        assertFalse(frustum.isBoxInFrustum(0, 0, 0, 16, 16, 16));
        assertArrayEquals(new double[] {10, -2, -5, 26, 14, 11}, inWorld.box, Arrays.toString(inWorld.box));
        assertArrayEquals(inWorld.box, fromCorner.box, Arrays.toString(fromCorner.box));
    }

    @Test
    void withoutAPositionTheBoxIsTheViewers() throws Exception {
        var asked = new Asked();
        assertFalse(over(asked).isBoxInFrustum(1, 2, 3, 4, 5, 6));
        assertArrayEquals(new double[] {1, 2, 3, 4, 5, 6}, asked.box);
    }
}
