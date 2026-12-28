package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.SubtypeBlocks1122;

/**
 * Connected, repeating and random textures of 1.12.2 blocks. The loader's CtmBridge cuts the sheets of the 1.12 connected textures format into
 * tiles and describes each texture in a {@code ctm.properties} file in the OptiFine format. With a mod that reads that format (Continuity) this
 * class does nothing. Without one, the tiles join the block atlas ({@link Tiles}) and the models of legacy blocks that use such a texture are
 * wrapped: when a chunk is compiled, each quad with the texture gets the tile its position or its neighbours call for.
 *
 * <p>Left, right, up and down are the directions the texture runs in on the quad, read from its corners, so a rotated model connects along its
 * own texture. Only the keys CtmBridge writes are understood; other OptiFine properties in resource packs are not read.
 */
final class ConnectedTextures1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Models");
    private static final String FOLDER = "optifine/ctm/legacyconnector";
    static final Identifier SOURCE = Identifier.fromNamespaceAndPath("legacyconnector", "connected_textures");
    private static final ModelProperty<Where> WHERE = new ModelProperty<>();

    private record Where(BlockAndTintGetter level, BlockPos pos, BlockState state) {}

    private enum Method { RANDOM, REPEAT, COMPACT, HORIZONTAL, VERTICAL, SIMPLE }

    /** What a texture does: its tiles, the size of a repeated field, whether neighbours connect by block, seams under a covering block. */
    private record Rule(Method method, TextureAtlasSprite[] tiles, int width, int height, boolean byBlock, boolean seams, boolean sides) {}

    private static boolean listening;

    private ConnectedTextures1122() {}

    /** Announces the atlas source; the generated atlas file names it only after this ran ({@link #sourceRegistered}). */
    static void register(net.neoforged.bus.api.IEventBus modBus) {
        if (org.kylebeep.legacyconnector.core.NativeMods.isLoaded("continuity")) return;
        listening = true;
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent e) -> e.register(SOURCE, Tiles.TYPE));
    }

    static boolean sourceRegistered() {
        return listening;
    }

    /** Adds every tile to the block atlas; the sprite is named like the file. */
    static final class Tiles implements SpriteSource {
        private static final Tiles INSTANCE = new Tiles();
        static final SpriteSourceType TYPE = new SpriteSourceType(MapCodec.unit(INSTANCE));

        @Override
        public void run(ResourceManager manager, Output output) {
            manager.listResources(FOLDER, id -> id.getPath().endsWith(".png")).forEach((id, resource) ->
                    output.add(id.withPath(id.getPath().substring(0, id.getPath().length() - ".png".length())), resource));
        }

        @Override
        public SpriteSourceType type() {
            return TYPE;
        }
    }

    /** Wraps the baked models of legacy blocks that draw a texture with tiles. */
    static void wrap(Map<ModelResourceLocation, BakedModel> models, java.util.function.Function<Identifier, TextureAtlasSprite> sprites) {
        if (!listening) return;
        Map<TextureAtlasSprite, Rule> rules = rules(sprites);
        if (rules.isEmpty()) return;
        Map<BakedModel, BakedModel> done = new IdentityHashMap<>();
        int wrapped = 0;
        for (Block block : Registries1122.BLOCKS.getValues()) {
            for (var part : SubtypeBlocks1122.parts(block)) {
                for (BlockState state : part.block().getStateDefinition().getPossibleStates()) {
                    ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                    BakedModel model = models.get(location);
                    if (model == null) continue;
                    BakedModel view = done.get(model);
                    if (view == null) {
                        view = draws(model, state, rules) ? new View(model, rules) : model;
                        done.put(model, view);
                        if (view != model) wrapped++;
                    }
                    if (view != model) models.put(location, view);
                }
            }
        }
        LOG.info("1.12.2 connected textures: {} texture(s) with tiles, {} block model(s) draw them", rules.size(), wrapped);
    }

    private static Map<TextureAtlasSprite, Rule> rules(java.util.function.Function<Identifier, TextureAtlasSprite> sprites) {
        Map<TextureAtlasSprite, Rule> rules = new IdentityHashMap<>();
        Map<Identifier, Resource> files = Minecraft.getInstance().getResourceManager().listResources(FOLDER, id -> id.getPath().endsWith("/ctm.properties"));
        int bad = 0;
        for (var file : files.entrySet()) {
            try (Reader in = file.getValue().openAsReader()) {
                Properties p = new Properties();
                p.load(in);
                Identifier match = Identifier.parse(p.getProperty("matchTiles", "").trim());
                TextureAtlasSprite sprite = sprite(sprites, match);
                Rule rule = rule(p, file.getKey(), sprites);
                if (sprite == null || rule == null) bad++;
                else rules.put(sprite, rule);
            } catch (IOException | RuntimeException e) {
                bad++;
            }
        }
        if (bad > 0) LOG.info("1.12.2 connected textures: {} of {} description(s) have no sprite in the block atlas or could not be read", bad, files.size());
        return rules;
    }

    private static TextureAtlasSprite sprite(java.util.function.Function<Identifier, TextureAtlasSprite> sprites, Identifier id) {
        TextureAtlasSprite sprite = sprites.apply(id);
        return sprite != null && sprite.contents().name().equals(id) ? sprite : null;
    }

    private static Rule rule(Properties p, Identifier file, java.util.function.Function<Identifier, TextureAtlasSprite> sprites) {
        boolean simple = Boolean.parseBoolean(p.getProperty("legacyconnectorSimple"));
        Method method = simple ? Method.SIMPLE : switch (p.getProperty("method", "")) {
            case "random" -> Method.RANDOM;
            case "repeat" -> Method.REPEAT;
            case "ctm_compact" -> Method.COMPACT;
            case "horizontal" -> Method.HORIZONTAL;
            case "vertical" -> Method.VERTICAL;
            default -> null;
        };
        if (method == null) return null;
        String folder = file.getPath().substring(0, file.getPath().lastIndexOf('/') + 1);
        List<TextureAtlasSprite> tiles = new ArrayList<>();
        // a simple sheet lists the 47 tiles of the format; its own four are picked directly
        for (String entry : (simple ? "0-3" : p.getProperty("tiles", "")).trim().split("[ ,]+")) {
            int dash = entry.indexOf('-');
            int from = Integer.parseInt(dash < 0 ? entry : entry.substring(0, dash)), to = dash < 0 ? from : Integer.parseInt(entry.substring(dash + 1));
            for (int i = from; i <= to; i++) {
                TextureAtlasSprite tile = sprite(sprites, file.withPath(folder + i));
                if (tile == null) return null;
                tiles.add(tile);
            }
        }
        int width = Integer.parseInt(p.getProperty("width", "1")), height = Integer.parseInt(p.getProperty("height", "1"));
        int needed = switch (method) {
            case RANDOM -> 1;
            case REPEAT -> width * height;
            case COMPACT -> 5;
            case HORIZONTAL, VERTICAL, SIMPLE -> 4;
        };
        if (width < 1 || height < 1 || tiles.size() < needed) return null;
        return new Rule(method, tiles.toArray(new TextureAtlasSprite[0]), width, height, "block".equals(p.getProperty("connect")),
                Boolean.parseBoolean(p.getProperty("innerSeams")), "sides".equals(p.getProperty("faces")));
    }

    /** Whether a model has a quad with one of the textures. A mod's own model is left alone: it picks its quads itself. */
    private static boolean draws(BakedModel model, BlockState state, Map<TextureAtlasSprite, Rule> rules) {
        Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(model);
        if (model instanceof ActualStateModels1122.View view) seen.addAll(view.drawn());
        for (BakedModel m : seen) {
            if (m instanceof Models1122.ModernView || m instanceof CustomRenderTypeModels1122.View) continue;
            // a weighted model shows one of its choices per position
            int tries = m instanceof WeightedBakedModel ? 8 : 1;
            for (int seed = 0; seed < tries; seed++) {
                for (int side = -1; side < 6; side++) {
                    try {
                        for (BakedQuad quad : m.getQuads(state, side < 0 ? null : Direction.from3DDataValue(side), RandomSource.create(seed), ModelData.EMPTY, null)) {
                            if (rules.containsKey(quad.materialInfo().sprite())) return true;
                        }
                    } catch (RuntimeException | LinkageError e) {
                        break;
                    }
                }
            }
        }
        return false;
    }

    static final class View extends BakedModelWrapper<BakedModel> {
        private final Map<TextureAtlasSprite, Rule> rules;

        View(BakedModel base, Map<TextureAtlasSprite, Rule> rules) {
            super(base);
            this.rules = rules;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
            return super.getModelData(level, pos, state, modelData).derive().with(WHERE, new Where(level, pos.immutable(), state)).build();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData extraData, RenderType renderType) {
            List<BakedQuad> quads = super.getQuads(state, side, rand, extraData, renderType);
            Where where = extraData == null ? null : extraData.get(WHERE);
            if (where == null || quads.isEmpty()) return quads;
            List<BakedQuad> out = null;
            for (int i = 0; i < quads.size(); i++) {
                BakedQuad quad = quads.get(i);
                Rule rule = rules.get(quad.materialInfo().sprite());
                if (rule != null && out == null) {
                    // copied one by one: a composite model's list (NeoForge's ConcatenatedListView) has no subList
                    out = new ArrayList<>(quads.size() + 8);
                    for (int k = 0; k < i; k++) out.add(quads.get(k));
                }
                if (rule != null) tile(quad, rule, where, out);
                else if (out != null) out.add(quad);
            }
            return out == null ? quads : out;
        }
    }

    // vertices of the block format: position 0-2, colour 3, uv 4-5, light 6, normal 7
    private static final int STRIDE = 8;

    private static float at(BakedQuad quad, int vertex, int element) {
        return Float.intBitsToFloat(quad.getVertices()[vertex * STRIDE + element]);
    }

    /** A corner's place on its sprite, 0 to 1. */
    private static float u(BakedQuad quad, int vertex) {
        TextureAtlasSprite s = quad.materialInfo().sprite();
        return (at(quad, vertex, 4) - s.getU0()) / (s.getU1() - s.getU0());
    }

    private static float v(BakedQuad quad, int vertex) {
        TextureAtlasSprite s = quad.materialInfo().sprite();
        return (at(quad, vertex, 5) - s.getV0()) / (s.getV1() - s.getV0());
    }

    private static void tile(BakedQuad quad, Rule rule, Where where, List<BakedQuad> out) {
        Direction face = quad.direction();
        if (quad.getVertices().length != 4 * STRIDE || rule.sides() && face.getAxis() == Direction.Axis.Y) {
            out.add(quad);
            return;
        }
        BlockPos pos = where.pos();
        if (rule.method() == Method.RANDOM) {
            long seed = Mth.getSeed(pos) * 31 + face.ordinal() * 0x9E3779B97F4A7C15L;
            seed = (seed ^ seed >>> 33) * 0xFF51AFD7ED558CCDL;
            out.add(whole(quad, rule.tiles()[Math.floorMod((int) (seed ^ seed >>> 33), rule.tiles().length)]));
            return;
        }
        // the world directions the texture runs in: position as a function of the uv
        float du1 = u(quad, 1) - u(quad, 0), dv1 = v(quad, 1) - v(quad, 0), du2 = u(quad, 2) - u(quad, 0), dv2 = v(quad, 2) - v(quad, 0);
        float det = du1 * dv2 - du2 * dv1;
        if (Math.abs(det) < 1e-6F) {
            out.add(quad);
            return;
        }
        float[] r = new float[3], d = new float[3];
        for (int i = 0; i < 3; i++) {
            float e1 = at(quad, 1, i) - at(quad, 0, i), e2 = at(quad, 2, i) - at(quad, 0, i);
            r[i] = (e1 * dv2 - e2 * dv1) / det;
            d[i] = (e2 * du1 - e1 * du2) / det;
        }
        Direction right = Direction.getApproximateNearest(r[0], r[1], r[2]), down = Direction.getApproximateNearest(d[0], d[1], d[2]);
        if (right.getAxis() == down.getAxis() || right.getAxis() == face.getAxis() || down.getAxis() == face.getAxis()) {
            out.add(quad);
            return;
        }
        switch (rule.method()) {
            case REPEAT -> out.add(whole(quad, rule.tiles()[Math.floorMod(along(pos, down), rule.height()) * rule.width()
                    + Math.floorMod(along(pos, right), rule.width())]));
            case HORIZONTAL -> out.add(whole(quad, rule.tiles()[run(connected(where, rule, face, right, null),
                    connected(where, rule, face, right.getOpposite(), null))]));
            case VERTICAL -> out.add(whole(quad, rule.tiles()[run(connected(where, rule, face, down.getOpposite(), null),
                    connected(where, rule, face, down, null))]));
            case SIMPLE -> {
                boolean l = connected(where, rule, face, right.getOpposite(), null), rr = connected(where, rule, face, right, null);
                boolean u = connected(where, rule, face, down.getOpposite(), null), dd = connected(where, rule, face, down, null);
                int tile = 0;
                if (l && rr && u && dd) {
                    if (connected(where, rule, face, right, down) && connected(where, rule, face, right, down.getOpposite())
                            && connected(where, rule, face, right.getOpposite(), down) && connected(where, rule, face, right.getOpposite(), down.getOpposite())) tile = 3;
                } else if (l && rr) tile = 1;
                else if (u && dd) tile = 2;
                out.add(whole(quad, rule.tiles()[tile]));
            }
            case COMPACT -> {
                // one tile for each quarter: 0 bordered, 1 open, 2 connected up or down, 3 connected left or right, 4 an inner corner
                int[] quarter = new int[4];
                for (int i = 0; i < 4; i++) {
                    Direction across = (i & 1) == 0 ? right.getOpposite() : right, along = i < 2 ? down.getOpposite() : down;
                    boolean h = connected(where, rule, face, across, null), w = connected(where, rule, face, along, null);
                    quarter[i] = h && w ? connected(where, rule, face, across, along) ? 1 : 4 : h ? 3 : w ? 2 : 0;
                }
                if (quarter[0] == quarter[1] && quarter[1] == quarter[2] && quarter[2] == quarter[3]) out.add(whole(quad, rule.tiles()[quarter[0]]));
                else split(quad, rule.tiles(), quarter, out);
            }
            default -> out.add(quad);
        }
    }

    /** The tile of a run: 0 starts it (only the next block connects), 1 inside, 2 ends it, 3 alone. */
    private static int run(boolean next, boolean previous) {
        return next ? previous ? 1 : 0 : previous ? 2 : 3;
    }

    private static int along(BlockPos pos, Direction dir) {
        return pos.getX() * dir.getStepX() + pos.getY() * dir.getStepY() + pos.getZ() * dir.getStepZ();
    }

    private static boolean connected(Where where, Rule rule, Direction face, Direction a, Direction b) {
        BlockPos at = where.pos().relative(a);
        if (b != null) at = at.relative(b);
        return same(where, rule, at) && !(rule.seams() && same(where, rule, at.relative(face)));
    }

    private static boolean same(Where where, Rule rule, BlockPos at) {
        BlockState own = SubtypeBlocks1122.canonical(where.state()), other = SubtypeBlocks1122.canonical(where.level().getBlockState(at));
        return rule.byBlock() ? own.getBlock() == other.getBlock() : own == other;
    }

    /** The quad with the same part of another sprite. */
    private static BakedQuad whole(BakedQuad quad, TextureAtlasSprite tile) {
        int[] data = quad.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            data[i * STRIDE + 4] = Float.floatToRawIntBits(tile.getU(u(quad, i)));
            data[i * STRIDE + 5] = Float.floatToRawIntBits(tile.getV(v(quad, i)));
        }
        return new BakedQuad(data, quad.materialInfo().tintIndex(), quad.direction(), tile, quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion());
    }

    /** Cuts the quad where its texture crosses the middle and gives every piece the tile of its quarter (0 1 above 2 3). */
    private static void split(BakedQuad quad, TextureAtlasSprite[] tiles, int[] quarter, List<BakedQuad> out) {
        // u runs along the first edge of the quad, or along the last one when the texture is turned
        boolean straight = Math.abs(u(quad, 1) - u(quad, 0)) >= Math.abs(u(quad, 3) - u(quad, 0));
        float[] s = straight ? cuts(u(quad, 0), u(quad, 1)) : cuts(v(quad, 0), v(quad, 1));
        float[] t = straight ? cuts(v(quad, 0), v(quad, 3)) : cuts(u(quad, 0), u(quad, 3));
        for (int i = 0; i + 1 < s.length; i++) {
            for (int j = 0; j + 1 < t.length; j++) {
                float ms = (s[i] + s[i + 1]) / 2, mt = (t[j] + t[j + 1]) / 2, mu = 0, mv = 0;
                for (int k = 0; k < 4; k++) {
                    mu += weight(k, ms, mt) * u(quad, k);
                    mv += weight(k, ms, mt) * v(quad, k);
                }
                TextureAtlasSprite tile = tiles[quarter[(mu < 0.5F ? 0 : 1) + (mv < 0.5F ? 0 : 2)]];
                int[] data = new int[4 * STRIDE];
                corner(quad, tile, s[i], t[j], data, 0);
                corner(quad, tile, s[i + 1], t[j], data, 1);
                corner(quad, tile, s[i + 1], t[j + 1], data, 2);
                corner(quad, tile, s[i], t[j + 1], data, 3);
                out.add(new BakedQuad(data, quad.materialInfo().tintIndex(), quad.direction(), tile, quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion()));
            }
        }
    }

    /** The ends of an edge, and between them the place where a coordinate going from {@code from} to {@code to} passes one half. */
    private static float[] cuts(float from, float to) {
        float at = (0.5F - from) / (to - from);
        return at > 1e-3F && at < 1 - 1e-3F ? new float[] {0, at, 1} : new float[] {0, 1};
    }

    /** The share of a corner at (s, t): the corners are (0,0), (1,0), (1,1), (0,1). */
    private static float weight(int corner, float s, float t) {
        return (corner == 1 || corner == 2 ? s : 1 - s) * (corner >= 2 ? t : 1 - t);
    }

    private static void corner(BakedQuad quad, TextureAtlasSprite tile, float s, float t, int[] data, int vertex) {
        int[] from = quad.getVertices();
        int base = vertex * STRIDE;
        for (int e = 0; e < 3; e++) {
            float sum = 0;
            for (int k = 0; k < 4; k++) sum += weight(k, s, t) * at(quad, k, e);
            data[base + e] = Float.floatToRawIntBits(sum);
        }
        float u = 0, v = 0;
        for (int k = 0; k < 4; k++) {
            u += weight(k, s, t) * u(quad, k);
            v += weight(k, s, t) * v(quad, k);
        }
        data[base + 3] = mix(from, 3, 8, s, t);
        data[base + 4] = Float.floatToRawIntBits(tile.getU(u));
        data[base + 5] = Float.floatToRawIntBits(tile.getV(v));
        data[base + 6] = mix(from, 6, 16, s, t);
        data[base + 7] = from[7];
    }

    /** A packed element (bytes of a colour, shorts of a light value) between the corners. */
    private static int mix(int[] from, int element, int bits, float s, float t) {
        int out = 0, mask = (1 << bits) - 1;
        for (int shift = 0; shift < 32; shift += bits) {
            float sum = 0;
            for (int k = 0; k < 4; k++) sum += weight(k, s, t) * (from[k * STRIDE + element] >>> shift & mask);
            out |= (Math.round(sum) & mask) << shift;
        }
        return out;
    }
}
