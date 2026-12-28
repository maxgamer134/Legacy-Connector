package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Operands and {@code Operation}s for mods' {@code @WrapOperation}/{@code @Redirect} of calls 1.21.1 makes on another receiver ({@code W} rows of
 * {@code mixin-targets.tsv}, loader {@code CallShape1201}). 1.19.2 drew text with {@code font.draw/drawShadow(poseStack, text, x, y, color)},
 * 1.21.1 with {@code graphics.drawString(font, text, x, y, color[, shadow])}: the mod's handler gets the old operands, and calling its
 * {@code Operation} with them draws through the 1.21.1 call it wraps.
 */
public final class CallShapes1201 {
    private CallShapes1201() {}

    /** An int operand where the old call took a float (text coordinates). */
    public static float toFloat(int value) {
        return value;
    }

    /** {@code Operation} of {@code screen.render(poseStack, mouseX, mouseY, partialTick)} over the wrapped {@code screen.render(graphics, ...)}. */
    public static Operation<Void> renderScreen(Operation<Void> original, GuiGraphicsExtractor graphics) {
        return args -> original.call(args[0], graphics, args[2], args[3], args[4]);
    }

    /** {@code Operation} of {@code font.drawShadow(poseStack, text, x, y, color)} over the wrapped {@code graphics.drawString(font, text, x, y, color)}. */
    public static Operation<Integer> drawShadow(Operation<Integer> original, GuiGraphicsExtractor graphics) {
        return args -> draw(original, graphics, args, null);
    }

    /** {@code Operation} of {@code font.draw(poseStack, text, x, y, color)} over the wrapped {@code graphics.drawString(font, text, x, y, color, false)}. */
    public static Operation<Integer> draw(Operation<Integer> original, GuiGraphicsExtractor graphics) {
        return args -> draw(original, graphics, args, Boolean.FALSE);
    }

    /**
     * Old operands {@code (font, poseStack, text, float x, float y, int color)} to the new call {@code (graphics, font, text, int x, int y, int color[, shadow])}.
     * A fractional coordinate (drawShadow took floats) is kept as a translation of the pose around the call.
     */
    private static Integer draw(Operation<Integer> original, GuiGraphicsExtractor graphics, Object[] a, Boolean shadow) {
        float x = ((Number) a[3]).floatValue();
        float y = ((Number) a[4]).floatValue();
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        boolean fraction = x != ix || y != iy;
        PoseStack pose = graphics.pose();
        if (fraction) {
            pose.pushPose();
            pose.translate(x - ix, y - iy, 0);
        }
        try {
            Object font = a[0];
            Object text = a[2];
            int color = ((Number) a[5]).intValue();
            Object r = shadow == null ? original.call(graphics, font, text, ix, iy, color) : original.call(graphics, font, text, ix, iy, color, shadow);
            return r instanceof Number n ? n.intValue() : 0;
        } finally {
            if (fraction) pose.popPose();
        }
    }
}
