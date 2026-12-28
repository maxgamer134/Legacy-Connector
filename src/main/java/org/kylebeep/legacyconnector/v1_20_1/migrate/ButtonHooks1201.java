package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Operands and the {@code Operation} for mods' wrappers of a button's background (mixin-targets W row): up to 1.20.1 a cut of the widgets sheet, now a sprite. */
public final class ButtonHooks1201 {
    private ButtonHooks1201() {}

    /** The widgets sheet for a button's sprite; a slider, which draws through the same call, had a sheet of its own and answers its sprite. */
    public static Identifier sheet(Identifier sprite) {
        return sprite.getPath().startsWith("widget/button") ? Round12ClientCompat.widgetsLocation() : sprite;
    }


    public static int cornerWidth() { return 20; }
    public static int cornerHeight() { return 4; }
    public static int regionWidth() { return 200; }
    public static int regionHeight() { return 20; }
    public static int u() { return 0; }

    /** 1.20.1's {@code getTextureY()}: disabled, normal, highlighted, 20 pixels each from 46. */
    public static int v(Identifier sprite) { return row(sprite.getPath()); }

    static int row(String path) {
        return path.endsWith("_disabled") ? 46 : path.endsWith("_highlighted") ? 86 : 66;
    }

    /** {@code graphics.blitNineSliced(sheet, x, y, w, h, cornerW, cornerH, regionW, regionH, u, v)} over the wrapped {@code blitSprite(sprite, x, y, w, h)}. */
    public static Operation<Void> blit(Operation<Void> original, Identifier sprite) {
        return a -> {
            if (sheet(sprite).equals(a[1]) && a[6].equals(cornerWidth()) && a[7].equals(cornerHeight()) && a[8].equals(regionWidth())
                    && a[9].equals(regionHeight()) && a[10].equals(u()) && a[11].equals(v(sprite))) return original.call(a[0], sprite, a[2], a[3], a[4], a[5]);
            MiddleClientCompat.blitNineSliced((GuiGraphicsExtractor) a[0], (Identifier) a[1], (Integer) a[2], (Integer) a[3], (Integer) a[4], (Integer) a[5],
                    (Integer) a[6], (Integer) a[7], (Integer) a[8], (Integer) a[9], (Integer) a[10], (Integer) a[11]);
            return null;
        };
    }
}
