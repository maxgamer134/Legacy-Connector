package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;

/**
 * Operands and {@code Operation}s for mods' wrappers of the crosshair's drawing calls (mixin-targets W rows): up to 1.20.1 the crosshair and the attack
 * indicator below it were cuts of {@code textures/gui/icons.png}, 1.21.1 draws a sprite each. A wrapper that draws the old cut gets the sprite, one that
 * draws another place or texture (Dynamic Crosshair's styles) gets that.
 */
public final class CrosshairHooks1201 {
    private CrosshairHooks1201() {}

    /** The sheet the sprite was cut from. */
    public static Identifier sheet(Identifier sprite) {
        return Gui1192.guiIconsLocation();
    }

    /** Where in the sheet the sprite was: the crosshair at its corner, the attack indicator's pictures at 94. */
    public static int u(Identifier sprite) {
        return switch (sprite.getPath()) {
            case "hud/crosshair_attack_indicator_full" -> 68;
            case "hud/crosshair_attack_indicator_background" -> 36;
            default -> 0;
        };
    }

    public static int v(Identifier sprite) {
        return sprite.getPath().startsWith("hud/crosshair_attack_indicator_") ? 94 : 0;
    }

    /** {@code graphics.blit(texture, x, y, u, v, width, height)} over the wrapped {@code graphics.blitSprite(sprite, x, y, width, height)}. */
    public static Operation<Void> blit(Operation<Void> original, Identifier sprite) {
        return a -> {
            Identifier texture = (Identifier) a[1];
            if (sheet(sprite).equals(texture) && sameCut(a, sprite)) return original.call(a[0], sprite, a[2], a[3], a[6], a[7]);
            ((GuiGraphicsExtractor) a[0]).blit(texture, (Integer) a[2], (Integer) a[3], (Integer) a[4], (Integer) a[5], (Integer) a[6], (Integer) a[7]);
            return null;
        };
    }

    /** {@code gui.blit(poseStack, x, y, u, v, width, height)} of the bound texture, which was the sheet unless the wrapper binds another. */
    public static Operation<Void> blitBound(Operation<Void> original, GuiGraphicsExtractor graphics, Identifier sprite) {
        RenderSystem.setShaderTexture(0, sheet(sprite));
        int sheet = RenderSystem.getShaderTexture(0);
        return a -> {
            if (RenderSystem.getShaderTexture(0) == sheet && sameCut(a, sprite)) return original.call(graphics, sprite, a[2], a[3], a[6], a[7]);
            Gui1192.blit(a[0], (PoseStack) a[1], (Integer) a[2], (Integer) a[3], (Integer) a[4], (Integer) a[5], (Integer) a[6], (Integer) a[7]);
            return null;
        };
    }

    /** {@code gui.blit(x, y, u, v, width, height)} of the bound texture: 1.15.2 and older had no pose stack. */
    public static Operation<Void> blitPlain(Operation<Void> original, GuiGraphicsExtractor graphics, Identifier sprite) {
        Operation<Void> posed = blitBound(original, graphics, sprite);
        return a -> posed.call(a[0], Gui1192.pose(graphics), a[1], a[2], a[3], a[4], a[5], a[6]);
    }

    private static boolean sameCut(Object[] a, Identifier sprite) {
        return a[4].equals(u(sprite)) && a[5].equals(v(sprite));
    }
}
