package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.client.Models1122;
import org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyQuads1182;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.client.IsbrhBlockModel;

/**
 * Faint texels of cut out blocks. From 1.7 to 1.16 the game discarded a cut out block's texels up to half opacity; since 1.17 only the mipped cutout
 * layer does, and the plain one keeps everything above a tenth. A window of white stained glass (opacity 0.4) in a cut out block was a hole with a few
 * specks and became a white plate. The faces of those versions' blocks that show such a texel get a copy of the sprite in which it is empty
 * ({@link HoledSprites}), which looks right in every layer and with every shader pack.
 *
 * <p>A face without a copy (a sprite made in code, or a face that shows several sprites) gets a vertex alpha of 0.2: the game compares texel times vertex,
 * so a tenth falls on the old limit, and the layer does not blend, so nothing else shows it; shader packs do not look at it, though. The mipped layer is no
 * way out: with Sodium it discards up to a tenth as well. A face with that vertex alpha must never be drawn in it: without Sodium, and for falling and
 * pushed blocks also with it, the mipped layer discards up to a half, which is every texel of such a face. So with Sodium these faces of a block of the
 * mipped layer move to the plain one.</p>
 *
 * <p>Models the layer or the game made are wrapped when they are baked. A model a mod wrote in code keeps its class, which its mod looks for, and is asked
 * where its faces pass through the layer: {@code Models1122.ModernView} (1.8 to 1.12.2) and {@code Render1182.getQuads} (1.13.2 to 1.16.5).</p>
 */
public final class FaintCutout {
    /** The plain cutout layer discards up to this alpha, the old game up to {@link #HALF}. */
    private static final int KEPT = 25;
    static final int HALF = 127;
    /** 0.1 / 0.5, as a vertex colour's alpha. */
    private static final int VERTEX = 51;

    private FaintCutout() {}

    public static void register(IEventBus modBus) {
        // last: the models as the mods left them
        modBus.addListener(EventPriority.LOWEST, (ModelEvent.ModifyBakingResult event) -> wrap(event.getModels(), event.getTextureGetter()));
    }

    /** Whether the version of a translated jar discarded cut out texels up to half opacity (1.6.4 and older: up to a tenth, as the game does now). */
    static boolean halfAlpha(String version) {
        return version.equals("1.7.2") || version.equals("1.7.10") || version.matches("1\\.(8|9|1[0-6])(\\..*)?");
    }

    private static boolean halfAlpha(Block block) {
        if (block instanceof Legacy1122Block) return true;
        if (block instanceof LegacyBlockAdapter) {
            LegacyModRecord mod = LegacyMods.find(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
            return mod != null && halfAlpha(mod.version);
        }
        // by its name: a mod's block may be of a class of the game
        return inPlaceHalfAlpha(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    /** Whether a namespace is that of an in-place mod (1.13.2 and newer; {@link LegacyMods} does not list those) of a version with the old limit. */
    static boolean inPlaceHalfAlpha(String namespace) {
        return inPlaceHalfAlpha(namespace, Forge1201Runtime.modIds(), Forge1201Runtime::sourceVersion);
    }

    static boolean inPlaceHalfAlpha(String namespace, Set<String> inPlace, UnaryOperator<String> version) {
        return inPlace.contains(namespace) && halfAlpha(version.apply(namespace));
    }

    /** Whether no mod is there that this is for. */
    static boolean idle() {
        return LegacyMods.isEmpty() && Forge1201Runtime.modIds().stream().noneMatch(FaintCutout::inPlaceHalfAlpha);
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, Function<Material, TextureAtlasSprite> atlas) {
        if (idle()) return;
        Map<TextureAtlasSprite, Boolean> sprites = new ConcurrentHashMap<>(); // the meshing threads ask it too
        Map<ResourceLocation, HoledSprites.Pair> copies = HoledSprites.pairs(atlas);
        Holes holes = new Holes(quad -> copy(quad, copies), quad -> faint(quad, sprites));
        baked = holes;
        Map<BakedModel, BakedModel> done = new IdentityHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!halfAlpha(block)) continue;
            // a block of an in-place version is given its layer by its mod's client setup, which may still be to come
            boolean layerKnown = block instanceof Legacy1122Block || block instanceof LegacyBlockAdapter;
            Map<BakedModel, Boolean> asked = new IdentityHashMap<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation key = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(key);
                // a model a mod wrote in code is found by its class again (Models1122.legacy); its faces come by in ofLegacyModel and ofModel
                if (model == null || model instanceof HalfAlpha || model instanceof Models1122.ModernView || model instanceof LegacyQuads1182) continue;
                BakedModel now = done.get(model);
                if (now == null) {
                    now = shows(model, state, layerKnown, holes, asked) ? new HalfAlpha(model, holes) : model;
                    done.put(model, now);
                }
                if (now != model) models.put(key, now);
            }
        }
    }

