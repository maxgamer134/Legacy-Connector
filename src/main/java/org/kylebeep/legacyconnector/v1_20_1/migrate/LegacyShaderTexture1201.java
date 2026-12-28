package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.Identifier;

/**
 * Up to 1.20.1 a screen bound its texture ({@code RenderSystem.setShaderTexture(0, texture)}) and then drew with it, so a mod's injector right after
 * that call could bind another one (a book's page in another look) and the screen drew that. 1.21.1 hands the texture to each draw call
 * ({@code GuiGraphics.blit(texture, ...)}, {@code blitSprite(sprite, ...)}), which binds it again. Legacy code's {@code setShaderTexture} calls come
 * here ({@code mc-calls.tsv}): they still bind, and are remembered, so the layer's mixins at the draw a legacy injector moved to (an {@code S} row)
 * draw the texture legacy code bound since that draw's method began ({@link #mark()}, {@link #since(int)}). Render thread only.
 */
public final class LegacyShaderTexture1201 {
    private LegacyShaderTexture1201() {}

    private static int stamp;
    private static Identifier last;

    /** {@code RenderSystem.setShaderTexture(unit, texture)} from legacy code: binds it and remembers unit 0's. */
    public static void setShaderTexture(int unit, Identifier texture) {
        RenderSystem.setShaderTexture(unit, texture);
        if (unit == 0 && texture != null) {
            last = texture;
            stamp++;
        }
    }

    /** A mark taken when a draw method begins. */
    public static int mark() {
        return stamp;
    }

    /** The texture legacy code bound to unit 0 since {@code mark}, or null when it bound none. */
    public static Identifier since(int mark) {
        return stamp != mark ? last : null;
    }
}
