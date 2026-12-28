package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.resources.Identifier;

/**
 * {@code TabButton.TEXTURE_LOCATION} of 1.20.1: the sheet tab buttons were drawn from ({@code textures/gui/tab_button.png}, four 130x24 states). A mod swaps
 * it for its own sheet in the same layout (Cumulus Menus, for the Aether's menu theme) through a static {@code @Accessor} pair, which the loader points here.
 * 1.21.1 draws tab buttons from GUI sprites; while a mod's sheet is set, {@code TabButtonLegacySheetMixin} draws the button from it the way 1.20.1 did
 * ({@code blitNineSliced} with borders 2, 2, 2, 0 and the state row of {@code getTextureY}). With the default location, vanilla's sprites draw as before.
 */
public final class TabButtonCompat {
    /** The 1.20.1 value of the field. */
    public static final Identifier DEFAULT = Identifier.withDefaultNamespace("textures/gui/tab_button.png");
    private static volatile Identifier current = DEFAULT;

    private TabButtonCompat() {}

    /** The accessor's getter. */
    public static Identifier textureLocation() {
        return current;
    }

    /** The accessor's setter ({@code @Mutable}: the field was final). */
    public static void textureLocation(Identifier location) {
        current = location == null ? DEFAULT : location;
    }

    /** Draws the button from a mod's sheet; false when none is set (the caller draws the sprite). */
    public static boolean drawLegacy(TabButton button, GuiGraphicsExtractor g, int x, int y, int width, int height) {
        Identifier sheet = current;
        if (DEFAULT.equals(sheet)) return false;
        blitNineSliced(g, sheet, x, y, width, height, 2, 2, 2, 0, 130, 24, 0, textureY(button));
        return true;
    }

    /** 1.20.1 {@code TabButton.getTextureY}: rows selected, selected and hovered, normal, hovered. */
    static int textureY(TabButton button) {
        boolean selected = button.isSelected();
        boolean hovered = button.isHoveredOrFocused();
        int row = selected && hovered ? 1 : selected ? 0 : hovered ? 3 : 2;
        return row * 24;
    }

    /** 1.20.1 {@code GuiGraphicsExtractor.blitNineSliced} (a 256x256 sheet): corners as they are, edges and centre repeated. */
    static void blitNineSliced(GuiGraphicsExtractor g, Identifier tex, int x, int y, int width, int height, int left, int top, int right, int bottom,
            int sliceWidth, int sliceHeight, int u, int v) {
        left = Math.min(left, width / 2);
        right = Math.min(right, width / 2);
        top = Math.min(top, height / 2);
        bottom = Math.min(bottom, height / 2);
        if (width == sliceWidth && height == sliceHeight) {
            g.blit(tex, x, y, u, v, width, height);
        } else if (height == sliceHeight) {
            g.blit(tex, x, y, u, v, left, height);
            blitRepeating(g, tex, x + left, y, width - right - left, height, u + left, v, sliceWidth - right - left, sliceHeight);
            g.blit(tex, x + width - right, y, u + sliceWidth - right, v, right, height);
        } else if (width == sliceWidth) {
            g.blit(tex, x, y, u, v, width, top);
            blitRepeating(g, tex, x, y + top, width, height - bottom - top, u, v + top, sliceWidth, sliceHeight - bottom - top);
            g.blit(tex, x, y + height - bottom, u, v + sliceHeight - bottom, width, bottom);
        } else {
            g.blit(tex, x, y, u, v, left, top);
            blitRepeating(g, tex, x + left, y, width - right - left, top, u + left, v, sliceWidth - right - left, top);
            g.blit(tex, x + width - right, y, u + sliceWidth - right, v, right, top);
            g.blit(tex, x, y + height - bottom, u, v + sliceHeight - bottom, left, bottom);
            blitRepeating(g, tex, x + left, y + height - bottom, width - right - left, bottom, u + left, v + sliceHeight - bottom, sliceWidth - right - left, bottom);
            g.blit(tex, x + width - right, y + height - bottom, u + sliceWidth - right, v + sliceHeight - bottom, right, bottom);
            blitRepeating(g, tex, x, y + top, left, height - bottom - top, u, v + top, left, sliceHeight - bottom - top);
            blitRepeating(g, tex, x + left, y + top, width - right - left, height - bottom - top, u + left, v + top, sliceWidth - right - left, sliceHeight - bottom - top);
            blitRepeating(g, tex, x + width - right, y + top, left, height - bottom - top, u + sliceWidth - right, v + top, right, sliceHeight - bottom - top);
        }
    }

    /** 1.20.1 {@code GuiGraphicsExtractor.blitRepeating}: the span is split into {@code ceil(span / source)} near-equal parts ({@code slices}), each drawn from the region's start. */
    private static void blitRepeating(GuiGraphicsExtractor g, Identifier tex, int x, int y, int width, int height, int u, int v, int srcWidth, int srcHeight) {
        int[] columns = slices(width, srcWidth);
        int[] rows = slices(height, srcHeight);
        int cx = x;
        for (int w : columns) {
            int cy = y;
            for (int h : rows) {
                g.blit(tex, cx, cy, u, v, w, h);
                cy += h;
            }
            cx += w;
        }
    }

    /** 1.20.1 {@code GuiGraphicsExtractor.slices}: {@code target} in {@code ceil(target / total)} parts by Mojang's {@code Divisor}. */
    static int[] slices(int target, int total) {
        if (target <= 0 || total <= 0) return new int[0];
        int parts = Math.floorDiv(target + total - 1, total);
        int quotient = target / parts, mod = target % parts, acc = 0;
        int[] out = new int[parts];
        for (int i = 0; i < parts; i++) {
            int r = quotient;
            acc += mod;
            if (acc >= parts) {
                acc -= parts;
                r++;
            }
            out[i] = r;
        }
        return out;
    }
}
