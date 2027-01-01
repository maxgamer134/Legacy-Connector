package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.slf4j.LoggerFactory;

/**
 * Vanilla entity textures legacy renderers bind by path that 1.16 replaced by a texture of another layout. {@code textures/entity/zombie_pigman.png}
 * was a biped skin; the zombified piglin's texture has the same body, arms and legs, but a 10 wide head and the snout as a box of its own. Legacy
 * renderers draw a biped model with it (Techguns' zombie pigman soldier), so the old sheet is composed once from the modern one: the head cropped
 * to 8 wide with the snout painted on the face, the hat layer (the piglin's ears and snout) left empty. 1.12's sheet is 64x64, 1.7.10's 64x32.
 */
public final class LegacyEntityTextures {
    private static final ResourceLocation PIGLIN = ResourceLocation.withDefaultNamespace("textures/entity/piglin/zombified_piglin.png");
    /** The composed sheets (in the vanilla namespace, so the location is never cached as a plain mod texture). */
    public static final ResourceLocation PIGMAN_64 = ResourceLocation.withDefaultNamespace("textures/entity/legacy/zombie_pigman_64.png");
    public static final ResourceLocation PIGMAN_32 = ResourceLocation.withDefaultNamespace("textures/entity/legacy/zombie_pigman_32.png");

    private LegacyEntityTextures() {}

    /** The legacy zombie pigman sheet of the given height (64 for 1.12, 32 for 1.7.10), composed the first time it is asked for on the render thread. */
    public static ResourceLocation pigman(int height) {
        boolean tall = height >= 64;
        ResourceLocation location = tall ? PIGMAN_64 : PIGMAN_32;
        ComposedSheets.ensure(location, () -> pigmanSheet(tall));
        return location;
    }

