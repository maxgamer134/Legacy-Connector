package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.v1_16_5.migrate.MixinTargets1165;

/**
 * The background of an old mod's screen, read in {@code Screen.renderBackground} of 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2 and 1.20.1: with a world
 * loaded a gradient from 0xC0101010 to 0xD0101010 over it, without one the dirt tile (colour 64 of 255 up to 1.19.2, 0.25 in 1.20.1). 1.21.1 draws its
 * panorama, a blur and a see-through texture in their place, which stay for the game's and native mods' screens. Only what
 * {@code Screen.renderBackground} itself draws is replaced: a screen that never asks for a background, or draws its own, is not touched.
 *
 * <p>1.13.2 is left as it is: its original was not at hand to read.
 */
public final class LegacyScreenBackground1201 {
    private LegacyScreenBackground1201() {}

    static final int GRADIENT_TOP = -1072689136, GRADIENT_BOTTOM = -804253680;

    /** Whether a screen of this class was drawn over the old background: the mod class right below the game's comes from an old jar of 1.14 to 1.20. */
    public static boolean old(Class<?> screen) {
        return LegacyListDirt1201.era(screen) != LegacyListDirt1201.NONE;
    }

    /** The background of the screen's version. The colour of the dirt was a byte up to 1.19.2, which a mod can change, and a fraction in 1.20.1. */
    public static void draw(Screen screen, GuiGraphicsExtractor graphics) {
        if (MixinTargets1165.dirtDrawn(screen)) {
            if (LegacyListDirt1201.era(screen.getClass()) == LegacyListDirt1201.CLIPPED) MenuBackgrounds1201.drawDirt(graphics, screen.width, screen.height, 0, 0.25F);
            else MenuBackgrounds1201.drawDirt(graphics, screen.width, screen.height, 0, MenuDirt1192.of(screen));
        } else {
            graphics.fillGradient(0, 0, screen.width, screen.height, GRADIENT_TOP, GRADIENT_BOTTOM);
        }
    }
}
