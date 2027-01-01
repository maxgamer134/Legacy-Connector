package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.ResourceLocation;

/**
 * The game's logo, {@code textures/gui/title/minecraft.png}. Up to 1.19.4 it was a square sheet with the logo cut in two, 155 x 44 at (0, 0) and the other
 * 119 x 44 at (0, 45) of 256 x 256. 1.20 made it one picture, 256 x 44 on 256 x 64, and kept the name. So a title screen of an older mod draws pieces of the
 * new picture, and the game's own title screen draws pieces of an old sheet an older mod brings.
 *
 * <p>The mod's own draws get a sheet in the old layout under another name ({@link #LOCATION}; the loader renames the constant, {@code TitleSheet1194Pass}),
 * and an old sheet that is loaded under the game's name is laid out anew.
 */
public final class LegacyTitleSheet {
    private LegacyTitleSheet() {}

    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/title/legacy_minecraft.png");
    static final ResourceLocation LOGO = ResourceLocation.withDefaultNamespace("textures/gui/title/minecraft.png");

    /** The logo on the old sheet: its width and height, where it was cut, and the row of the second piece. */
    private static final int WIDTH = 274, HEIGHT = 44, CUT = 155, SECOND = 45, SHEET = 256;
    /** Today's picture, and the height of the logo on it ({@code LogoRenderer}). */
    private static final int NOW_WIDTH = 256, NOW_HEIGHT = 64;

    /** Registers the old sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, () -> {
            NativeImage logo = SheetArt.image(SheetArt.textureBytes(LOGO.getPath()));
            if (logo == null || old(logo)) return logo; // a pack or mod of the old days has the old sheet itself
            try (logo) {
                return sheet(logo);
            }
        });
    }

    /** Called with every texture file the game loads: the picture to use, which is {@code image} for all but an old sheet of the logo. */
    public static NativeImage loaded(ResourceLocation texture, NativeImage image) {
        if (!LOGO.equals(texture) || image == null || !old(image)) return image;
        try (image) {
            return logo(image);
        }
    }

    static boolean old(NativeImage image) {
        return image.getWidth() == image.getHeight() && image.getWidth() >= SHEET;
    }

    /** Today's logo in the old layout, as fine as it is. */
    static NativeImage sheet(NativeImage logo) {
        int scale = Math.max(1, logo.getWidth() / NOW_WIDTH);
        NativeImage out = new NativeImage(SHEET * scale, SHEET * scale, true);
        for (int y = 0; y < HEIGHT * scale; y++) {
            int from = y * logo.getHeight() / (NOW_HEIGHT * scale);
            for (int x = 0; x < WIDTH * scale; x++) {
                boolean second = x >= CUT * scale;
                out.setPixelRGBA(second ? x - CUT * scale : x, second ? y + SECOND * scale : y, logo.getPixelRGBA(x * logo.getWidth() / (WIDTH * scale), from));
            }
        }
        return out;
    }

    /** An old sheet's logo in today's layout: never coarser than the game's own file, which is four times the nominal size. */
    static NativeImage logo(NativeImage sheet) {
        int scale = Math.max(4, sheet.getWidth() / SHEET);
        NativeImage out = new NativeImage(NOW_WIDTH * scale, NOW_HEIGHT * scale, true);
        for (int x = 0; x < NOW_WIDTH * scale; x++) {
            int at = x * WIDTH * sheet.getWidth() / (NOW_WIDTH * scale * SHEET), cut = CUT * sheet.getWidth() / SHEET;
            for (int y = 0; y < HEIGHT * scale; y++) {
                int row = y * sheet.getHeight() / (SHEET * scale);
                out.setPixelRGBA(x, y, at < cut ? sheet.getPixelRGBA(at, row) : sheet.getPixelRGBA(at - cut, row + SECOND * sheet.getHeight() / SHEET));
            }
        }
        return out;
    }
}
