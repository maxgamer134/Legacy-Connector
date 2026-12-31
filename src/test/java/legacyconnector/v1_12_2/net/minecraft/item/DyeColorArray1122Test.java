package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class DyeColorArray1122Test {
    /** {@code getColorComponentValues} returns the field: one array per colour. */
    @Test
    void oneArrayPerColour() {
        float[] red = EnumDyeColor.RED.getColorComponentValues();
        assertSame(red, EnumDyeColor.RED.getColorComponentValues());
        assertArrayEquals(new float[] {176 / 255.0F, 46 / 255.0F, 38 / 255.0F}, red);
    }
}
