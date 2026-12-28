package org.kylebeep.legacyconnector.v1_6_4.bridge;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList;
import legacyconnector.v1_6_4.net.minecraftforge.client.event.TextureLoadEvent;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.client.StitchedAtlases;
import org.kylebeep.legacyconnector.v1_7_10.client.ClasspathTextures;

/**
 * Tiles a mod paints into its own sprite sheet with OpenGL. A 1.4.7 mod bound its sheet ({@code glBindTexture(renderEngine.getTexture(path))}) and wrote 16x16 pictures over
 * placeholder tiles with {@code glTexSubImage2D}, once when Forge's {@link TextureLoadEvent} said that the sheet was loaded, or while the game ran. Its blocks and items are
 * drawn from the block atlas here, where each tile is a sprite of its own, so what is written into the sheet is written into those sprites too.
 */
public final class SheetWrites147 {
    private static final System.Logger LOG = System.getLogger("LegacyConnector/SheetWrites147");
    private static final int RGBA = 0x1908, BGRA = 0x80E1, UNSIGNED_BYTE = 0x1401, INT_8888_REV = 0x8367, TEXTURE_2D = 0x0DE1, BINDING_2D = 0x8069;
    /** Every texture path legacy code asked for or a block or item draws from, as the mod wrote it. */
    private static final Set<String> KNOWN = ConcurrentHashMap.newKeySet();
    private static volatile boolean stitched;
    private static int errors;

    private SheetWrites147() {}

    /** A texture path is used: the event is posted for a new one, on the render thread between two frames, once there are sprites to write into. */
    public static void seen(String path) {
        if (path == null || !KNOWN.add(path) || !stitched) return;
        RenderSystem.recordRenderCall(() -> post(path));
    }

    /** The block atlas was stitched, which put the pictures of the mod files back into all sprites: every texture counts as loaded again. */
    public static void stitched() {
        stitched = true;
        RenderSystem.recordRenderCall(() -> KNOWN.forEach(SheetWrites147::post));
    }

    private static void post(String path) {
        int before = RenderSystem.isOnRenderThread() ? GlStateManager._getInteger(BINDING_2D) : 0;
        try {
            MinecraftForge.EVENT_BUS.post(new TextureLoadEvent(path, TexturePackList.DEFAULT));
        } catch (RuntimeException | LinkageError e) {
            LOG.log(System.Logger.Level.WARNING, "A TextureLoadEvent handler failed for " + path, e);
        } finally {
            if (RenderSystem.isOnRenderThread()) GlStateManager._bindTexture(before);
        }
    }

    /**
     * {@code glTexSubImage2D} wrote a rectangle into the bound texture. When that is the sheet legacy code bound last, the tiles it touches go to their sprites. Everything
     * else (an own texture, the atlas, another format or mip level) is left alone.
     */
    public static void written(int target, int level, int x, int y, int width, int height, int format, int type, Buffer pixels) {
        String path = TextureManager.mcc$lastPath;
        if (path == null || pixels == null || target != TEXTURE_2D || level != 0 || !ClasspathTextures.isClasspath(path)) return;
        if (path.equalsIgnoreCase(SpriteSheets147.TERRAIN) || path.equalsIgnoreCase(SpriteSheets147.ITEMS)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;
        if (!(mc.getTextureManager().getTexture(ClasspathTextures.location(path), null) instanceof DynamicTexture sheet)) return;
        int bound = GlStateManager._getInteger(BINDING_2D);
        NativeImage image = sheet.getPixels();
        if (image == null || sheet.getId() != bound) return;
        int[] abgr = pixels(pixels, width, height, format, type);
        if (abgr == null || x < 0 || y < 0 || x + width > image.getWidth() || y + height > image.getHeight()) return;
        try {
            for (int row = 0; row < height; row++) {
                for (int col = 0; col < width; col++) image.setPixelABGR(x + col, y + row, abgr[row * width + col]);
            }
            int tile = image.getWidth() / 16;
            var atlas = StitchedAtlases.blocks();
            if (tile <= 0 || atlas == null || !SpriteSheets147.isCutSheet(path)) return;
            for (int index : tiles(x, y, width, height, tile)) {
                Identifier id = Identifier.tryParse(SpriteSheets147.spriteId(path, index, true));
                var sprite = id == null ? null : atlas.getSprite(id);
                if (sprite == null || sprite.contents().name().getPath().equals("missingno")) continue;
                Animations147.upload(atlas, sprite, tile(image, index, tile), mc.options.mipmapLevels().get());
            }
        } catch (RuntimeException | LinkageError e) {
            if (errors++ < 3) LOG.log(System.Logger.Level.WARNING, "Writing tiles of " + path + " into the atlas failed", e);
        } finally {
            GlStateManager._bindTexture(bound);
        }
    }

    /** The indices of the tiles a rectangle of the sheet touches, inside the 16 by 16 tiles. */
    static int[] tiles(int x, int y, int width, int height, int tile) {
        if (width <= 0 || height <= 0) return new int[0];
        int left = x / tile, right = Math.min(15, (x + width - 1) / tile), top = y / tile, bottom = Math.min(15, (y + height - 1) / tile);
        if (left > right || top > bottom) return new int[0];
        int[] out = new int[(right - left + 1) * (bottom - top + 1)];
        int n = 0;
        for (int row = top; row <= bottom; row++) for (int col = left; col <= right; col++) out[n++] = row * 16 + col;
        return out;
    }

    /** The pixels of an upload as the game's images hold them (alpha, blue, green, red from the top byte down); null for a format that is not four bytes a pixel, or too few. */
    static int[] pixels(Buffer pixels, int width, int height, int format, int type) {
        if (width <= 0 || height <= 0 || format != RGBA && format != BGRA || type != UNSIGNED_BYTE && type != INT_8888_REV) return null;
        IntBuffer ints;
        if (pixels instanceof ByteBuffer bytes) ints = bytes.duplicate().order(ByteOrder.LITTLE_ENDIAN).slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        else if (pixels instanceof IntBuffer i) ints = i.duplicate();
        else return null;
        int[] out = new int[width * height];
        if (ints.remaining() < out.length) return null;
        ints.get(out);
        if (format == BGRA) for (int i = 0; i < out.length; i++) out[i] = out[i] & 0xFF00FF00 | out[i] >> 16 & 255 | (out[i] & 255) << 16;
        return out;
    }

    /** One tile of the sheet as RGBA bytes. */
    private static byte[] tile(NativeImage image, int index, int tile) {
        byte[] out = new byte[tile * tile * 4];
        int x0 = (index & 15) * tile, y0 = (index >> 4) * tile;
        for (int i = 0; i < tile * tile; i++) {
            int y = y0 + i / tile;
            int c = y < image.getHeight() ? image.getPixelABGR(x0 + i % tile, y) : 0;
            out[i * 4] = (byte) c;
            out[i * 4 + 1] = (byte) (c >> 8);
            out[i * 4 + 2] = (byte) (c >> 16);
            out[i * 4 + 3] = (byte) (c >> 24);
        }
        return out;
    }
}
