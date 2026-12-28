package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Forge 36's {@code ItemTextureQuadConverter} (removed in Forge 41): quads covering the visible pixels of a template sprite, textured with another sprite
 * (bucket fluid overlays, masked layers). Rows or columns of pixels become one quad each, whichever gives fewer quads; the quads are built with
 * NeoForge's quad baker. A pixel counts as visible when its alpha is above 10% (Forge 36's test).
 */
public final class ItemTextureQuadConverter1165 {
    private ItemTextureQuadConverter1165() {}

    public static List<BakedQuad> convertTexture(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z, Direction facing,
            int color, int tint) {
        return convertTexture(transform, template, sprite, z, facing, color, tint, 0);
    }

    public static List<BakedQuad> convertTexture(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z, Direction facing,
            int color, int tint, int luminosity) {
        List<BakedQuad> horizontal = convertTextureHorizontal(transform, template, sprite, z, facing, color, tint, luminosity);
        List<BakedQuad> vertical = convertTextureVertical(transform, template, sprite, z, facing, color, tint, luminosity);
        return horizontal.size() <= vertical.size() ? horizontal : vertical;
    }

    public static List<BakedQuad> convertTextureHorizontal(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z,
            Direction facing, int color, int tint) {
        return convertTextureHorizontal(transform, template, sprite, z, facing, color, tint, 0);
    }

    /** Rows of visible pixels; identical rows below are merged into one taller quad. */
    public static List<BakedQuad> convertTextureHorizontal(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z,
            Direction facing, int color, int tint, int luminosity) {
        List<BakedQuad> quads = new ArrayList<>();
        SpriteContents contents = template.contents();
        int w = contents.width(), h = contents.height();
        if (w <= 0 || h <= 0) return quads;
        float wScale = 16.0F / w, hScale = 16.0F / h;
        int y = 0;
        while (y < h) {
            int endY = y + 1;
            while (endY < h && sameRow(contents, w, y, endY)) endY++;
            int start = -1;
            for (int x = 0; x <= w; x++) {
                boolean visible = x < w && isVisible(contents, x, y);
                if (start < 0 && visible) {
                    start = x;
                } else if (start >= 0 && !visible) {
                    quads.add(genQuad(transform, start * wScale, y * hScale, x * wScale, endY * hScale, z, sprite, facing, color, tint, luminosity));
                    start = -1;
                }
            }
            y = endY;
        }
        return quads;
    }

    public static List<BakedQuad> convertTextureVertical(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z,
            Direction facing, int color, int tint) {
        return convertTextureVertical(transform, template, sprite, z, facing, color, tint, 0);
    }

    /** Columns of visible pixels; identical columns to the right are merged into one wider quad. */
    public static List<BakedQuad> convertTextureVertical(Transformation transform, TextureAtlasSprite template, TextureAtlasSprite sprite, float z,
            Direction facing, int color, int tint, int luminosity) {
        List<BakedQuad> quads = new ArrayList<>();
        SpriteContents contents = template.contents();
        int w = contents.width(), h = contents.height();
        if (w <= 0 || h <= 0) return quads;
        float wScale = 16.0F / w, hScale = 16.0F / h;
        int x = 0;
        while (x < w) {
            int endX = x + 1;
            while (endX < w && sameColumn(contents, h, x, endX)) endX++;
            int start = -1;
            for (int y = 0; y <= h; y++) {
                boolean visible = y < h && isVisible(contents, x, y);
                if (start < 0 && visible) {
                    start = y;
                } else if (start >= 0 && !visible) {
                    quads.add(genQuad(transform, x * wScale, start * hScale, endX * wScale, y * hScale, z, sprite, facing, color, tint, luminosity));
                    start = -1;
                }
            }
            x = endX;
        }
        return quads;
    }

    private static boolean sameRow(SpriteContents contents, int w, int a, int b) {
        for (int i = 0; i < w; i++) if (isVisible(contents, i, a) != isVisible(contents, i, b)) return false;
        return true;
    }

    private static boolean sameColumn(SpriteContents contents, int h, int a, int b) {
        for (int i = 0; i < h; i++) if (isVisible(contents, a, i) != isVisible(contents, b, i)) return false;
        return true;
    }

    private static boolean isVisible(SpriteContents contents, int x, int y) {
        try {
            int abgr = contents.getOriginalImage().getPixelABGR(x, y);
            return (abgr >>> 24 & 255) / 255.0F > 0.1F;
        } catch (RuntimeException e) {
            return !contents.isTransparent(0, x, y);
        }
    }

    public static BakedQuad genQuad(Transformation transform, float x1, float y1, float x2, float y2, float z, TextureAtlasSprite sprite, Direction facing,
            int color, int tint) {
        return genQuad(transform, x1, y1, x2, y2, z, sprite, facing, color, tint, 0);
    }

    /** One quad from (x1, y1) to (x2, y2) in sprite pixels (0 to 16, y down), at depth z, textured with the same area of the sprite. */
    public static BakedQuad genQuad(Transformation transform, float x1, float y1, float x2, float y2, float z, TextureAtlasSprite sprite, Direction facing,
            int color, int tint, int luminosity) {
        float u1 = sprite.getU(x1 / 16.0F);
        float v1 = sprite.getV(y1 / 16.0F);
        float u2 = sprite.getU(x2 / 16.0F);
        float v2 = sprite.getV(y2 / 16.0F);
        x1 /= 16.0F;
        y1 /= 16.0F;
        x2 /= 16.0F;
        y2 /= 16.0F;
        float tmp = y1;
        y1 = 1.0F - y2;
        y2 = 1.0F - tmp;
        return putQuad(transform, facing, sprite, color, tint, luminosity, x1, y1, x2, y2, z, u1, v1, u2, v2);
    }

    private static BakedQuad putQuad(Transformation transform, Direction side, TextureAtlasSprite sprite, int color, int tint, int luminosity, float x1, float y1,
            float x2, float y2, float z, float u1, float v1, float u2, float v2) {
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setTintIndex(tint);
        baker.setDirection(side);
        baker.setSprite(sprite);
        baker.setShade(luminosity == 0);
        if (side == Direction.SOUTH) {
            putVertex(baker, transform, side, x1, y1, z, u1, v2, color, luminosity);
            putVertex(baker, transform, side, x2, y1, z, u2, v2, color, luminosity);
            putVertex(baker, transform, side, x2, y2, z, u2, v1, color, luminosity);
            putVertex(baker, transform, side, x1, y2, z, u1, v1, color, luminosity);
        } else {
            putVertex(baker, transform, side, x1, y1, z, u1, v2, color, luminosity);
            putVertex(baker, transform, side, x1, y2, z, u1, v1, color, luminosity);
            putVertex(baker, transform, side, x2, y2, z, u2, v1, color, luminosity);
            putVertex(baker, transform, side, x2, y1, z, u2, v2, color, luminosity);
        }
        return baker.bakeQuad();
    }

    private static void putVertex(QuadBakingVertexConsumer baker, Transformation transform, Direction side, float x, float y, float z, float u, float v, int color,
            int luminosity) {
        Vector4f position = new Vector4f(x, y, z, 1.0F);
        Vector3f normal = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
        if (transform != null && !transform.isIdentity()) {
            transform.transformPosition(position);
            transform.transformNormal(normal);
        }
        int light = luminosity << 4;
        baker.addVertex(position.x(), position.y(), position.z())
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24 & 255)
                .setUv(u, v)
                .setUv2(light, light)
                .setNormal(normal.x(), normal.y(), normal.z());
    }
}
