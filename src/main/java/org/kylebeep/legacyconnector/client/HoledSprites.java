package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies of the block atlas's sprites with faint texels ({@link FaintCutout}) in which those texels are empty. A face drawn with the copy has its holes
 * whatever limit the renderer has: Sodium and Iris discard cut out terrain up to a tenth in every cutout layer, and a shader pack may not look at the
 * vertex's alpha at all. A copy, since the sprite is shared with blocks that blend it (stained glass).
 */
public final class HoledSprites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Render");
    private static final String NAMESPACE = "legacyconnector", PREFIX = "holed/";
    /** The sprites that got a copy in the last stitch of the block atlas. */
    private static volatile Set<Identifier> copied = Set.of();

    private HoledSprites() {}

    /** The sprites to stitch: with the copies, when it is the block atlas and a legacy mod is there. */
    public static List<SpriteContents> withCopies(Identifier atlas, List<SpriteContents> contents) {
        if (!TextureAtlas.LOCATION_BLOCKS.equals(atlas) || FaintCutout.idle()) return contents;
        return withCopies(contents, HoledSprites::ofLegacyBlocks);
    }

    static List<SpriteContents> withCopies(List<SpriteContents> contents, Predicate<Identifier> wanted) {
        List<SpriteContents> out = new ArrayList<>(contents);
        Set<Identifier> names = new TreeSet<>();
        for (SpriteContents sprite : contents) {
            // a subclass draws itself: its copy would stand still
            if (sprite.getClass() != SpriteContents.class || !wanted.test(sprite.name())) continue;
            try {
                NativeImage image = sprite.getOriginalImage();
                if (!FaintCutout.faint(image.getWidth(), image.getHeight(), image::getPixelABGR)) continue;
                out.add(new SpriteContents(copyName(sprite.name()), new FrameSize(sprite.width(), sprite.height()), holed(image), sprite.metadata()));
                names.add(sprite.name());
            } catch (RuntimeException e) {
                LOG.warn("No copy with holes of the sprite {}: {}", sprite.name(), e.toString());
            }
        }
        copied = names;
        if (!names.isEmpty()) LOG.info("{} of {} block textures have a copy without their faint texels", names.size(), contents.size());
        return names.isEmpty() ? contents : out;
    }

    /** Not the textures of native mods: legacy blocks do not use them, and each copy costs room in the atlas. */
    static boolean ofLegacyBlocks(Identifier name) {
        String namespace = name.getNamespace();
        ModList mods = ModList.get();
        return namespace.equals("minecraft") || mods == null || !mods.isLoaded(namespace) || LegacyMods.find(namespace) != null || FaintCutout.inPlaceHalfAlpha(namespace);
    }

    static Identifier copyName(Identifier name) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, PREFIX + name.getNamespace() + "/" + name.getPath());
    }

    /** The image with no texel left that the old limit discarded; their colour stays, for the smaller versions of the texture. */
    private static NativeImage holed(NativeImage image) {
        NativeImage out = new NativeImage(image.getWidth(), image.getHeight(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int colour = image.getPixelABGR(x, y);
                out.setPixelABGR(x, y, colour >>> 24 <= FaintCutout.HALF ? colour & 0xFFFFFF : colour);
            }
        }
        return out;
    }

    /** A sprite of the atlas and its copy. */
    record Pair(TextureAtlasSprite sprite, TextureAtlasSprite copy) {
        /** The face with the copy in place of the sprite; null when it shows more of the atlas than the sprite, or only touches its far edge. */
        BakedQuad swap(BakedQuad quad) {
            int[] data = quad.getVertices().clone();
            float middleU = 0F, middleV = 0F;
            for (int i = 0; i < 4; i++) {
                float u = Float.intBitsToFloat(data[i * 8 + 4]), v = Float.intBitsToFloat(data[i * 8 + 5]);
                if (!inside(u, sprite.getU0(), sprite.getU1()) || !inside(v, sprite.getV0(), sprite.getV1())) return null;
                middleU += u / 4F;
                middleV += v / 4F;
                data[i * 8 + 4] = Float.floatToRawIntBits(u - sprite.getU0() + copy.getU0());
                data[i * 8 + 5] = Float.floatToRawIntBits(v - sprite.getV0() + copy.getV0());
            }
            // a point on the far edge shows the next sprite's texel
            if (middleU >= sprite.getU1() || middleV >= sprite.getV1()) return null;
            return new BakedQuad(data, quad.materialInfo().tintIndex(), quad.direction(), copy, quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion());
        }

        private static boolean inside(float at, float from, float to) {
            float slack = (to - from) / 1000F;
            return at >= from - slack && at <= to + slack;
        }
    }

    /** The copies of the last stitch by the name of their sprite. Only names that were stitched are asked for: the getter reports the others as missing. */
    static Map<Identifier, Pair> pairs(Function<SpriteId, TextureAtlasSprite> atlas) {
        Map<Identifier, Pair> out = new HashMap<>();
        for (Identifier name : copied) {
            out.put(name, new Pair(atlas.apply(new SpriteId(TextureAtlas.LOCATION_BLOCKS, name)), atlas.apply(new SpriteId(TextureAtlas.LOCATION_BLOCKS, copyName(name)))));
        }
        return out;
    }
}
