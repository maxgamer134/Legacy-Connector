package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.gui.GuiMetadataSection;
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

/**
 * An old GUI sheet put together from today's sprites. Its places are those of the game's own size; with a resource pack of a higher resolution the
 * whole sheet grows by that factor, as such a pack's own sheet did, and sprites the pack leaves alone are scaled up with it.
 */
public final class SheetArt {
    private static final int LARGEST = 4096;

    /**
     * A sprite, the size of its first frame, its place, the size the game itself gives it and how much of that is copied; {@code area}, if there is one, is the
     * part of the picture (x, y, width, height) that is spread over the copied size.
     */
    private record Part(NativeImage image, GuiSpriteScaling scaling, int frameWidth, int frameHeight, int x, int y, int width, int height, int copyWidth, int copyHeight, int[] area) {}

    /** Work on the finished sheet, all lengths times {@code scale}. */
    public interface Finish {
        void apply(NativeImage sheet, int scale);
    }

    private final List<Part> parts = new ArrayList<>();
    private final List<Finish> finishes = new ArrayList<>();
    private int scale = 1;
    /** Before the game has its packs the client jar's own art is taken. */
    private boolean early;

    private SheetArt() {}

    /** The sheet, the caller's to close; null when fewer than {@code least} sprites were found. */
    public static NativeImage compose(int width, int height, int least, Consumer<SheetArt> places) {
        return compose(width, height, least, places, new SheetArt());
    }

    /** The sheet with whatever is found, also before the game has its packs. */
    public static NativeImage composeEarly(int width, int height, Consumer<SheetArt> places) {
        SheetArt art = new SheetArt();
        art.early = true;
        return compose(width, height, 0, places, art);
    }

