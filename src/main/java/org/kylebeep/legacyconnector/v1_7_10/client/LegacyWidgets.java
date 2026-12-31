package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * The {@code textures/gui/widgets.png} of 1.7.10 to 1.20.1 (hotbar, its selection, the three button states, the language button). Vanilla split the sheet into GUI
 * sprites in 1.20.2, but legacy buttons, sliders and check boxes ({@code GuiUtils.drawContinuousTexturedBox}) still blit from it,
 * so it is composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyWidgets {
    public static final ResourceLocation LOCATION = ResourceLocation.withDefaultNamespace("textures/gui/widgets.png");

    private LegacyWidgets() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        ComposedSheets.ensure(LOCATION, LegacyWidgets::compose);
    }

    /** The sheet (256x256 times the packs' scale, the caller's to close) from today's sprites; the places are the same in every version from 1.7.10 to 1.20.1. */
    public static NativeImage compose() {
        return SheetArt.compose(256, 256, 0, LegacyWidgets::places);
    }

    private static void places(SheetArt sheet) {
        sheet.put("hud/hotbar", 0, 0);
        sheet.put("hud/hotbar_selection", 0, 22);
        sheet.put("widget/button_disabled", 0, 46);
        sheet.put("widget/button", 0, 66);
        sheet.put("widget/button_highlighted", 0, 86);
        // the off hand slots (1.9) and the lock buttons (1.8)
        sheet.put("hud/hotbar_offhand_left", 24, 22);
        sheet.put("hud/hotbar_offhand_right", 53, 22);
        String[] states = {"", "_highlighted", "_disabled"};
        for (int i = 0; i < states.length; i++) {
            sheet.put("widget/locked_button" + states[i], 0, 146 + i * 20);
            sheet.put("widget/unlocked_button" + states[i], 20, 146 + i * 20);
        }
        // the language button (GuiButtonLanguage: 20x20 from 0,106, under the mouse from 0,126): a sprite of its own now, drawn over a small button
        sheet.then((image, scale) -> {
            try (NativeImage globe = SheetArt.read("icon/language")) {
                if (globe == null) return;
                int[] size = SheetArt.size("icon/language", globe);
                if (size[0] > 20 || size[1] > 20) return;
                try (NativeImage icon = SheetArt.scaled(globe, size[0] * scale, size[1] * scale)) {
                    iconButton(image, scale, 66, icon, 0, 106);
                    iconButton(image, scale, 86, icon, 0, 126);
                }
            }
        });
    }

    /**
     * A 20x20 button at {@code x},{@code y} of the sheet with {@code icon} in its middle, as {@code SpriteIconButton.CenteredIcon} draws one: the two ends of
     * the wide button at row {@code button} of the sheet, then the icon over them. The places are the sheet's, {@code icon} has its {@code scale} already.
     */
    static void iconButton(NativeImage sheet, int scale, int button, NativeImage icon, int x, int y) {
        for (int j = 0; j < 20 * scale; j++) {
            for (int i = 0; i < 20 * scale; i++) sheet.setPixelRGBA(x * scale + i, y * scale + j, sheet.getPixelRGBA(i < 10 * scale ? i : 180 * scale + i, button * scale + j));
        }
        int left = (x + 10 - icon.getWidth() / scale / 2) * scale, top = (y + 10 - icon.getHeight() / scale / 2) * scale;
        for (int j = 0; j < icon.getHeight(); j++) {
            for (int i = 0; i < icon.getWidth(); i++) sheet.blendPixel(left + i, top + j, icon.getPixelRGBA(i, j));
        }
    }
}