    /**
     * Whether a block's model can show such a face. One that picks among others by the state at the position (the arms of a fence) answers here, without a
     * position, as the stored state: each of the others is asked. {@code asked}: their answers, the states of a block share them.
     */
    static boolean shows(BakedModel model, BlockState state, boolean layerKnown, Holes holes, Map<BakedModel, Boolean> asked) {
        var choices = Models1122.choices(model);
        if (choices == null) return shows(model, state, layerKnown, holes);
        if (Models1122.buildsLater(model)) return true; // not built for this: each face is asked when it is drawn
        for (BakedModel choice : choices) {
            if (choice instanceof Models1122.ModernView || choice instanceof LegacyQuads1182) continue; // as in wrap
            Boolean known = asked.get(choice);
            if (known == null) asked.put(choice, known = shows(choice, state, layerKnown, holes));
            if (known) return true;
        }
        return false;
    }

    static boolean shows(BakedModel model, BlockState state, boolean layerKnown, Holes holes) {
        try {
            RandomSource random = RandomSource.create(42);
            if (layerKnown && !cutOut(model.getRenderTypes(state, random, ModelData.EMPTY), mippedMoves())) return false;
            if (model instanceof IsbrhBlockModel) return true; // its renderer picks the icons while a chunk is meshed: each face is asked then
            for (int i = -1; i < 6; i++) {
                random.setSeed(42);
                for (BakedQuad quad : model.getQuads(state, i < 0 ? null : Direction.from3DDataValue(i), random, ModelData.EMPTY, null)) {
                    if (holes.apply(quad) != quad) return true;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // a model that needs a world to answer: drawn as it is
        }
        return false;
    }

    /** Whether a block of these layers can have faces the old limit cut: the plain cutout layer, and with Sodium the mipped one. */
    static boolean cutOut(ChunkRenderTypeSet types, boolean mippedMoves) {
        return types.contains(RenderType.cutout()) || mippedMoves && types.contains(RenderType.cutoutMipped());
    }

    /**
     * What becomes of a face that shows texels only the old limit cut. {@code copy}: the face with the sprite's copy ({@link HoledSprites}), itself when
     * there is none; such a face may be drawn in every layer. {@code faint}: whether a face without a copy shows such texels: it gets the vertex alpha.
     */
    record Holes(UnaryOperator<BakedQuad> copy, Predicate<BakedQuad> faint) {
        BakedQuad apply(BakedQuad quad) {
            BakedQuad copied = copy.apply(quad);
            return copied == quad && faint.test(quad) ? raised(quad) : copied;
        }

        boolean needsVertexAlpha(BakedQuad quad) {
            return copy.apply(quad) == quad && faint.test(quad);
        }
    }

    private static BakedQuad copy(BakedQuad quad, Map<ResourceLocation, HoledSprites.Pair> copies) {
        TextureAtlasSprite sprite = quad.getSprite();
        if (sprite == null || copies.isEmpty() || !TextureAtlas.LOCATION_BLOCKS.equals(sprite.atlasLocation())) return quad;
        HoledSprites.Pair pair = copies.get(sprite.contents().name());
        BakedQuad swapped = pair == null ? null : pair.swap(quad);
        return swapped == null ? quad : swapped;
    }

    private static boolean faint(BakedQuad quad, Map<TextureAtlasSprite, Boolean> sprites) {
        TextureAtlasSprite sprite = quad.getSprite();
        return sprite != null && sprites.computeIfAbsent(sprite, FaintCutout::faint);
    }

    private static boolean faint(TextureAtlasSprite s) {
        try {
            return faint(s.contents().width(), s.contents().height(), (x, y) -> s.getPixelRGBA(0, x, y));
        } catch (RuntimeException e) {
            return false; // pixels that cannot be read: drawn as they are (this is also asked while chunks are meshed)
        }
    }

    /** Whether any texel is discarded by the old limit only. {@code pixels}: x, y to a colour with its alpha in the top byte. */
    static boolean faint(int width, int height, IntBinaryOperator pixels) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int alpha = pixels.applyAsInt(x, y) >>> 24;
                if (alpha > KEPT && alpha <= HALF) return true;
            }
        }
        return false;
    }

    /** The sprites and copies of the last bake, for the models written in code. */
    private static volatile Holes baked = new Holes(quad -> quad, quad -> false);

    /** Whether the terrain's mipped layer has the plain one's limit. */
    private static boolean mippedMoves() {
        return org.kylebeep.legacyconnector.compat.SodiumSecondView.renders();
    }

    /** The layers of a model: with Sodium the plain cutout layer too for one that has only the mipped one. */
    static ChunkRenderTypeSet layers(ChunkRenderTypeSet types, boolean mippedMoves) {
        return mippedMoves && moves(types) ? ChunkRenderTypeSet.union(types, ChunkRenderTypeSet.of(RenderType.cutout())) : types;
    }

    /** A model that draws in both cutout layers keeps its faces where they are: asking it for both at once would use up its random numbers. */
    private static boolean moves(ChunkRenderTypeSet types) {
        return types.contains(RenderType.cutoutMipped()) && !types.contains(RenderType.cutout());
    }

    /**
     * The faces of one layer. {@code ask}: the model's own faces of a layer; {@code own}: its own layers (asked only when {@code mippedMoves}).
     */
    static List<BakedQuad> faces(RenderType type, Function<RenderType, List<BakedQuad>> ask, Supplier<ChunkRenderTypeSet> own, boolean mippedMoves,
            Holes holes) {
        boolean plain = type == RenderType.cutout(), mipped = type == RenderType.cutoutMipped();
        if (mippedMoves && (plain || mipped) && moves(own.get())) {
            List<BakedQuad> out = new ArrayList<>();
            for (BakedQuad quad : ask.apply(RenderType.cutoutMipped())) {
                BakedQuad copied = holes.copy.apply(quad);
                if ((copied == quad && holes.faint.test(quad)) == plain) out.add(plain ? raised(quad) : copied);
            }
            return out;
        }
        List<BakedQuad> quads = ask.apply(type);
        return plain ? each(quads, holes::apply) : mipped && mippedMoves ? each(quads, holes.copy) : quads;
    }

    private static List<BakedQuad> each(List<BakedQuad> quads, UnaryOperator<BakedQuad> change) {
        List<BakedQuad> out = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i), now = change.apply(quad);
            if (now == quad) continue;
            if (out == null) out = new ArrayList<>(quads);
            out.set(i, now);
        }
        return out == null ? quads : out;
    }

    /** By model class, asked for every face list of a chunk: whether its mod's version had the old limit. */
    private static final ClassValue<Boolean> OLD_LIMIT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return halfAlpha(LegacyCallers.sourceVersion(type));
        }
    };

    /** One layer's faces of a 1.13.2 to 1.18.2 model written in code. */
    public static List<BakedQuad> ofModel(Object model, List<BakedQuad> quads, RenderType type) {
        boolean plain = type == RenderType.cutout();
        if (!plain && (type != RenderType.cutoutMipped() || !mippedMoves()) || quads == null || quads.isEmpty() || !OLD_LIMIT.get(model.getClass())) return quads;
        Holes holes = baked;
        return each(quads, plain ? holes::apply : holes.copy);
    }

    /** One layer's faces of a 1.8 to 1.12.2 model written in code. {@code own}: the layers of its block. */
    public static List<BakedQuad> ofLegacyModel(RenderType type, Function<RenderType, List<BakedQuad>> ask, Supplier<ChunkRenderTypeSet> own) {
        boolean moved = MOVED.get();
        Holes holes = baked;
        if (type == RenderType.cutoutMipped() && !moved && mippedMoves()) {
            List<BakedQuad> quads = ask.apply(type);
            for (BakedQuad quad : quads) {
                if (holes.needsVertexAlpha(quad)) {
                    moveFromNowOn();
                    break;
                }
            }
            return each(quads, holes.copy);
        }
        return faces(type, ask, own, moved, holes);
    }

    /** The layers of a 1.8 to 1.12.2 model written in code; see {@link #MOVED}. */
    public static ChunkRenderTypeSet layersOfLegacyModel(ChunkRenderTypeSet types) {
        return layers(types, MOVED.get());
    }

    /**
     * A model written in code shows only while a chunk is meshed whether it has faint faces, after it was asked for its layers. Asking every such model of
     * the mipped layer for a second layer would double its work for nothing in most packs. So that begins with the first faint face without a copy that one
     * shows (with Sodium), and the chunks are meshed once more.
     */
    private static final AtomicBoolean MOVED = new AtomicBoolean();

    private static void moveFromNowOn() {
        if (!MOVED.compareAndSet(false, true)) return;
        Minecraft mc = Minecraft.getInstance();
        mc.tell(() -> { // never at once: the render thread meshes chunks too, and has the turn of the legacy renderers then (see RendererReload)
            if (mc.level != null) mc.levelRenderer.allChanged();
        });
    }

    /** The face with {@link #VERTEX} at each corner (times the alpha it has). One that is so faint already was raised before, or never drawn: itself. */
    static BakedQuad raised(BakedQuad quad) {
        int[] data = quad.getVertices();
        int most = 0;
        for (int i = 0; i < 4; i++) most = Math.max(most, data[i * 8 + 3] >>> 24);
        if (most <= VERTEX) return quad;
        data = data.clone();
        for (int i = 0; i < 4; i++) {
            int colour = data[i * 8 + 3];
            data[i * 8 + 3] = (colour >>> 24) * VERTEX / 255 << 24 | colour & 0xFFFFFF;
        }
        return new BakedQuad(data, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /** The model with the old limit on its cut out faces. */
    static final class HalfAlpha extends BakedModelWrapper<BakedModel> {
        private final Holes holes;

        HalfAlpha(BakedModel model, Holes holes) {
            super(model);
            this.holes = holes;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            return faces(type, t -> super.getQuads(state, side, random, data, t), () -> super.getRenderTypes(state, RandomSource.create(42), data), mippedMoves(), holes);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return layers(super.getRenderTypes(state, random, data), mippedMoves());
        }
    }
}
