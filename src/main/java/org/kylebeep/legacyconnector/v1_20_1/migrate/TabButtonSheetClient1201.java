package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * 1.20.1's tab button sheet ({@code textures/gui/tab_button.png}, {@link TabButtonCompat#DEFAULT}) built from 1.21.1's tab sprites after every resource
 * reload: 1.21.1 ships the four states only as GUI sprites, so a 1.20.1 mod that blits the sheet itself (a menu that reads {@code TabButton.TEXTURE_LOCATION})
 * drew the missing texture. The rows are 1.20.1's ({@link TabButtonCompat#textureY}): selected, selected and hovered, normal, hovered, 24 pixels each on a
 * 256x256 sheet; the sprites come from the resource packs in use, so a pack's tab look carries over. A pack that still ships the sheet itself wins.
 */
public final class TabButtonSheetClient1201 implements ResourceManagerReloadListener {
    /** The sprites of 1.20.1's rows 0-3. */
    static final String[] ROWS = {"tab_selected", "tab_selected_highlighted", "tab", "tab_highlighted"};
    static final int WIDTH = 130, HEIGHT = 24, SHEET = 256;

    private TabButtonSheetClient1201() {}

    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new TabButtonSheetClient1201());
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        try {
            if (manager.getResource(TabButtonCompat.DEFAULT).isPresent()) { // a pack ships the 1.20.1 sheet: the texture manager loads it
                var textures = Minecraft.getInstance().getTextureManager();
                // but not over the sheet composed before that pack was chosen
                if (textures.getTexture(TabButtonCompat.DEFAULT, null) instanceof DynamicTexture) textures.release(TabButtonCompat.DEFAULT);
                return;
            }
            NativeImage sheet = new NativeImage(SHEET, SHEET, true);
            for (int row = 0; row < ROWS.length; row++) {
                ResourceLocation sprite = ResourceLocation.withDefaultNamespace("textures/gui/sprites/widget/" + ROWS[row] + ".png");
                Optional<Resource> res = manager.getResource(sprite);
                if (res.isEmpty()) continue;
                try (InputStream in = res.get().open(); NativeImage image = NativeImage.read(in)) {
                    copy(image, sheet, row * HEIGHT);
                }
            }
            // the texture manager closes the sheet of the previous reload when this one replaces it
            Minecraft.getInstance().getTextureManager().register(TabButtonCompat.DEFAULT, new DynamicTexture(sheet));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("Could not build the 1.20.1 tab button sheet from the tab sprites: {}", e.toString());
        }
    }

    /** Copies a state sprite into its row; a sprite of another size (a resource pack) is scaled by nearest pixel to 130x24. */
    static void copy(NativeImage sprite, NativeImage sheet, int top) {
        int w = sprite.getWidth(), h = sprite.getHeight();
        if (w <= 0 || h <= 0) return;
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                sheet.setPixelRGBA(x, top + y, sprite.getPixelRGBA(x * w / WIDTH, y * h / HEIGHT));
            }
        }
    }
}