    private static NativeImage pigmanSheet(boolean tall) throws java.io.IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResource(PIGLIN);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open(); NativeImage piglin = NativeImage.read(in)) {
            int s = piglin.getWidth() / 64; // a resource pack's larger texture keeps its scale
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 64 * s, (tall ? 64 : 32) * s, true);
            // body, arms and legs (rows 16-32 on both layouts; 1.12's lower half holds nothing a biped reads but keeps the second layers)
            copy(piglin, sheet, 0, 16, 0, 16, 64, (tall ? 64 : 32) - 16, s);
            // the head: piglin box 10x8x8 at (0, 0), biped 8x8x8 at (0, 0); the 10 wide faces lose a column on each side
            copy(piglin, sheet, 9, 0, 8, 0, 8, 8, s);   // top
            copy(piglin, sheet, 19, 0, 16, 0, 8, 8, s); // bottom
            copy(piglin, sheet, 0, 8, 0, 8, 8, 8, s);   // right
            copy(piglin, sheet, 9, 8, 8, 8, 8, 8, s);   // front
            copy(piglin, sheet, 18, 8, 16, 8, 8, 8, s); // left
            copy(piglin, sheet, 27, 8, 24, 8, 8, 8, s); // back
            // the snout's front face (box 4x4x1 at (31, 1)) on the lower middle of the face
            copy(piglin, sheet, 32, 2, 10, 12, 4, 4, s);
            return sheet;
        }
    }

    /** The composed 1.7.10 painting sheet (256x256 at 16 px per block; 1.14 split it into one file per painting). */
    public static final ResourceLocation PAINTINGS_LEGACY = ResourceLocation.withDefaultNamespace("textures/painting/legacy/paintings_kristoffer_zetterstrand.png");

    /**
     * 1.7.10's {@code textures/painting/paintings_kristoffer_zetterstrand.png}: every painting at the offset of its {@code EnumArt} and the
     * back at (192, 0). Mods draw paintings from that sheet themselves (Gany's Surface's painting items: a tessellated quad with UVs of
     * {@code offsetX/256}...); the modern game has only {@code textures/painting/<name>.png}, so the sheet is composed once from those.
     */
    public static ResourceLocation paintings() {
        ComposedSheets.ensure(PAINTINGS_LEGACY, () -> {
            var rm = Minecraft.getInstance().getResourceManager();
            return paintingSheet(rm, broughtSheet(rm, null));
        });
        return PAINTINGS_LEGACY;
    }

    /**
     * A sheet of the old game that is put together from today's files, for old code that reads the file {@code minecraft:<path>} itself instead of binding it;
     * null for every other path. Asked before today's files: 1.20.1's map icons have the same name and another layout.
     */
    public static byte[] sheetFile(String path) {
        var resources = Minecraft.getInstance().getResourceManager();
        return switch (path) {
            case "textures/painting/paintings_kristoffer_zetterstrand.png" -> paintingsPng(resources);
            case "textures/map/map_icons.png" -> org.kylebeep.legacyconnector.v1_12_2.client.MapIcons1122.png(resources);
            default -> null;
        };
    }

    /** The painting sheet as a PNG file, for legacy code that reads the file; null when it cannot be composed. */
    public static byte[] paintingsPng(net.minecraft.server.packs.resources.ResourceManager rm) {
        return paintingsPng(rm, broughtSheet(rm, null));
    }

    private static byte[] paintingsPng(net.minecraft.server.packs.resources.ResourceManager rm, net.minecraft.server.packs.resources.Resource own) {
        try (NativeImage sheet = paintingSheet(rm, own)) {
            return sheet.asByteArray();
        } catch (java.io.IOException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Textures").warn("Could not compose the legacy painting sheet: {}", e.toString());
            return null;
        }
    }

    /** The sheet mods of {@code version} drew their added paintings on: the one a mod brought in the place of the game's, else the game's. */
    public static byte[] paintingsFor(String version) {
        var rm = Minecraft.getInstance().getResourceManager();
        return paintingsPng(rm, broughtSheet(rm, version));
    }

    /** The topmost sheet that a mod or a resource pack brought, not counting mods of another version than {@code version} (null: any); null when there is none. */
    static net.minecraft.server.packs.resources.Resource broughtSheet(net.minecraft.server.packs.resources.ResourceManager rm, String version) {
        var all = rm.getResourceStack(ResourceLocation.withDefaultNamespace("textures/painting/paintings_kristoffer_zetterstrand.png"));
        java.util.Set<String> others = new java.util.HashSet<>();
        if (version != null) for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.all()) if (!mod.version.equals(version)) others.add("mod/" + mod.modernId);
        for (int i = all.size() - 1; i >= 0; i--) if (!others.contains(all.get(i).sourcePackId())) return all.get(i);
        return null;
    }

    /** {@code own}: the sheet a mod brought, which took the place of the game's with the paintings the mod added on it; null for the game's. */
    private static NativeImage paintingSheet(net.minecraft.server.packs.resources.ResourceManager rm, net.minecraft.server.packs.resources.Resource own) throws java.io.IOException {
        if (own != null) try (InputStream in = own.open()) {
            return NativeImage.read(in);
        }
        int s = 1;
        {
            var back = rm.getResource(ResourceLocation.withDefaultNamespace("textures/painting/back.png"));
            if (back.isPresent()) try (InputStream in = back.get().open(); NativeImage b = NativeImage.read(in)) {
                s = Math.max(1, b.getWidth() / 16);
            }
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256 * s, 256 * s, true);
            place(rm, "back", sheet, 192, 0, 16, 16, s);
            for (var art : legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting.EnumArt.values()) {
                if (art.mcc$added()) continue; // cut out of this sheet itself
                place(rm, art.mcc$id().getPath(), sheet, art.offsetX, art.offsetY, art.sizeX, art.sizeY, s);
            }
            return sheet;
        }
    }

    /** Draws a modern painting file, resampled (nearest) into a w x h rectangle of the legacy sheet at (x, y) (legacy pixels, s = pixels per legacy pixel). */
    private static void place(net.minecraft.server.packs.resources.ResourceManager rm, String name, NativeImage to, int x, int y, int w, int h, int s) throws java.io.IOException {
        var res = rm.getResource(ResourceLocation.withDefaultNamespace("textures/painting/" + name + ".png"));
        if (res.isEmpty()) return;
        try (InputStream in = res.get().open(); NativeImage from = NativeImage.read(in)) {
            int tw = w * s, th = h * s;
            for (int dy = 0; dy < th; dy++) {
                for (int dx = 0; dx < tw; dx++) {
                    int sx = dx * from.getWidth() / tw, sy = dy * from.getHeight() / th, px = x * s + dx, py = y * s + dy;
                    if (px < to.getWidth() && py < to.getHeight()) to.setPixelRGBA(px, py, from.getPixelRGBA(sx, sy));
                }
            }
        }
    }

    private static final ResourceLocation BAT = ResourceLocation.withDefaultNamespace("textures/entity/bat.png");
    /** The composed legacy bat sheet (64x64, the layout of 1.7.10's and 1.12's ModelBat). */
    public static final ResourceLocation BAT_LEGACY = ResourceLocation.withDefaultNamespace("textures/entity/legacy/bat_64.png");

    /**
     * The legacy bat sheet. 1.20.5 replaced the bat's model (6x6x6 head, 6x12x6 body, 10x16 and 8x12 wings on a 64x64 sheet) by a small one on a
     * 32x32 sheet, so legacy ModelBat renderers (vanilla's own in the shims, mods' bat-shaped models such as Animal Bikes' bat bike) drew scraps of
     * the new texture. The old sheet is composed once from the modern one: each face of an old box gets the matching face of the new box, scaled
     * (head, ears, body; wings and the tail membrane from the wing tip membrane). Thin edges of the planes stay transparent.
     */
    public static ResourceLocation bat() {
        ComposedSheets.ensure(BAT_LEGACY, LegacyEntityTextures::batSheet);
        return BAT_LEGACY;
    }

    private static NativeImage batSheet() throws java.io.IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResource(BAT);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open(); NativeImage bat = NativeImage.read(in)) {
            int s = Math.max(1, bat.getWidth() / 32);
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 64 * s, 64 * s, true);
            // head: modern 4x3x2 at (0, 7), legacy 6x6x6 at (0, 0)
            box(bat, 0, 7, 4, 3, 2, sheet, 0, 0, 6, 6, 6, s);
            // body: modern 3x5x2 at (0, 0), legacy 6x12x6 at (0, 16)
            box(bat, 0, 0, 3, 5, 2, sheet, 0, 16, 6, 12, 6, s);
            // ears: modern planes 3x5 (front (1, 15), back (4, 15)), legacy 3x4x1 at (24, 0): front (25, 1), back (29, 1)
            scale(bat, 1, 15, 3, 5, sheet, 25, 1, 3, 4, s);
            scale(bat, 4, 15, 3, 5, sheet, 29, 1, 3, 4, s);
            // inner wing: modern wing tip plane 6x8 (front (16, 0), back (22, 0)), legacy 10x16x1 at (42, 0): front (43, 1), back (54, 1)
            scale(bat, 16, 0, 6, 8, sheet, 43, 1, 10, 16, s);
            scale(bat, 22, 0, 6, 8, sheet, 54, 1, 10, 16, s);
            // outer wing: legacy 8x12x1 at (24, 16): front (25, 17), back (34, 17)
            scale(bat, 16, 0, 6, 8, sheet, 25, 17, 8, 12, s);
            scale(bat, 22, 0, 6, 8, sheet, 34, 17, 8, 12, s);
            // tail membrane between the feet: legacy 10x6x1 at (0, 34): front (1, 35), back (12, 35); the wing tip's lower half
            scale(bat, 16, 4, 6, 4, sheet, 1, 35, 10, 6, s);
            scale(bat, 22, 4, 6, 4, sheet, 12, 35, 10, 6, s);
            return sheet;
        }
    }

    /** The composed legacy vex sheets (64x64, the layout of 1.12's ModelVex). */
    private static final ResourceLocation[] VEX_LEGACY = {ResourceLocation.withDefaultNamespace("textures/entity/legacy/vex_64.png"),
            ResourceLocation.withDefaultNamespace("textures/entity/legacy/vex_charging_64.png")};

    /** The legacy sheet of the vex, or of the charging one ({@link #vexSheet}). */
    public static ResourceLocation vex(boolean charging) {
        int i = charging ? 1 : 0;
        ComposedSheets.ensure(VEX_LEGACY[i], () -> {
            var resource = Minecraft.getInstance().getResourceManager()
                    .getResource(ResourceLocation.withDefaultNamespace(charging ? "textures/entity/illager/vex_charging.png" : "textures/entity/illager/vex.png"));
            if (resource.isEmpty()) return null;
            try (InputStream in = resource.get().open(); NativeImage vex = NativeImage.read(in)) {
                return vexSheet(vex);
            }
        });
        return VEX_LEGACY[i];
    }

    /**
     * 1.19.3 replaced the vex's model (a biped of 8x8x8 head, 8x12x4 body, 4x12x4 arms, one 6x10x4 tail and 20x12 wings on a 64x64 sheet, drawn 0.4 times its
     * size) by a small one on a 32x32 sheet. Each face of an old box gets the matching face of the new box, scaled. A mod or pack may bring the old sheet
     * under the game's name: nothing is below its wings, where the new one has them; it stays as it is.
     */
    static NativeImage vexSheet(NativeImage vex) {
        if (vex.getWidth() >= 64 && emptyFrom(vex, vex.getHeight() * 46 / 64)) {
            NativeImage same = new NativeImage(NativeImage.Format.RGBA, vex.getWidth(), vex.getHeight(), true);
            same.copyFrom(vex);
            return same;
        }
        int s = Math.max(1, vex.getWidth() / 32);
        NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 64 * s, 64 * s, true);
        // head: modern 5x5x5 at (0, 0), legacy 8x8x8 at (0, 0)
        box(vex, 0, 0, 5, 5, 5, sheet, 0, 0, 8, 8, 8, s);
        // body: modern 3x4x2 at (0, 10), without its ragged last row (the robe hides it, the old tail does not); legacy 8x12x4 at (16, 16)
        box(vex, 0, 10, 3, 3, 2, sheet, 16, 16, 8, 12, 4, s);
        // tail: the modern robe, 3x5x2 at (0, 16); legacy 6x10x4 at (32, 0)
        box(vex, 0, 16, 3, 5, 2, sheet, 32, 0, 6, 10, 4, s);
        // arms: the modern right one, 2x4x2 at (23, 0); legacy 4x12x4 at (40, 16) for both
        box(vex, 23, 0, 2, 4, 2, sheet, 40, 16, 4, 12, 4, s);
        // wing: modern plane 8x5 (16, 22) with its root at the right, legacy 20x12x1 at (0, 32): front (1, 33), back (22, 33) the other way round
        scale(vex, 16, 22, 8, 5, sheet, 1, 33, 20, 12, s);
        scale(vex, 16, 22, 8, 5, sheet, 22, 33, 20, 12, s);
        for (int y = 33 * s; y < 45 * s; y++) {
            for (int x = 0; x < 10 * s; x++) {
                int left = 22 * s + x, right = 42 * s - 1 - x, kept = sheet.getPixelRGBA(left, y);
                sheet.setPixelRGBA(left, y, sheet.getPixelRGBA(right, y));
                sheet.setPixelRGBA(right, y, kept);
            }
        }
        return sheet;
    }

    private static boolean emptyFrom(NativeImage image, int row) {
        for (int y = row; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) if (image.getPixelRGBA(x, y) >>> 24 != 0) return false;
        return true;
    }

    /** Maps the six faces of a model box (vanilla box UV layout) of one sheet onto the faces of a box of other dimensions on another, scaled. */
    private static void box(NativeImage from, int fu, int fv, int fw, int fh, int fd, NativeImage to, int tu, int tv, int tw, int th, int td, int s) {
        scale(from, fu + fd, fv, fw, fd, to, tu + td, tv, tw, td, s);                       // top
        scale(from, fu + fd + fw, fv, fw, fd, to, tu + td + tw, tv, tw, td, s);             // bottom
        scale(from, fu, fv + fd, fd, fh, to, tu, tv + td, td, th, s);                       // right
        scale(from, fu + fd, fv + fd, fw, fh, to, tu + td, tv + td, tw, th, s);             // front
        scale(from, fu + fd + fw, fv + fd, fd, fh, to, tu + td + tw, tv + td, td, th, s);   // left
        scale(from, fu + 2 * fd + fw, fv + fd, fw, fh, to, tu + 2 * td + tw, tv + td, tw, th, s); // back
    }

    /** Nearest-neighbour copy of a rectangle (in 1x texture pixels, times the scale s) into a rectangle of another size. */
    private static void scale(NativeImage from, int fx, int fy, int fw, int fh, NativeImage to, int tx, int ty, int tw, int th, int s) {
        for (int y = 0; y < th * s; y++) {
            for (int x = 0; x < tw * s; x++) {
                int sx = fx * s + x * fw / tw, sy = fy * s + y * fh / th, dx = tx * s + x, dy = ty * s + y;
                if (sx < from.getWidth() && sy < from.getHeight() && dx < to.getWidth() && dy < to.getHeight()) to.setPixelRGBA(dx, dy, from.getPixelRGBA(sx, sy));
            }
        }
    }

    private static final ResourceLocation STEVE_WIDE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX_SLIM = ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    public static final ResourceLocation STEVE_32 = ResourceLocation.withDefaultNamespace("textures/entity/legacy/steve_32.png");
    public static final ResourceLocation ALEX_32 = ResourceLocation.withDefaultNamespace("textures/entity/legacy/alex_32.png");

    /** Legacy 64x32 Steve skin cropped from the modern 64x64 wide skin so 1.7.10 {@code ModelBiped} UVs align. */
    public static ResourceLocation steve() {
        ComposedSheets.ensure(STEVE_32, () -> cropTopHalf(STEVE_WIDE));
        return STEVE_32;
    }

    /** Legacy 64x32 Alex skin cropped from the modern 64x64 slim skin so 1.7.10 {@code ModelBiped} UVs align. */
    public static ResourceLocation alex() {
        ComposedSheets.ensure(ALEX_32, () -> cropTopHalf(ALEX_SLIM));
        return ALEX_32;
    }

    private static NativeImage cropTopHalf(ResourceLocation source) throws java.io.IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResource(source);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open(); NativeImage src = NativeImage.read(in)) {
            int s = Math.max(1, src.getWidth() / 64);
            int targetHeight = Math.min(32 * s, src.getHeight());
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 64 * s, 32 * s, true);
            copy(src, sheet, 0, 0, 0, 0, 64, targetHeight / s, s);
            return sheet;
        }
    }

    private static void copy(NativeImage from, NativeImage to, int fx, int fy, int tx, int ty, int w, int h, int s) {
        for (int y = 0; y < h * s; y++) {
            for (int x = 0; x < w * s; x++) {
                int sx = fx * s + x, sy = fy * s + y, dx = tx * s + x, dy = ty * s + y;
                if (sx < from.getWidth() && sy < from.getHeight() && dx < to.getWidth() && dy < to.getHeight()) to.setPixelRGBA(dx, dy, from.getPixelRGBA(sx, sy));
            }
        }
    }
}
