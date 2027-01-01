package org.kylebeep.legacyconnector.v1_12_2.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sprites that make their own pixels (a mod's {@code TextureAtlasSprite} subclass with a custom loader: Tinkers' Construct's material colored
 * parts, mods that draw overlays on other sprites). 1.12 ran their {@code load} while it stitched the block atlas; the modern atlas reads texture
 * files, so each such sprite is loaded here, while the resources are built, and written as a texture file under the name of the sprite. The
 * sources it asks for through the sprite getter are read from their texture files, or generated first when they are custom sprites themselves.
 */
public final class CustomSprites1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Sprites1122");

    private CustomSprites1122() {}

    /** Generates the custom sprites registered with the block atlas and adds their texture files to the pack. */
    static void generate(Map<String, Supplier<byte[]>> out) {
        TextureMap map = TextureMap.mcc$blocks();
        IResourceManager manager = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
        if (MixedIn1122.in(TextureMap.class, "loadTextureAtlas", "loadTexture", "finishLoading")) madeByTheAtlas(map, manager, out);
        map.mcc$registerDependencies();
        Set<String> done = new HashSet<>();
        Set<String> read = new HashSet<>();
        int generated = 0;
        int levels = map.getMipmapLevels();
        org.kylebeep.legacyconnector.core.client.SmallPictures.clear();
        long start = System.nanoTime();
        for (TextureAtlasSprite sprite : map.mcc$registeredSprites()) {
            try {
                if (!sprite.hasCustomLoader(manager, fileLocation(sprite.getIconName()))) {
                    if (TAKES_PART.get(sprite.getClass()) && done.add(sprite.getIconName())) ownPicture(manager, sprite, levels, out);
                    continue;
                }
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (generateOne(map, manager, sprite, done, read, out, 0)) generated++;
        }
        if (generated > 0) LOG.info("Generated {} 1.12.2 sprite(s) that make their own pixels in {} ms", generated, (System.nanoTime() - start) / 1_000_000L);
    }

    /** Whether the sprite's class reads its file or makes its smaller pictures itself: then it is handed what 1.12.2 handed it. */
    private static final ClassValue<Boolean> TAKES_PART = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != TextureAtlasSprite.class; k = k.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "generateMipmaps", int.class)
                        || org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "loadSprite", legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.PngSizeInfo.class, boolean.class)
                        || org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "loadSpriteFrames", legacyconnector.v1_12_2.net.minecraft.client.resources.IResource.class, int.class)) return true;
            }
            return false;
        }
    };

    /**
     * What 1.12.2's atlas did with every sprite that has no custom loader: {@code loadSprite}, {@code loadSpriteFrames} and {@code generateMipmaps}. The modern
     * atlas does it for the sprites of the game's own class; one whose class takes part is asked here. What it made of the file is written to the pack, its
     * smaller pictures wait for the atlas ({@link org.kylebeep.legacyconnector.core.client.SmallPictures}).
     */
    static void ownPicture(IResourceManager manager, TextureAtlasSprite sprite, int levels, Map<String, Supplier<byte[]>> out) {
        ResourceLocation file = fileLocation(sprite.getIconName());
        try {
            var size = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.PngSizeInfo.makeFromResource(manager.getResource(file));
            BufferedImage picture;
            legacyconnector.v1_12_2.net.minecraft.client.resources.data.AnimationMetadataSection animation;
            sprite.mcc$pin(true);
            try (var resource = manager.getResource(file)) {
                animation = resource.getMetadata("animation");
                if (animation == null && size.pngWidth != size.pngHeight) return; // broken in 1.12.2, the missing picture
                sprite.loadSprite(size, animation != null);
                sprite.loadSpriteFrames(resource, levels + 1);
            }
            try (var in = manager.getResource(file).getInputStream()) {
                picture = javax.imageio.ImageIO.read(in);
            }
            int frames = sprite.getFrameCount(), w = sprite.getIconWidth(), h = sprite.getIconHeight();
            if (frames <= 0 || w <= 0 || h <= 0) return;
            int most = Math.min(levels, Integer.numberOfTrailingZeros(w | h)); // no more than its size allows
            sprite.generateMipmaps(most);
            frames = sprite.getFrameCount();
            int[] first = strip(sprite, frames, 0, w * h);
            if (first == null) return;
            net.minecraft.resources.ResourceLocation modern = Sprites1122.modernName(sprite.getIconName());
            if (picture == null || picture.getWidth() != w || picture.getHeight() != h * frames || !java.util.Arrays.equals(first, picture.getRGB(0, 0, w, h * frames, null, 0, w))) {
                BufferedImage image = new BufferedImage(w, h * frames, BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, w, h * frames, first, 0, w);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                javax.imageio.ImageIO.write(image, "png", bytes);
                byte[] png = bytes.toByteArray();
                String base = "assets/" + modern.getNamespace() + "/textures/" + modern.getPath() + ".png";
                out.put(base, () -> png);
                if (animation != null) {
                    byte[] meta = describe(animation).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    out.put(base + ".mcmeta", () -> meta);
                }
            }
            int[][] small = new int[most + 1][];
            for (int level = 1; level <= most; level++) small[level] = strip(sprite, frames, level, (w >> level) * (h >> level));
            org.kylebeep.legacyconnector.core.client.SmallPictures.keep(modern, w, h * frames, small);
        } catch (java.io.IOException e) {
            LOG.debug("The sprite {} has no file of its own: {}", sprite.getIconName(), e.toString());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The sprite {} could not load its picture", sprite.getIconName(), e);
        }
    }

    /** The sprites mods make in the loading of the atlas itself. */
    private static void madeByTheAtlas(TextureMap map, IResourceManager manager, Map<String, Supplier<byte[]>> out) {
        long start = System.nanoTime();
        java.util.List<TextureAtlasSprite> made;
        try {
            made = map.mcc$trial(manager, pictures());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The code a mod put into the loading of the block atlas failed: its sprites show their files", e);
            return;
        }
        int written = 0;
        for (TextureAtlasSprite sprite : made) {
            try {
                sprite.mcc$pin(true);
                int frames = sprite.getFrameCount(), w = sprite.getIconWidth(), h = sprite.getIconHeight();
                int[] pixels = frames <= 0 || w <= 0 || h <= 0 ? null : strip(sprite, frames, 0, w * h);
                if (pixels == null) continue;
                BufferedImage image = new BufferedImage(w, h * frames, BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, w, h * frames, pixels, 0, w);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                javax.imageio.ImageIO.write(image, "png", bytes);
                byte[] png = bytes.toByteArray();
                var modern = Sprites1122.modernName(sprite.getIconName());
                String file = "assets/" + modern.getNamespace() + "/textures/" + modern.getPath() + ".png";
                out.put(file, () -> png);
                // the size of a frame is said in any case: a picture that is not square is one frame, and the file it stands for may have had another animation
                byte[] meta = ("{\"animation\":{\"width\":" + w + ",\"height\":" + h + "}}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.put(file + ".mcmeta", () -> meta);
                written++;
            } catch (java.io.IOException | RuntimeException | LinkageError e) {
                LOG.warn("The sprite {} a mod made for the block atlas could not be written", sprite.getIconName(), e);
            }
        }
        LOG.info("{} sprite(s) made in the loading of the 1.12.2 block atlas, {} written, in {} ms", made.size(), written, (System.nanoTime() - start) / 1_000_000L);
    }

    /** The pictures 1.12.2's models could have registered: those of the mods' block and item folders. */
    private static Set<String> pictures() {
        Set<String> names = new HashSet<>();
        for (String namespace : CoremodSitesPictures1122.namespaces()) {
            for (String path : org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths(namespace)) {
                String name = CoremodSitesPictures1122.picture(path);
                if (name != null) names.add(namespace + ":" + name);
            }
        }
        for (String texture : org.kylebeep.legacyconnector.v1_12_2.Assets1122.MODEL_TEXTURES) names.add(texture);
        return names;
    }

    /** One level of all frames, one below the other; null when the sprite has no such level. */
    private static int[] strip(TextureAtlasSprite sprite, int frames, int level, int size) {
        int[] all = new int[size * frames];
        boolean any = false;
        for (int frame = 0; frame < frames; frame++) {
            int[][] data = sprite.getFrameTextureData(frame); // null: a frame of the file its animation leaves out
            if (data == null || data.length <= level || data[level] == null || data[level].length < size) continue;
            System.arraycopy(data[level], 0, all, frame * size, size);
            any = true;
        }
        return any ? all : null;
    }

    private static String describe(legacyconnector.v1_12_2.net.minecraft.client.resources.data.AnimationMetadataSection animation) {
        StringBuilder frames = new StringBuilder();
        for (int i = 0; i < animation.getFrameCount(); i++) {
            frames.append(i == 0 ? "" : ",").append("{\"index\":").append(animation.getFrameIndex(i)).append(",\"time\":").append(animation.getFrameTimeSingle(i)).append('}');
        }
        return "{\"animation\":{\"interpolate\":" + animation.isInterpolate() + ",\"frametime\":" + Math.max(1, animation.getFrameTime())
                + (frames.length() == 0 ? "" : ",\"frames\":[" + frames + "]") + "}}";
    }

    /**
     * What Forge 1.12 passed a custom loader as its location: the texture file of the sprite ({@code TextureMap.getResourceLocation}:
     * {@code domain:textures/<path>.png}), not the icon name. A sprite class that derives its source file from it (HBM's pellets, named
     * {@code items/x-variant}) reads the wrong file with the bare name.
     */
    private static ResourceLocation fileLocation(String iconName) {
        ResourceLocation id = new ResourceLocation(iconName);
        return new ResourceLocation(id.getNamespace(), "textures/" + id.getPath() + ".png");
    }

    private static boolean generateOne(TextureMap map, IResourceManager manager, TextureAtlasSprite sprite, Set<String> done, Set<String> read,
            Map<String, Supplier<byte[]>> out, int depth) {
        String name = sprite.getIconName();
        if (!done.add(name)) return false;
        if (depth > 8) return false;
        ResourceLocation location = fileLocation(name);
        sprite.mcc$pin(true);
        Function<ResourceLocation, TextureAtlasSprite> getter = source -> {
            String sourceName = source.toString();
            TextureAtlasSprite found = map.getTextureExtry(sourceName);
            if (found == null) {
                found = new TextureAtlasSprite(sourceName);
                found.mcc$loadFromFile(manager);
            } else if (found != sprite) {
                boolean custom;
                try {
                    custom = found.hasCustomLoader(manager, source);
                } catch (RuntimeException | LinkageError e) {
                    custom = false;
                }
                if (custom && !done.contains(sourceName)) generateOne(map, manager, found, done, read, out, depth + 1);
                // once per build from the file: the frames it may hold are those of the previous atlas
                else if (!custom && read.add(sourceName)) found.mcc$loadFromFile(manager);
            }
            return found;
        };
        try {
            if (sprite.load(manager, location, getter)) return false; // the default loading of the texture file
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("The sprite {} could not generate its pixels: {}", name, e.toString());
            return false;
        }
        try {
            int frames = sprite.getFrameCount();
            int width = sprite.getIconWidth();
            int height = sprite.getIconHeight();
            if (frames <= 0 || width <= 0 || height <= 0) return false;
            BufferedImage image = new BufferedImage(width, height * frames, BufferedImage.TYPE_INT_ARGB);
            for (int frame = 0; frame < frames; frame++) {
                int[][] data = sprite.getFrameTextureData(frame);
                if (data == null || data.length == 0 || data[0] == null || data[0].length < width * height) continue;
                image.setRGB(0, frame * height, width, height, data[0], 0, width);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", bytes);
            byte[] png = bytes.toByteArray();
            net.minecraft.resources.ResourceLocation modern = Sprites1122.modernName(name);
            String base = "assets/" + modern.getNamespace() + "/textures/" + modern.getPath();
            out.put(base + ".png", () -> png);
            if (frames > 1) {
                byte[] meta = "{\"animation\":{}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.put(base + ".png.mcmeta", () -> meta);
            }
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            LOG.debug("The sprite {} could not be written: {}", name, e.toString());
            return false;
        }
    }
}
