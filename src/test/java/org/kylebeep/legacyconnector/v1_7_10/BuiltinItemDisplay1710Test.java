package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

/** Display transforms of 1.7.10 items drawn through a builtin/entity model (LegacyItemRenderer). */
class BuiltinItemDisplay1710Test {
    private static double thirdPersonZ(JsonObject display) {
        return display.getAsJsonObject("thirdperson_righthand").getAsJsonArray("rotation").get(2).getAsDouble();
    }

    private static double thirdPersonScale(JsonObject display) {
        return scale(display, "thirdperson_righthand");
    }

    private static double scale(JsonObject display, String context) {
        return display.getAsJsonObject(context).getAsJsonArray("scale").get(0).getAsDouble();
    }

    @Test
    void aToolWithoutItemRendererIsHeldLikeATool() {
        // Redstone Arsenal's flux tools: icons chosen per stack, no IItemRenderer, isFull3D: held upright, as RenderPlayer did (HeldDisplay1710Test)
        JsonObject d = Assets1710.builtinDisplay(false, false, false, true, false);
        assertEquals(-155, thirdPersonZ(d), 1e-6);
        assertEquals(0.9375, thirdPersonScale(d), 1e-6);
        assertEquals(-25, d.getAsJsonObject("firstperson_lefthand").getAsJsonArray("rotation").get(2).getAsDouble(), 1e-6);
    }

    @Test
    void itemRenderersKeepTheGeneratedTransforms() {
        // an item renderer poses EQUIPPED itself (ThirdPersonPose)
        assertEquals(0.55, thirdPersonScale(Assets1710.builtinDisplay(false, true, true, true, false)), 1e-6);
        // one for the first person alone leaves the third person to the icon, and the other way round
        assertEquals(0.9375, thirdPersonScale(Assets1710.builtinDisplay(false, true, false, true, false)), 1e-6);
        assertEquals(0.6, scale(Assets1710.builtinDisplay(false, false, true, true, false), "firstperson_righthand"), 1e-6);
        assertEquals(0.68, scale(Assets1710.builtinDisplay(false, true, false, true, false), "firstperson_righthand"), 1e-6);
        assertEquals(0.5625, thirdPersonScale(Assets1710.builtinDisplay(false, false, false, false, false)), 1e-6);
        // a block drawn by its rendering handler stays a cube
        assertEquals(0.375, thirdPersonScale(Assets1710.builtinDisplay(true, false, false, true, false)), 1e-6);
    }

    @Test
    void eachCallIsACopy() {
        Assets1710.builtinDisplay(false, false, false, true, false).remove("gui");
        assertEquals(true, Assets1710.builtinDisplay(false, false, false, true, false).has("gui"));
    }

    @Test
    void everyVanillaBlockShapeIsDrawnAsTheBlock() {
        // pistons (16) included: their icons turn with the damage's facing bits, which made the item look like one with an icon per stack
        for (int type : new int[] {0, 10, 11, 13, 16, 21, 22, 26, 27, 31, 32, 34, 35, 39}) assertEquals(true, Assets1710.staticBlockShape(type), "type " + type);
        for (int type : new int[] {-1, 1, 2, 6, 17, 18, 66}) assertEquals(false, Assets1710.staticBlockShape(type), "type " + type);
    }

    @Test
    void aPistonItemFacesUpWhateverItsDamage() {
        assertEquals(1, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$itemMeta(16, 0));
        assertEquals(1, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$itemMeta(16, 5));
        assertEquals(5, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$itemMeta(0, 5));
    }
}
