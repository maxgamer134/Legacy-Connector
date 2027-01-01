package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.core.client.FaceCorners;
import net.minecraft.util.Mth;

/** Converts captured legacy quads into baked quads (positions made relative to the block, atlas UVs kept). */
final class IsbrhQuads {
    private IsbrhQuads() {}

    private static final boolean DUMP = Flags.DUMP_QUADS.on();

    private static final java.util.Set<String> UNMAPPED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final ThreadLocal<RenderContext.Capture> LAST = new ThreadLocal<>();

    /** The description of the capture this thread baked last (read right after the bake, for the one-time log line). */
    static String describeLast() {
        RenderContext.Capture c = LAST.get();
        return c == null ? "no capture" : describe(c);
    }

    static List<BakedQuad> bake(RenderContext.Capture capture, int bx, int by, int bz, TextureAtlasSprite sprite) {
        return bake(capture, 0, capture.size(), bx, by, bz, sprite);
    }

    /** The quads {@code from} (inclusive) to {@code to} (exclusive) only: quads of several blocks in one capture. */
    static List<BakedQuad> bake(RenderContext.Capture capture, int from, int to, int bx, int by, int bz, TextureAtlasSprite sprite) {
        LAST.set(capture);
        List<BakedQuad> out = new ArrayList<>(to - from);
        for (int q = from; q < to; q++) {
            if (degenerate(capture, q)) continue;
            // 1.4.7: the renderer bound a sprite sheet image and its UVs are positions in that image; they go to the tile the pack cut from it
            TextureAtlasSprite quadSprite = sprite;
            float[] tile = null; // {column, row, tile sprite u0, u1, v0, v1}
            String sheet = capture.sheet(q);
            if (sheet != null) {
                if (UNMAPPED.add("sheet:" + sheet)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/ISBRH").info("A renderer draws quads with the 1.4.7 sheet {}", sheet);
                var whole = wholeSprite(sheet);
                if (whole != null) {
                    // a model texture (non-square image): UVs are fractions of the whole image, which the pack added to the atlas as one sprite
                    quadSprite = whole;
                    tile = new float[] {0, 0, whole.getU0(), whole.getU1(), whole.getV0(), whole.getV1(), 1};
                    sheet = null;
                }
            }
            if (sheet != null) {
                int index = sheetTileIndex(sheet, capture, q), col = index % 16, row = index / 16;
                var found = sheetTile(sheet, index);
                if (found != null) {
                    quadSprite = found;
                    tile = new float[] {col, row, found.getU0(), found.getU1(), found.getV0(), found.getV1()};
                } else if (org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.isCutSheet(sheet)) {
                    if (UNMAPPED.add(sheet + "#" + (row * 16 + col)))
                        org.slf4j.LoggerFactory.getLogger("LegacyConnector/ISBRH").info("1.4.7 sheet {} tile {} has no sprite; its quads are dropped", sheet, row * 16 + col);
                    continue; // an empty (fully transparent) tile of a cut sheet: nothing to draw
                }
            }
            if (tile == null) {
                // plain atlas coordinates: the quad's sprite is the one they lie in, not the block's particle icon
                float cu = 0, cv = 0;
                for (int i = 0; i < 4; i++) {
                    cu += (float) capture.get(q, i, 3) / 4;
                    cv += (float) capture.get(q, i, 4) / 4;
                }
                var own = org.kylebeep.legacyconnector.core.client.AtlasSprites.blockSpriteAt(cu, cv);
                if (own != null) quadSprite = own;
            }
            float n0 = capture.normal(q, 0), n1 = capture.normal(q, 1), n2 = capture.normal(q, 2);
            int[] data = new int[32];
            // A colour the renderer set (Thaumcraft's aspect tint on infused stone, a colorMultiplier) was the final colour in
            // 1.7.10. Uncoloured quads stay white and get modern shading and AO. A single colour on a face lying along an axis
            // had 1.7.10's face shade in it (0.5 down, 1 up, 0.8 north/south, 0.6 east/west): that is divided out and the
            // modern pipeline shades it again, with AO, as 1.7.10 did with smooth lighting on. Any other single colour keeps
            // its shade and gets AO; corners of different colours were lit by the renderer itself and are kept as drawn.
            boolean coloured = false;
            for (int i = 0; i < 4; i++) coloured |= capture.ownColor(q, i);
            Direction dir = Direction.getNearest(n0, n1, n2);
            long c0 = (long) capture.get(q, 0, 5);
            boolean uniform = coloured && c0 == (long) capture.get(q, 1, 5) && c0 == (long) capture.get(q, 2, 5) && c0 == (long) capture.get(q, 3, 5);
            float unshade = 1.0F;
            if (uniform && Math.abs(n0 * dir.getStepX() + n1 * dir.getStepY() + n2 * dir.getStepZ()) > 0.999F) {
                float shade = legacyShade(dir);
                int argb = (int) c0;
                float max = Math.max((argb >> 16 & 255), Math.max((argb >> 8 & 255), (argb & 255))) / 255.0F;
                if (max <= shade + 0.01F) unshade = 1.0F / shade;
            }
            int packedNormal = pack(n0, n1, n2);
            boolean inside = !capture.smooth(q);
            if (inside) {
                double[] at = new double[4];
                int axis = dir.getAxis().ordinal();
                for (int i = 0; i < 4; i++) at[i] = capture.get(q, i, axis) - (axis == 0 ? bx : axis == 1 ? by : bz);
                inside = !onItsSide(at, dir);
            }
            for (int i = 0; i < 4; i++) {
                int o = i * 8;
                long argb = (long) capture.get(q, i, 5);
                data[o] = Float.floatToRawIntBits((float) (capture.get(q, i, 0) - bx));
                data[o + 1] = Float.floatToRawIntBits((float) (capture.get(q, i, 1) - by));
                data[o + 2] = Float.floatToRawIntBits((float) (capture.get(q, i, 2) - bz));
                data[o + 3] = coloured ? abgr(unshade == 1.0F ? argb : scale((int) argb, unshade)) : 0xFFFFFFFF;
                float tu = (float) capture.get(q, i, 3), tv = (float) capture.get(q, i, 4);
                if (tile != null) {
                    boolean whole = tile.length > 6; // a model texture: the UVs are fractions of the whole sprite
                    float lu = Mth.clamp(whole ? tu : tu * 16.0F - tile[0], 0.0F, 1.0F), lv = Mth.clamp(whole ? tv : tv * 16.0F - tile[1], 0.0F, 1.0F);
                    tu = tile[2] + lu * (tile[3] - tile[2]);
                    tv = tile[4] + lv * (tile[5] - tile[4]);
                }
                data[o + 4] = Float.floatToRawIntBits(tu);
                data[o + 5] = Float.floatToRawIntBits(tv);
                data[o + 6] = emissive(capture, q, i, inside, !capture.smooth(q));
                data[o + 7] = packedNormal;
            }
            if (DUMP) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 4; i++) sb.append(String.format(" (%.2f,%.2f,%.2f uv %.3f,%.3f)", Float.intBitsToFloat(data[i * 8]), Float.intBitsToFloat(data[i * 8 + 1]),
                        Float.intBitsToFloat(data[i * 8 + 2]), Float.intBitsToFloat(data[i * 8 + 4]), Float.intBitsToFloat(data[i * 8 + 5])));
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/ISBRH").info("quad {} sheet {} sprite {} coloured {}{}", dir, sheet, quadSprite.contents().name(), coloured, sb);
            }
            // Ambient occlusion only on a standard block's faces, which 1.7.10 lit smoothly (Capture.smooth); faces a renderer drew itself
            // were lit flat (warded glass walls showed every block as a shaded square under AO)
            boolean ao = capture.smooth(q);
            // every face, not only the smoothly lit one: the corner a face starts at also says along which diagonal it is cut into triangles, and two
            // layers in one plane cut differently differ in depth by a rounding and flicker (the glowing part of ChromatiCraft's lighted logs)
            data = FaceCorners.inModernOrder(data, dir);
            if (!coloured) out.add(new BakedQuad(data, -1, dir, quadSprite, true, ao));
            else out.add(new BakedQuad(data, -1, dir, quadSprite, unshade != 1.0F, uniform && ao));
        }
        return out;
    }

    /**
     * The opaque faces of a translucent pass that have a see-through face drawn over them in the same plane (a base texture with a fading or
     * tinted one on top). 1.7.10 drew a block's faces in the order the renderer gave them; the modern translucent layer is sorted by distance,
     * where two faces in one plane may come out the other way round, and the upper one then hides the base. In the cut-out layer, drawn
     * before, the base is always there first and looks the same.
     */
    static List<BakedQuad> underlays(List<BakedQuad> quads, java.util.function.Predicate<TextureAtlasSprite> opaqueSprite) {
        List<BakedQuad> out = null;
        for (int i = 0; i < quads.size() - 1; i++) {
            BakedQuad base = quads.get(i);
            if (!opaqueColours(base)) continue;
            float plane = plane(base);
            for (int k = i + 1; k < quads.size(); k++) {
                BakedQuad over = quads.get(k);
                if (over.getDirection() != base.getDirection() || !(Math.abs(plane(over) - plane) < SAME_PLANE)) continue;
                if (opaqueColours(over) && opaqueSprite.test(over.getSprite())) continue;
                if (opaqueSprite.test(base.getSprite())) {
                    if (out == null) out = new ArrayList<>();
                    out.add(base);
                }
                break;
            }
        }
        return out == null ? List.of() : out;
    }

    /**
     * The faces of {@code quads} that lie in the plane of an earlier face of the same side (one of {@code below} or of these), pushed out by a
     * hair each, so that they stay over it. 1.7.10 drew a block's faces in the renderer's order and passed equal depths, and left fully
     * see-through texels out of the depth. Two faces in one plane with different corners (a connected glass's border, a little wider than the
     * streaks under it: MineFactory Reloaded's stained glass) differ in depth by a rounding here, and the translucent layer writes the depth of
     * its see-through texels too: the two flickered. The same list comes back when no face needs it.
     */
    static List<BakedQuad> stacked(List<BakedQuad> below, List<BakedQuad> quads) {
        if (quads.isEmpty() || below.size() + quads.size() < 2) return quads;
        List<float[]> seen = new ArrayList<>(below.size() + quads.size()); // side, plane, two in-plane extents, level
        for (BakedQuad quad : below) {
            float[] area = area(quad);
            if (area != null) seen.add(area);
        }
        List<BakedQuad> out = null;
        for (int q = 0; q < quads.size(); q++) {
            BakedQuad quad = quads.get(q);
            float[] area = area(quad);
            if (area == null) continue;
            for (float[] under : seen) {
                if (under[0] == area[0] && Math.abs(under[1] - area[1]) < COPLANAR && Math.min(under[3], area[3]) - Math.max(under[2], area[2]) > COPLANAR
                        && Math.min(under[5], area[5]) - Math.max(under[4], area[4]) > COPLANAR) area[6] = Math.max(area[6], Math.min(under[6] + 1, 8));
            }
            seen.add(area);
            if (area[6] == 0) continue;
            if (out == null) out = new ArrayList<>(quads);
            Direction dir = quad.getDirection();
            int axis = dir.getAxis().ordinal();
            int[] data = quad.getVertices().clone();
            for (int i = 0; i < 4; i++) data[i * 8 + axis] = Float.floatToRawIntBits(Float.intBitsToFloat(data[i * 8 + axis]) + dir.getAxisDirection().getStep() * area[6] * LIFT);
            out.set(q, new BakedQuad(data, quad.getTintIndex(), dir, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return out == null ? quads : out;
    }

    /** Faces this close along their axis are in one plane; a renderer's own offset (a thousandth or more) already orders its faces. */
    private static final float COPLANAR = 1.0E-4F;
    /** How far a face is pushed out for each one under it: more than the depth buffer confuses at a few dozen blocks, less than anyone sees. */
    private static final float LIFT = 4.0E-4F;

    /** {side, plane, min u, max u, min v, max v, 0} of a face lying flat along an axis; null for any other. */
    private static float[] area(BakedQuad quad) {
        int[] data = quad.getVertices();
        int axis = quad.getDirection().getAxis().ordinal();
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY}, max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) {
                float at = Float.intBitsToFloat(data[i * 8 + a]);
                min[a] = Math.min(min[a], at);
                max[a] = Math.max(max[a], at);
            }
        }
        if (!(max[axis] - min[axis] < COPLANAR)) return null;
        int u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
        return new float[] {quad.getDirection().get3DDataValue(), (min[axis] + max[axis]) / 2, min[u], max[u], min[v], max[v], 0};
    }

    /** Renderers that lift the upper face off the base do so by a few thousandths of a block. */
    private static final float SAME_PLANE = 0.01F;

    private static boolean opaqueColours(BakedQuad quad) {
        int[] data = quad.getVertices();
        for (int i = 0; i < 4; i++) if (data[i * 8 + 3] >>> 24 != 255) return false;
        return true;
    }

    /**
     * Where a face that lies along an axis is on that axis; NaN (no plane in common with any other) for a slanted one. A base pulled in at
     * some corners by less than {@link #SAME_PLANE}, so that the face over it wins, still counts as lying along the axis.
     */
    private static float plane(BakedQuad quad) {
        int[] data = quad.getVertices();
        int axis = quad.getDirection().getAxis().ordinal();
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            float at = Float.intBitsToFloat(data[i * 8 + axis]);
            min = Math.min(min, at);
            max = Math.max(max, at);
        }
        return max - min < SAME_PLANE ? (min + max) / 2 : Float.NaN;
    }

    /** The block atlas sprite of a non-square 1.4.7 image (a model texture) or an entity skin of the game the pack added whole; null for a tile sheet. */
    static TextureAtlasSprite wholeSprite(String sheet) {
        net.minecraft.resources.ResourceLocation rl = WHOLE.computeIfAbsent(sheet, s -> {
            var skin = org.kylebeep.legacyconnector.v1_6_4.bridge.EntitySheets147.sprite(s);
            return skin != null ? skin : net.minecraft.resources.ResourceLocation.parse(
                    "legacy147:blocks/whole/" + org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.slug(org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.normalize(s)));
        });
        try {
            var atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
            TextureAtlasSprite found = atlas.getSprite(rl);
            return found.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation()) ? null : found;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, net.minecraft.resources.ResourceLocation> WHOLE = new java.util.concurrent.ConcurrentHashMap<>();

    /** The tile (row * 16 + column) of its 1.4.7 sheet that quad {@code q} draws: the tile under the centre of its UVs, as 1.4.7's 16x16 sheets were cut. */
    static int sheetTileIndex(String sheet, RenderContext.Capture capture, int q) {
        double cu = 0, cv = 0;
        for (int i = 0; i < 4; i++) {
            cu += capture.get(q, i, 3) / 4;
            cv += capture.get(q, i, 4) / 4;
        }
        return org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.tileAt(sheet, cu, cv);
    }

    /** The block atlas sprite of tile {@code index} of a 1.4.7 sprite sheet; null when the pack has no such tile. */
    static TextureAtlasSprite sheetTile(String sheet, int index) {
        var icon = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.icon(sheet, index, true);
        String name = icon == null ? null : icon.mcc$modernName();
        net.minecraft.resources.ResourceLocation rl = name == null ? null : net.minecraft.resources.ResourceLocation.tryParse(name);
        if (rl == null) return null;
        try {
            var atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
            TextureAtlasSprite found = atlas.getSprite(rl);
            boolean missing = found.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
            // a renderer that draws a tile of a sheet by UV (Xycraft's ores) on an ore's deepslate variant: the tile's deepslate form (see DeepSprites)
            String deep = missing ? null : DeepSprites.sprite(name);
            if (deep != null && !deep.equals(name)) {
                net.minecraft.resources.ResourceLocation drl = net.minecraft.resources.ResourceLocation.tryParse(deep);
                TextureAtlasSprite d = drl == null ? null : atlas.getSprite(drl);
                if (d != null && !d.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())) return d;
            }
            return missing ? null : found;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A quad without area (all corners on one point or one line). DragonAPI's block renderers end every
     * {@code renderWorldBlock} with four {@code addVertex(0, 0, 0)} (ChromatiCraft's CrystallineStoneRenderer, RuneRenderer and
     * the rest), so 1.7.10's chunk pass was never empty: baked, that is a zero-size quad at the world origin with whatever UV the
     * thread's Tessellator held last, in the cut-out and the translucent layer of every such block. It draws nothing, but it gave
     * every one of those sections translucent geometry thousands of blocks away (Sodium sorts it every frame) and named a random
     * sprite in the render log. Such quads are dropped.
     */
    static boolean degenerate(RenderContext.Capture capture, int q) {
        double ax = capture.get(q, 2, 0) - capture.get(q, 0, 0), ay = capture.get(q, 2, 1) - capture.get(q, 0, 1), az = capture.get(q, 2, 2) - capture.get(q, 0, 2);
        double bx = capture.get(q, 3, 0) - capture.get(q, 1, 0), by = capture.get(q, 3, 1) - capture.get(q, 1, 1), bz = capture.get(q, 3, 2) - capture.get(q, 1, 2);
        double cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
        return cx * cx + cy * cy + cz * cz < 1.0E-12D;
    }

    /**
     * The baked light of a corner: the brightness the renderer set itself ({@code Tessellator.setBrightness}) when it is full block
     * light (or at least block light 10, a dimmer glow), as glowing overlays are drawn in 1.7.10 ({@code setBrightness(240)}: ChromatiCraft's pylon structure runes, glowing ore
     * layers), else 0. The modern pipeline lights a corner with the larger of the baked and the world light, so those parts glow
     * in the dark as they did instead of taking the world's light; the world brightness legacy RenderBlocks sets for ordinary faces is
     * left to the modern lighting (and its ambient occlusion), except on a face inside the block (see {@link #cornerLight}).
     */
    private static int emissive(RenderContext.Capture capture, int q, int i, boolean inside, boolean flat) {
        double own = capture.get(q, i, 8);
        if (own == 0.0D || own == LegacyVertices.LIGHT_OF_PLACE && capture.smooth(q)) return 0;
        int light = (int) capture.get(q, i, 6);
        if (own == LegacyVertices.LIGHT_OF_BLOCK) return blockLight(light);
        return cornerLight(light, org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView.mcc$isWorldLight(light), inside, flat);
    }

    /**
     * The light baked into a corner of a standard face whose light the block itself answered ({@code getMixedBrightnessForBlock}): 1.7.10 drew the
     * face with that alone, a black wall stayed black by day. One with a part of the sky's is joined with the world's: the sky is the world's there.
     */
    static int blockLight(int light) {
        if (light >= 0 && light < 0xF0) return OwnLight.of(light);
        return (light & 0xFFFF) >= 0xF0 ? light : light & 0xFFFF;
    }

    /**
     * The light baked into a corner of brightness {@code light}. {@code world}: it is the world's own light passed through
     * (getMixedBrightnessForBlock); {@code inside}: the renderer drew the face itself and it does not lie on the block's side; {@code flat}: it drew the
     * face itself, so its light is no mix of the places around.
     */
    static int cornerLight(int light, boolean world, boolean inside, boolean flat) {
        // a light of the renderer's own, short of full and without the sky's: 1.7.10 drew the face with that alone, by day too
        if (flat && !world && light > 0 && light < 0xF0 && (inside || light >= 0xA0)) return OwnLight.of(light);
        // the modern pipeline lights only a face on the block's side with the light of the place in front of it. One inside the block gets the light of
        // the block's own place, which is none in an opaque block: the uneven stone rim of ChromatiCraft's geode ores was black, where 1.7.10 drew it
        // with the light of the place beside, which its renderer had set
        if (inside && (world || (light & 0xFFFF) < 0xA0)) return light;
        // on the side the world's light is no glow: the modern pipeline lights the face itself, smoothly; baked, it flattened the faces of blocks
        // near light into patches
        if (world) return 0;
        if ((light & 0xFFFF) >= 0xF0) return light;
        // a glow short of full (Thaumcraft's ore shards: setBrightness(max(world, 160))): its block light only, never the sky's (the time of day is the world's)
        return (light & 0xFFFF) >= 0xA0 ? light & 0xFFFF : 0;
    }

    /** Whether a face looking to {@code dir}, whose corners are at {@code at} (0 to 1) along that direction's axis, lies on that side of the block or beyond it. */
    static boolean onItsSide(double[] at, Direction dir) {
        for (double a : at) {
            if (dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? a < 0.9999D : a > 0.0001D) return false;
        }
        return true;
    }

    /** 1.7.10's (and the modern) directional shade of a face. */
    private static float legacyShade(Direction d) {
        return switch (d) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            case WEST, EAST -> 0.6F;
        };
    }

    /** The colour's RGB multiplied by {@code f} (alpha kept, channels capped). */
    private static long scale(int argb, float f) {
        int r = Math.min(255, Math.round((argb >> 16 & 255) * f));
        int g = Math.min(255, Math.round((argb >> 8 & 255) * f));
        int b = Math.min(255, Math.round((argb & 255) * f));
        return argb & 0xFF000000L | r << 16 | g << 8 | b;
    }

    /** Captured ARGB to the vertex format's ABGR. */
    private static int abgr(long argb) {
        int c = (int) argb;
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF;
    }

    private static int pack(float x, float y, float z) {
        return (Mth.clamp((int) (x * 127.0F), -127, 127) & 255) | (Mth.clamp((int) (y * 127.0F), -127, 127) & 255) << 8
                | (Mth.clamp((int) (z * 127.0F), -127, 127) & 255) << 16;
    }

    /** One line for the log: where the first captured quad's UVs land in the block atlas (a diagnostic for blocks that draw black or nothing). */
    static String describe(RenderContext.Capture capture) {
        int first = 0;
        while (first < capture.size() && degenerate(capture, first)) first++;
        if (first >= capture.size()) return capture.isEmpty() ? "no quads" : "only zero-size quads";
        double u = 0, v = 0;
        StringBuilder sb = new StringBuilder("first quad uv");
        for (int i = 0; i < 4; i++) {
            u += capture.get(first, i, 3) / 4;
            v += capture.get(first, i, 4) / 4;
            sb.append(String.format(" (%.4f,%.4f)", capture.get(first, i, 3), capture.get(first, i, 4)));
        }
        String sheet = capture.sheet(first);
        if (sheet != null) {
            // 1.4.7: these UVs are positions in the bound sheet image, not in the block atlas (looked up in the atlas they named whichever
            // unrelated sprite happens to lie there): the sprite named is the one bake() maps the quad to
            sb.append(" on 1.4.7 sheet ").append(sheet);
            TextureAtlasSprite mapped = null;
            String how;
            try {
                mapped = wholeSprite(sheet);
                if (mapped != null) {
                    how = "the whole image";
                } else {
                    int index = sheetTileIndex(sheet, capture, first);
                    how = "tile " + index;
                    mapped = sheetTile(sheet, index);
                }
            } catch (RuntimeException | LinkageError e) {
                how = "lookup failed: " + e;
            }
            sb.append(", ").append(how).append(" -> ").append(mapped == null ? "no sprite of the pack for it" : "sprite " + mapped.contents().name());
            return sb.toString();
        }
        try {
            var atlas = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks();
            String found = null, onEdge = null;
            java.lang.reflect.Field f = net.minecraft.client.renderer.texture.TextureAtlas.class.getDeclaredField("texturesByName");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.Map<net.minecraft.resources.ResourceLocation, TextureAtlasSprite> sprites = (java.util.Map<net.minecraft.resources.ResourceLocation, TextureAtlasSprite>) f.get(atlas);
            for (var e : sprites.entrySet()) {
                TextureAtlasSprite s = e.getValue();
                // strictly inside: a quad sampling a texel row or column shared by two sprites (a single-point quad on a sprite's edge,
                // as Reika's pipes draw the middle of the glass icon) would otherwise be named after whichever neighbour comes first
                if (u > s.getU0() && u < s.getU1() && v > s.getV0() && v < s.getV1()) {
                    found = e.getKey().toString();
                    break;
                }
                if (onEdge == null && u >= s.getU0() && u <= s.getU1() && v >= s.getV0() && v <= s.getV1()) onEdge = e.getKey().toString();
            }
            if (found == null) found = onEdge == null ? null : onEdge + " (on its edge)";
            sb.append(" -> ").append(found == null ? "OUTSIDE every sprite of the block atlas" : "sprite " + found);
        } catch (ReflectiveOperationException | RuntimeException e) {
            sb.append(" (atlas lookup failed: ").append(e).append(")");
        }
        return sb.toString();
    }
}
