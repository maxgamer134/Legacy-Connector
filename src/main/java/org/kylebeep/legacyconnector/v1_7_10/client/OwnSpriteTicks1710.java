package org.kylebeep.legacyconnector.v1_7_10.client;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureUtil;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.kylebeep.legacyconnector.client.OwnSpriteUploads;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Icons whose class redraws them itself each tick ({@code TextureAtlasSprite.updateAnimation}): a compass or clock of a mod's own that picks the frame,
 * a picture made while the game runs. The game plays a sprite's frames one after the other, so it leaves such a sprite alone; the class is asked after
 * the game's own animations, with the atlas bound, as 1.7.10's {@code TextureMap.updateAnimations} did. For 1.12.2: {@code OwnSpriteTicks1122}.
 */
public final class OwnSpriteTicks1710 {
    private OwnSpriteTicks1710() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Sprites");
    private static final Set<String> NAMES = ConcurrentHashMap.newKeySet();
    /** The sprites that are asked; the atlas they are drawn into may hold smaller pictures of each, which are made before the first tick. */
    private static final List<TextureAtlasSprite> TICKED = new CopyOnWriteArrayList<>();
    private static boolean needsMipmaps;
    /** Sprites whose frames come from a file: read again with each atlas, the resource packs may be others. */
    private static final Set<TextureAtlasSprite> FROM_FILE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "updateAnimation")) return true;
            }
            return false;
        }
    };

    /** A sprite object of a mod was registered under its modern id. */
    public static void registered(TextureAtlasSprite sprite) {
        if (OWN.get(sprite.getClass())) NAMES.add(sprite.mcc$modernName());
    }

    /** Whether the game must not animate this sprite of the block atlas. */
    public static boolean ownsTicks(net.minecraft.resources.ResourceLocation atlas, net.minecraft.resources.ResourceLocation sprite) {
        return !NAMES.isEmpty() && TextureAtlas.LOCATION_BLOCKS.equals(atlas) && NAMES.contains(sprite.toString());
    }

    /** The atlas stands: the sprites get their frames and their place in it, and those with an animation are asked from now on. */
    public static void stitched(TextureMap... maps) {
        TICKED.clear();
        OwnSpriteUploads.clear();
        if (NAMES.isEmpty()) return;
        for (TextureMap map : maps) {
            if (map == null) continue;
            for (var entry : map.mcc$sprites().entrySet()) {
                TextureAtlasSprite sprite = entry.getValue();
                if (!OWN.get(sprite.getClass())) continue;
                try {
                    if (sprite.getFrameCount() == 0 || FROM_FILE.contains(sprite)) {
                        load(sprite, entry.getKey(), map.mcc$basePath(), LegacyResources.manager());
                        FROM_FILE.add(sprite);
                    }
                    sprite.mcc$initFromAtlas();
                    if (!sprite.hasAnimationMetadata()) continue;
                    sprite.mcc$ownTicks = true;
                    TICKED.add(sprite);
                } catch (IOException | RuntimeException | LinkageError e) {
                    LOG.warn("The icon {} redraws itself, but its frames could not be loaded: {}", entry.getKey(), e.toString());
                }
            }
        }
        needsMipmaps = !TICKED.isEmpty();
    }

    /** The picture and animation of an icon, given to its class as 1.7.10's {@code TextureMap.loadTextureAtlas} did. */
    static void load(TextureAtlasSprite sprite, String name, String basePath, IResourceManager resources) throws IOException {
        ResourceLocation icon = new ResourceLocation(name);
        IResource file = resources.getResource(new ResourceLocation(icon.getResourceDomain(), basePath + "/" + icon.getResourcePath() + ".png"));
        BufferedImage image;
        try (InputStream in = file.getInputStream()) {
            image = javax.imageio.ImageIO.read(in);
        }
        if (image == null) throw new IOException("no picture");
        sprite.loadSprite(new BufferedImage[] {image}, (AnimationMetadataSection) file.getMetadata("animation"), false);
    }

    /** After the game's own animations of an atlas; {@code mipLevel}: how many smaller pictures it holds of each sprite. */
    public static void tick(TextureAtlas atlas, int mipLevel) {
        if (TICKED.isEmpty() || !TextureAtlas.LOCATION_BLOCKS.equals(atlas.location())) return;
        boolean first = needsMipmaps;
        needsMipmaps = false;
        for (TextureAtlasSprite sprite : TICKED) {
            atlas.bind(); // anew for each: a sprite may have bound something else
            RenderContext.mcc$boundById(atlas.getId()); // for a class that uploads through GL11 itself
            var sight = OwnSpriteUploads.sight(sprite, atlas, () -> net.minecraft.resources.ResourceLocation.tryParse(sprite.mcc$modernName()));
            OwnSpriteUploads.tick(sprite, sight, sprite.getIconWidth0(), sprite.getIconHeight0(), sprite.getOriginX(), sprite.getOriginY(),
                    () -> tick(sprite, first ? mipLevel : -1),
                    p -> TextureUtil.uploadTextureMipmap(p.levels(), p.width(), p.height(), p.x(), p.y(), false, false));
        }
    }

    /** {@code mipLevel} below 0: the smaller pictures are there already. */
    static void tick(TextureAtlasSprite sprite, int mipLevel) {
        try {
            if (mipLevel >= 0) sprite.generateMipmaps(mipLevel);
            sprite.updateAnimation();
        } catch (RuntimeException | LinkageError e) {
            TICKED.remove(sprite);
            LOG.warn("The icon {} failed to redraw itself and stands still from now on", sprite.getIconName(), e);
        }
    }

    /** The one resource manager legacy code reads through, apart so that this class loads without a client. */
    private static final class LegacyResources {
        static IResourceManager manager() {
            return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getResourceManager();
        }
    }
}
