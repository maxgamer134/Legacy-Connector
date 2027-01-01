package org.kylebeep.legacyconnector.v1_7_10;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Where 1.7.10 held an item in the first and the third person and on the head, as display transforms of the item's model: {@code ItemRenderer}'s and
 * {@code RenderPlayer}'s matrices with what 1.21.1's hand does before the model taken off. {@code item/generated}, {@code item/handheld} and
 * {@code block/block} hold today's places instead, which are up to a third of a block away and show another side of a cube.
 */
public final class HeldDisplay1710 {
    private HeldDisplay1710() {}

    /**
     * A flat icon. {@code full3d}: {@code Item.isFull3D}, held as a tool in the third person (the first person never asked). {@code turned}:
     * {@code Item.shouldRotateAroundWhenRendering}, half a turn: always in the first person, in the third only with {@code full3d}.
     */
    static void icon(JsonObject display, boolean first, boolean third, boolean full3d, boolean turned) {
        if (first) {
            if (turned) hands(display, "firstperson", 180, 85, -155, 0.1218, 3.6615, -2.0499, 0.6);
            else hands(display, "firstperson", 0, -85, 25, -0.1218, 3.6615, 2.0499, 0.6);
        }
        if (third) {
            if (!full3d) hands(display, "thirdperson", 15.4992, -11.3468, 14.9551, -1.6296, 2.7332, 1.5492, 0.5625);
            else if (turned) hands(display, "thirdperson", 10, 85, 25, -0.1903, 3.1904, 1.8391, 0.9375);
            else hands(display, "thirdperson", 170, -85, -155, 0.1903, 3.1904, 2.1609, 0.9375);
        }
    }

    /** Whether the model of a block's item stands a quarter turn away from how {@code renderBlockAsItem} drew the render type; 1.2.5 turned no cube. */
    static boolean turned(int type, boolean for125) {
        return org.kylebeep.legacyconnector.v1_7_10.client.ItemBlockShapes.cube(type) ? !for125 : type == 10 || type == 21 || type == 32;
    }

    /** The turn about y that brings the model of a block's item to where {@code renderBlockAsItem} drew the block, in the space of who calls it. */
    public static float turn(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        int type = block.getRenderType();
        if (!turned(type, legacyconnector.v1_6_4.net.minecraft.util.Ids.madeFor125(block))) return 0.0F;
        // the game's own furnace or dispenser faces north as an item today, it was south
        if (!org.kylebeep.legacyconnector.v1_7_10.client.ItemBlockShapes.cube(type) || !block.getClass().getName().startsWith("legacyconnector.")) return 90.0F;
        var state = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(block).defaultBlockState();
        return state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)
                || state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING) ? 270.0F : 90.0F;
    }

    /**
     * A block, held at its middle. {@code turned}: {@code renderBlockAsItem} turned the render types it drew as one cube by 90 degrees; a
     * mod's block renderer got the hand as it was and made that turn itself.
     */
    static void block(JsonObject display, boolean turned) {
        block(display, true, true, turned);
    }

    static void block(JsonObject display, boolean first, boolean third, boolean turned) {
        hands(display, first, third, turned);
        display.add("head", transform(0, turned ? 180 : 90, 0, 0, 0, 0, 1));
    }

    /** The hands of {@link #block} alone. */
    static void hands(JsonObject display, boolean turned) {
        hands(display, true, true, turned);
    }

    private static void hands(JsonObject display, boolean first, boolean third, boolean turned) {
        // the left hand's numbers are the right one's: the game mirrors them, and a cube shows the same sides then (an icon has to be turned round instead)
        if (first) both(display, "firstperson", transform(0, turned ? 135 : 45, 0, 0, 0, 0, 0.4));
        if (third) both(display, "thirdperson", transform(70, turned ? 45 : -45, 0, 0, 2, 0, 0.375));
    }

    /** A block that is a flat icon, worn on the head: the icon as a hand would hold it, but at the head's own joint. Any other item was not shown there. */
    static void headIcon(JsonObject display) {
        display.add("head", transform(180, 50, 25, 6.1424, -21.0464, 5.4528, 2.4));
    }

    private static void both(JsonObject display, String person, JsonObject transform) {
        display.add(person + "_righthand", transform);
        display.add(person + "_lefthand", transform.deepCopy());
    }

    /** An icon's transform in the right hand, and its mirror image for the left one (the game negates a left transform's x shift, y and z turns itself). */
    private static void hands(JsonObject display, String person, double rx, double ry, double rz, double x, double y, double z, double scale) {
        display.add(person + "_righthand", transform(rx, ry, rz, x, y, z, scale));
        display.add(person + "_lefthand", transform(rx, ry > 0 ? ry - 180 : ry + 180, -rz, x, y, z, scale));
    }

    private static JsonObject transform(double rx, double ry, double rz, double x, double y, double z, double scale) {
        JsonObject o = new JsonObject();
        o.add("rotation", array(rx, ry, rz));
        o.add("translation", array(x, y, z));
        o.add("scale", array(scale, scale, scale));
        return o;
    }

    private static JsonArray array(double... values) {
        JsonArray a = new JsonArray();
        for (double v : values) a.add(v);
        return a;
    }
}
