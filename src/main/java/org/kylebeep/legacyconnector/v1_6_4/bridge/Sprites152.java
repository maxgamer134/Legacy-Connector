package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_6_4.net.minecraft.client.renderer.texture.Texture;
import legacyconnector.v1_6_4.net.minecraft.client.texturepacks.ITexturePack;
import legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import org.kylebeep.legacyconnector.util.OwnMethods;

/**
 * Sprites of Forge 1.5.2 that make their own pictures: its stitcher read a sprite's file and then asked the sprite's {@code loadTexture(manager, pack, name, file,
 * image, frames)}. With true the textures the sprite put into the list were its frames (none: the icon had no picture); with false the file was used as usual. The file
 * may be missing ({@code image} null), which is no error for a sprite that answers true.
 */
public final class Sprites152 {
    private Sprites152() {}

    private static final ClassValue<Object> LOADER = new ClassValue<>() {
        @Override
        protected Object computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != TextureAtlasSprite.class; k = k.getSuperclass()) {
                if (k.getName().startsWith("legacyconnector.")) break;
                MethodHandle own = OwnMethods.own(k, "loadTexture", TextureManager.class, ITexturePack.class, String.class, String.class, BufferedImage.class, ArrayList.class);
                if (own != null) return own;
            }
            return Boolean.FALSE;
        }
    };

    /** Whether the sprite's class has a {@code loadTexture} of its own. */
    public static boolean loadsItself(TextureAtlasSprite sprite) {
        return LOADER.get(sprite.getClass()) instanceof MethodHandle;
    }

    /**
     * Lets the sprite load itself as the stitcher did.
     *
     * @param name the icon name as registered ("domain:path" or "path")
     * @param folder "blocks" or "items"
     * @return whether the sprite answered for its picture; its frames are set, none when it gave none
     */
    public static boolean load(TextureAtlasSprite sprite, String name, String folder) {
        return load(sprite, name, folder, legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager(), TexturePackList.DEFAULT);
    }

    static boolean load(TextureAtlasSprite sprite, String name, String folder, TextureManager manager, ITexturePack pack) {
        if (!(LOADER.get(sprite.getClass()) instanceof MethodHandle own)) return false;
        String file = file(name, folder);
        ArrayList<Object> made = new ArrayList<>();
        if (!Boolean.TRUE.equals(OwnMethods.invoke(own, sprite, manager, pack, name, file, image(pack, file), made))) return false;
        List<int[][]> frames = new ArrayList<>();
        int width = 0, height = 0;
        for (Object o : made) {
            if (!(o instanceof Texture t) || t.getWidth() <= 0 || t.getHeight() <= 0) continue;
            if (frames.isEmpty()) {
                width = t.getWidth();
                height = t.getHeight();
            } else if (t.getWidth() != width || t.getHeight() != height) {
                continue; // the sheet has the place of the first one
            }
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixels[y * width + x] = t.getPixel(x, y);
            }
            frames.add(new int[][] {pixels});
        }
        sprite.setFramesTextureData(frames);
        if (!frames.isEmpty()) {
            sprite.setIconWidth(width);
            sprite.setIconHeight(height);
        }
        return true;
    }

    /** 1.5.2's path of an icon's file in a texture pack. */
    static String file(String name, String folder) {
        int colon = name.indexOf(':');
        String path = "textures/" + folder + "/" + name.substring(colon + 1) + ".png";
        return colon < 0 ? path : "mods/" + name.substring(0, colon) + "/" + path;
    }

    private static BufferedImage image(ITexturePack pack, String file) {
        try (InputStream in = pack.getResourceAsStream("/" + file)) {
            return in == null ? null : javax.imageio.ImageIO.read(in);
        } catch (IOException | RuntimeException e) {
            return null; // as a missing file: the sprite's own answer decides
        }
    }
}
