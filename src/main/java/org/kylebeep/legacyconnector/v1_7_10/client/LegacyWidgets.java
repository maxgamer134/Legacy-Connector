package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The {@code textures/gui/widgets.png} of 1.7.10 to 1.20.1 (hotbar, its selection, the three button states, the language button). Vanilla split the sheet into GUI
 * sprites in 1.20.2, but legacy buttons, sliders and check boxes ({@code GuiUtils.drawContinuousTexturedBox}) still blit from it,
 * so it is composed once from the modern sprites at the old positions and registered under the old name.
 */
public final class LegacyWidgets {
    public static final Identifier LOCATION = Identifier.withDefaultNamespace("textures/gui/widgets.png");
    private static boolean done;

    private LegacyWidgets() {}

    /** Registers the sheet the first time anything binds it (render thread). */
    public static void ensure() {
        if (done || !RenderSystem.isOnRenderThread()) return;
        done = true;
        try {
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256, 256, true);
            compose(sheet);
            Minecraft.getInstance().getTextureManager().register(LOCATION, new DynamicTexture(sheet));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Gui").warn("Could not compose the legacy widgets sheet: {}", e.toString());
        }
    }

    /** Fills the empty {@code sheet} (256x256) from today's sprites; the places are the same in every version from 1.7.10 to 1.20.1. */
    public static void compose(NativeImage sheet) {
        LegacyToastSheet.put(sheet, "hud/hotbar", 0, 0);
        LegacyToastSheet.put(sheet, "hud/hotbar_selection", 0, 22);
        LegacyToastSheet.put(sheet, "widget/button_disabled", 0, 46);
        LegacyToastSheet.put(sheet, "widget/button", 0, 66);
        LegacyToastSheet.put(sheet, "widget/button_highlighted", 0, 86);
        // the off hand slots (1.9) and the lock buttons (1.8)
        LegacyToastSheet.put(sheet, "hud/hotbar_offhand_left", 24, 22);
        LegacyToastSheet.put(sheet, "hud/hotbar_offhand_right", 53, 22);
        String[] states = {"", "_highlighted", "_disabled"};
        for (int i = 0; i < states.length; i++) {
            LegacyToastSheet.put(sheet, "widget/locked_button" + states[i], 0, 146 + i * 20);
            LegacyToastSheet.put(sheet, "widget/unlocked_button" + states[i], 20, 146 + i * 20);
        }
        // the language button (GuiButtonLanguage: 20x20 from 0,106, under the mouse from 0,126): a sprite of its own now, drawn over a small button
        try (NativeImage globe = LegacyToastSheet.read("icon/language")) {
            if (globe != null && globe.getWidth() <= 20 && globe.getHeight() <= 20) {
                iconButton(sheet, 66, globe, 0, 106);
                iconButton(sheet, 86, globe, 0, 126);
            }
        }
    }

    /**
     * A 20x20 button at {@code x},{@code y} of the sheet with {@code icon} in its middle, as {@code SpriteIconButton.CenteredIcon} draws one: the two ends of
     * the wide button at row {@code button} of the sheet, then the icon over them.
     */
    static void iconButton(NativeImage sheet, int button, NativeImage icon, int x, int y) {
        for (int j = 0; j < 20; j++) {
            for (int i = 0; i < 20; i++) sheet.setPixelRGBA(x + i, y + j, sheet.getPixelRGBA(i < 10 ? i : 180 + i, button + j));
        }
        int left = x + 10 - icon.getWidth() / 2, top = y + 10 - icon.getHeight() / 2;
        for (int j = 0; j < icon.getHeight(); j++) {
            for (int i = 0; i < icon.getWidth(); i++) sheet.blendPixel(left + i, top + j, icon.getPixelRGBA(i, j));
        }
    }
}
