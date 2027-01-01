package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.Test;

/** An item's render pass whose icon is the bare corner of the texture sheet draws nothing, instead of the missing texture. */
class EmptyItemLayer1710Test {
    private record Part(int size, float from, float to) implements IIcon {
        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public float getMinU() {
            return from;
        }

        @Override
        public float getMaxU() {
            return to;
        }

        @Override
        public float getInterpolatedU(double u) {
            return to;
        }

        @Override
        public float getMinV() {
            return from;
        }

        @Override
        public float getMaxV() {
            return to;
        }

        @Override
        public float getInterpolatedV(double v) {
            return to;
        }

        @Override
        public String getIconName() {
            return "nothing";
        }
    }

    @Test
    void onlyTheCornerPixelCountsAsNothing() {
        assertTrue(Assets1710.sheetCorner(new Part(1, 0.999F, 1)));
        assertFalse(Assets1710.sheetCorner(new Part(16, 0, 1)));
        assertFalse(Assets1710.sheetCorner(new Part(1, 0, 1)));
        assertFalse(Assets1710.sheetCorner(null));
    }

    @Test
    void emptyLayersAreLeftOutBehindTheLastVisibleOne() {
        JsonObject tex = new JsonObject();
        tex.addProperty("layer0", "a:item/base");
        tex.addProperty("layer1", Assets1710.EMPTY_LAYER);
        Assets1710.dropEmptyLayers(tex, 2);
        assertEquals("{\"layer0\":\"a:item/base\"}", tex.toString());

        tex.addProperty("layer1", Assets1710.EMPTY_LAYER);
        tex.addProperty("layer2", "a:item/top");
        Assets1710.dropEmptyLayers(tex, 3);
        assertEquals(3, tex.size());
    }
}