    private static NativeImage compose(int width, int height, int least, Consumer<SheetArt> places, SheetArt art) {
        try {
            places.accept(art);
            if (art.parts.size() < least) return null;
            art.scale = Math.max(1, Math.min(art.scale, LARGEST / Math.max(width, height)));
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, width * art.scale, height * art.scale, true);
            for (Part part : art.parts) art.draw(sheet, part);
            for (Finish finish : art.finishes) finish.apply(sheet, art.scale);
            return sheet;
        } finally {
            for (Part part : art.parts) part.image.close();
        }
    }

    /** A sprite ({@code textures/gui/sprites/<name>.png}) at a place of the sheet; one this version of the game does not have leaves it empty. */
    public void put(String sprite, int x, int y) {
        put(sprite, x, y, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    /** {@link #put(String, int, int)}, no more than {@code maxWidth} x {@code maxHeight} of it. */
    public void put(String sprite, int x, int y, int maxWidth, int maxHeight) {
        put(file(sprite), x, y, maxWidth, maxHeight, null);
    }

    /** The same for a texture that is no sprite ({@code textures/....png}). */
    public void putTexture(String path, int x, int y) {
        put(ResourceLocation.withDefaultNamespace(path), x, y, Integer.MAX_VALUE, Integer.MAX_VALUE, null);
    }

    /** A part of such a texture, spread over {@code toWidth} x {@code toHeight}; with a {@code width} and {@code height} of 0 the colour of that one pixel. */
    public void putArea(String path, int fromX, int fromY, int width, int height, int x, int y, int toWidth, int toHeight) {
        put(ResourceLocation.withDefaultNamespace(path), x, y, toWidth, toHeight, new int[] {fromX, fromY, width, height});
    }

    private void put(ResourceLocation file, int x, int y, int maxWidth, int maxHeight, int[] area) {
        var resource = Minecraft.getInstance().getResourceManager() == null ? null : Minecraft.getInstance().getResourceManager().getResource(file).orElse(null);
        NativeImage image = null;
        if (resource != null) try (InputStream in = resource.open()) {
            image = NativeImage.read(in);
        } catch (IOException | RuntimeException e) {
            // a damaged file: as one that is not there
        }
        GuiSpriteScaling scaling = GuiSpriteScaling.DEFAULT;
        int frameWidth = 0, frameHeight = 0;
        if (image != null) {
            frameWidth = image.getWidth();
            frameHeight = image.getHeight();
            try {
                // as the game's own sheet of sprites reads them: only an animation is a strip of frames
                var animation = resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(null);
                if (animation != null) {
                    var frame = animation.calculateFrameSize(frameWidth, frameHeight);
                    frameWidth = Math.clamp(frame.width(), 1, frameWidth);
                    frameHeight = Math.clamp(frame.height(), 1, frameHeight);
                }
                scaling = resource.metadata().getSection(GuiMetadataSection.TYPE).orElse(GuiMetadataSection.DEFAULT).scaling();
            } catch (IOException | RuntimeException e) {
                // drawn whole
            }
        } else if (early) {
            try (InputStream in = Minecraft.class.getResourceAsStream("/assets/" + file.getNamespace() + "/" + file.getPath())) {
                if (in != null) image = NativeImage.read(in);
            } catch (IOException | RuntimeException e) {
                return;
            }
            if (image != null) {
                frameWidth = image.getWidth();
                frameHeight = image.getHeight();
            }
        }
        if (image == null) return;
        int[] size = size(file, image);
        parts.add(new Part(image, scaling, frameWidth, frameHeight, x, y, size[0], size[1],
                area != null ? maxWidth : Math.min(size[0], maxWidth), area != null ? maxHeight : Math.min(size[1], maxHeight), area));
        int unit = switch (scaling) {
            case GuiSpriteScaling.NineSlice nine -> nine.width();
            case GuiSpriteScaling.Tile tile -> tile.width();
            default -> size[0];
        };
        scale = Math.max(scale, (frameWidth + unit - 1) / unit);
    }

    public void then(Finish finish) {
        finishes.add(finish);
    }

    private void draw(NativeImage sheet, Part p) {
        for (int y = 0; y < p.copyHeight * scale && p.y * scale + y < sheet.getHeight(); y++) {
            for (int x = 0; x < p.copyWidth * scale && p.x * scale + x < sheet.getWidth(); x++) {
                sheet.setPixelRGBA(p.x * scale + x, p.y * scale + y, p.image.getPixelRGBA(from(p, true, x), from(p, false, y)));
            }
        }
    }

    /** The column ({@code across}) or row of the sprite that is drawn at {@code at} of its place, as {@code GuiGraphics.blitSprite} spreads it. */
    private int from(Part p, boolean across, int at) {
        int size = (across ? p.width : p.height) * scale, frame = across ? p.frameWidth : p.frameHeight;
        if (p.area != null) {
            long to = (long) (across ? p.copyWidth : p.copyHeight) * scale;
            long unit = p.area[across ? 0 : 1] * to + (long) at * p.area[across ? 2 : 3]; // of the own size, times "to"
            return (int) Math.min(frame - 1, unit * frame / (to * (across ? p.width : p.height)));
        }
        switch (p.scaling) {
            case GuiSpriteScaling.NineSlice nine -> {
                var border = nine.border();
                int whole = (across ? nine.width() : nine.height()) * scale;
                int first = Math.min((across ? border.left() : border.top()) * scale, size / 2), last = Math.min((across ? border.right() : border.bottom()) * scale, size / 2);
                if (size != whole) {
                    if (at >= size - last) at += whole - size;
                    else if (at >= first) at = first + (at - first) % Math.max(1, whole - first - last);
                }
                size = whole;
            }
            case GuiSpriteScaling.Tile tile -> {
                size = (across ? tile.width() : tile.height()) * scale;
                at %= size;
            }
            default -> { }
        }
        return Math.min(frame - 1, at * frame / size);
    }

    /** The sprite as the chosen packs have it, or null. */
    public static NativeImage read(String sprite) {
        return image(bytes(file(sprite)));
    }

    /** The file of a texture that is no sprite as the chosen packs have it, or null. */
    public static byte[] textureBytes(String path) {
        return bytes(ResourceLocation.withDefaultNamespace(path));
    }

    private static byte[] bytes(ResourceLocation file) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open()) {
            return in.readAllBytes();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The picture in {@code png}, the caller's to close; null for none or a damaged one. */
    public static NativeImage image(byte[] png) {
        if (png == null) return null;
        try {
            return NativeImage.read(new java.io.ByteArrayInputStream(png));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** A texture ({@code textures/....png}) as the game itself ships it, whatever packs are chosen; the caller's to close, null for none. */
    public static NativeImage gamesOwn(String path) {
        var own = Minecraft.getInstance().getVanillaPackResources();
        var file = own == null ? null : own.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.withDefaultNamespace(path));
        if (file == null) return null;
        try (InputStream in = file.get()) {
            return NativeImage.read(in);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Whether a chosen pack brings the sprite, and that pack is the one the texture {@code path} comes from or lies above it. */
    public static boolean asHighAs(String sprite, String path) {
        var manager = Minecraft.getInstance().getResourceManager();
        var drawn = manager.getResource(file(sprite));
        var sheet = manager.getResource(ResourceLocation.withDefaultNamespace(path));
        var game = Minecraft.getInstance().getVanillaPackResources();
        if (drawn.isEmpty() || sheet.isEmpty() || game != null && drawn.get().sourcePackId().equals(game.packId())) return false;
        String its = drawn.get().sourcePackId(), other = sheet.get().sourcePackId();
        if (its.equals(other)) return true;
        return manager.listPacks().map(net.minecraft.server.packs.PackResources::packId).filter(id -> id.equals(its) || id.equals(other)) // the highest comes last
                .reduce((below, above) -> above).filter(its::equals).isPresent();
    }

    /** Width and height of the sprite in the game's own pack; those of {@code image} for one the game does not ship. */
    public static int[] size(String sprite, NativeImage image) {
        return size(file(sprite), image);
    }

    private static int[] size(ResourceLocation path, NativeImage image) {
        var own = Minecraft.getInstance().getVanillaPackResources();
        var file = own == null ? null : own.getResource(PackType.CLIENT_RESOURCES, path);
        if (file != null) {
            try (InputStream in = file.get(); NativeImage vanilla = NativeImage.read(in)) {
                return new int[] {vanilla.getWidth(), vanilla.getHeight()};
            } catch (IOException | RuntimeException e) {
                // its size in the pack below
            }
        }
        return new int[] {image.getWidth(), image.getHeight()};
    }

    /** {@code image} at {@code width} x {@code height}, nearest pixel; the caller's to close. */
    public static NativeImage scaled(NativeImage image, int width, int height) {
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, width, height, true);
        int frame = Math.min(image.getHeight(), Math.max(1, image.getWidth() * height / width));
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) out.setPixelRGBA(x, y, image.getPixelRGBA(x * image.getWidth() / width, y * frame / height));
        }
        return out;
    }

    private static ResourceLocation file(String sprite) {
        return ResourceLocation.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png");
    }
}
