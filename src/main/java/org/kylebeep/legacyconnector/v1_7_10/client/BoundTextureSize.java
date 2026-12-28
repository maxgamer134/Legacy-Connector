package org.kylebeep.legacyconnector.v1_7_10.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152;

/**
 * The width and height of the texture legacy code bound, where GL cannot tell. Legacy mods ran their lifecycle on the thread with the GL context and
 * asked GL for the size of a sheet they had just bound, to make an animated tile of a sixteenth of it; here mods load on a worker thread, where the
 * query answered 0 and the image made from it threw ("w and h must be &gt; 0"), which ended the mod's init. There the size comes from the image
 * file the bound texture is loaded from.
 *
 * <p>The block and item sheets of 1.4.7 and older are 256 by 256 for a mod of that time, on every thread: the atlas that stands in for them has
 * another size and other places.</p>
 */
public final class BoundTextureSize {
    private static final int SHEET = 256;
    /** Sizes read from image files; a file that was not found is asked for again (resource packs come later than the first mods). */
    private static final Map<String, int[]> SIZES = new ConcurrentHashMap<>();

    private BoundTextureSize() {}

    /** Resources were reloaded: a pack may give a file another size now (or no longer). */
    static void reloaded() {
        SIZES.clear();
    }

    /** Width and height of the vanilla sheet when one is bound and {@code writtenFor} (the caller's Minecraft version) draws it by tile position, else null. */
    public static int[] sheetOf(String sheet, java.util.function.Supplier<String> writtenFor) {
        return Textures152.isVanillaSheet(sheet) && Textures152.drawsSheetTiles(writtenFor.get()) ? new int[] {SHEET, SHEET} : null;
    }

    /** Width and height of the image file behind the bound texture ({@code sheet}: the path it was bound by, or null), or null when there is none. */
    public static int[] ofFile(Identifier texture, String sheet) {
        String path = sheet != null && ClasspathTextures.isClasspath(sheet) ? sheet : ClasspathTextures.pathOf(texture);
        if (path != null) {
            int[] size = read("path " + path, () -> ClasspathTextures.open(path));
            if (size != null) return size;
        }
        return texture == null ? null : read("asset " + texture, () -> asset(texture));
    }

    private static InputStream asset(Identifier texture) throws IOException {
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game == null || game.getResourceManager() == null) return null;
        var found = game.getResourceManager().getResource(texture);
        if (found.isPresent()) return found.get().open();
        // a file only a legacy pack has, and the time before the game's own packs are open
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager()
                .getResource(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(texture.getNamespace(), texture.getPath())).getInputStream();
    }

    private interface Opener {
        InputStream open() throws IOException;
    }

    private static int[] read(String key, Opener opener) {
        int[] known = SIZES.get(key);
        if (known != null) return known;
        try (InputStream in = opener.open()) {
            var image = in == null ? null : javax.imageio.ImageIO.read(in);
            if (image == null) return null;
            int[] size = {image.getWidth(), image.getHeight()};
            SIZES.put(key, size);
            return size;
        } catch (IOException | RuntimeException | LinkageError e) {
            return null; // no such file
        }
    }
}
