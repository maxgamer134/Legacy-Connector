package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * A block renderer a mod put into {@code Minecraft.blockRenderDispatcher}. 1.12.2's {@code RenderChunk.rebuildChunk} had it draw every block, once for each
 * layer the block accepts ({@code renderBlock(state, pos, world, buffer)}), so here the chunk compiler asks it too, the game's and Sodium's alike, where they
 * take a block's model.
 *
 * <p>Most such renderers draw blocks of their own only and hand every other one on to the game's renderer, their superclass or the one that was there before
 * them. That call is noticed instead of carried out ({@link #handedOn}): the block then keeps the very model it has, and with it its modern look and light.
 * Otherwise what the mod wrote into the buffer is the block, with the game's own quads when it handed the block on besides. A renderer that changes, after
 * handing a block on, the vertices the game's renderer wrote finds none to change.
 *
 * <p>Hooks a coremod put into that loop ({@link CoremodSitesChunk1122}) are asked at their places the same way, with the game's renderer where no mod has
 * replaced it: which layers take the block, whether it is left out, and who draws it. A model that draws into the layer's buffer while it is asked for its
 * faces, which such a hook makes possible, is asked for them here and only what it drew is kept.
 *
 * <p>A mod's mixin in 1.12.2's own {@code BlockModelRenderer} waits for the same call. Where one is, a block whose model is a mod's own code is drawn by that
 * class, with the place and the world such a mixin gives its models; the game's plain models keep their modern way and are not shown to it.
 *
 * <p>Not asked: blocks 1.12.2 did not know, fluids (the game draws them by themselves) and blocks without a model. Free until a renderer was replaced.
 */
public final class MeshReplaced1122 {
    /** Whether a mod's renderer is in place, looked at once a tick: the chunk compilers ask for every block. */
    private static volatile boolean active;
    /** Whether a mod's mixin is in the class that draws the models. */
    static volatile boolean mixed;

    private MeshReplaced1122() {}

    public static boolean active() {
        return active || mixed || CoremodSitesChunk1122.blocks();
    }

    /** Each client tick, and before legacy code has chunks built anew: it may have put the renderer in just now. */
    public static void look() {
        active = current() != null;
        mixed = MixedIn1122.in(legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelRenderer.class,
                "renderModel", "renderModelSmooth", "renderModelFlat", "renderQuadsSmooth", "renderQuadsFlat");
    }

    /** The mod's renderer, or null while the game's is in place. */
    private static BlockRendererDispatcher current() {
        var minecraft = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var now = minecraft == null ? null : minecraft.blockRenderDispatcher;
        return now == null || now == BlockRendererDispatcher.mcc$instance() ? null : now;
    }

    private static final java.util.Map<net.minecraft.world.level.block.Block, Boolean> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether 1.12.2 had the block, by the game's own table of its states: which blocks have a legacy object by now depends on who asked for one. */
    public static boolean known(net.minecraft.world.level.block.Block block) {
        return KNOWN.computeIfAbsent(block, b -> b instanceof Legacy1122Block
                || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft")
                && b.getStateDefinition().getPossibleStates().stream().anyMatch(state -> org.kylebeep.legacyconnector.core.flatten.OldVanillaStates.of(state) != null));
    }

    /** One question to the mod's renderer; its buffer is the thread's, kept for the next one. */
    private static final class Asking {
        final BufferBuilder buffer = new BufferBuilder(4096);
        IBlockState state;
        legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos;
        legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world;
        boolean open, handedOn, drawn; // drawn: the game's 1.12.2 renderer draws the block itself, for the mixins in it
    }

    private static final ThreadLocal<Asking> ASKING = ThreadLocal.withInitial(Asking::new);

    /** At the head of the game's own {@code renderBlock}: true when a mod's renderer, asked for this block, hands it on. */
    public static boolean handedOn(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, BufferBuilder buffer) {
        if (!active()) return false;
        Asking asking = ASKING.get();
        if (!asking.open || asking.drawn || asking.buffer != buffer || !asking.state.equals(state) || !asking.pos.equals(pos)) return false;
        asking.handedOn = true;
        if (CoremodSitesChunk1122.LAYER_BUFFER.listed()) drawsBesides(asking);
        return true;
    }

    /** Whether a model can hold code of a mod: one of the layer's own classes that hold quads does not. */
    private static final ClassValue<Boolean> OWN_CODE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            String name = type.getName();
            return !name.startsWith("legacyconnector.") && !name.startsWith("org.kylebeep.legacyconnector.")
                    || legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.MultipartBakedModel.class.isAssignableFrom(type)
                    || legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.WeightedBakedModel.class.isAssignableFrom(type)
                    || legacyconnector.v1_12_2.net.minecraftforge.client.model.BakedModelWrapper.class.isAssignableFrom(type);
        }
    };

    /** Whether the block's model is a mod's own code, as it stands at its place. */
    private static boolean ownModel(IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world) {
        if (state.getRenderType() != EnumBlockRenderType.MODEL) return false;
        var model = BlockRendererDispatcher.mcc$instance().getModelForState(state.getActualState(world, pos));
        return model != null && OWN_CODE.get(model.getClass());
    }

    /**
     * The block keeps its model, which the chunk builder asks for its faces later and without a buffer. A mod's model may draw into the layer's buffer when it is
     * asked (a grating draws the liquid in it): it is asked now, in 1.12.2's order, and the faces it gives are left for the chunk builder.
     */
    private static void drawsBesides(Asking asking) {
        IBlockState state = asking.state;
        if (state.getRenderType() != EnumBlockRenderType.MODEL) return;
        IBlockState actual = state.getActualState(asking.world, asking.pos);
        var model = BlockRendererDispatcher.mcc$instance().getModelForState(actual);
        if (model == null || !OWN_CODE.get(model.getClass())) return;
        IBlockState extended = actual.getBlock().getExtendedState(actual, asking.world, asking.pos);
        long random = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.getPositionRandom(asking.pos);
        for (var side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) model.getQuads(extended, side, random);
        model.getQuads(extended, null, random);
    }

    /** The model a chunk compiler takes for a block at its place: {@code model} itself unless a mod's renderer draws the block. */
    public static BakedModel of(BakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state) {
        if (!active() || model == null || level == null) return model;
        BlockRendererDispatcher dispatcher = current();
        if (dispatcher == null) dispatcher = BlockRendererDispatcher.mcc$instance();
        return dispatcher == null ? model : of(dispatcher, model, level, pos, state);
    }

    /** The model {@code BlockRenderDispatcher.renderBatched} draws on this thread in place of the one it looks up for the state. */
    private static final ThreadLocal<BakedModel> DRAWN = new ThreadLocal<>();

    /**
     * Draws a block of the game's own chunk compiler: it takes the layers from the model {@link #of} gave, but {@code renderBatched} looks the model of the
     * state up again. {@code model} is the one to draw then, null for the block's own.
     */
    public static void drawing(BakedModel model, Runnable draw) {
        BakedModel before = DRAWN.get();
        if (model == before) {
            draw.run();
            return;
        }
        if (model == null) DRAWN.remove();
        else DRAWN.set(model);
        try {
            draw.run();
        } finally {
            if (before == null) DRAWN.remove();
            else DRAWN.set(before);
        }
    }

    /** In {@code renderBatched}: the model to draw, {@code own} unless {@link #drawing} says another. */
    public static BakedModel drawn(BakedModel own) {
        if (!active()) return own;
        BakedModel model = DRAWN.get();
        return model == null ? own : model;
    }

    static BakedModel of(BlockRendererDispatcher dispatcher, BakedModel model, BlockAndTintGetter level, BlockPos pos, BlockState state) {
        if (!known(state.getBlock())) return model;
        try {
            IBlockState legacy = StatesBridge1122.toLegacy(state);
            if (legacy == null) return model;
            EnumBlockRenderType type = legacy.getRenderType();
            // a type the mod added has its own way to the renderer
            if (type == EnumBlockRenderType.INVISIBLE || CustomRenderTypeModels1122.custom(type)) return model;
            return ask(dispatcher, model, legacy, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ()),
                    WorldBridge1122.access(level));
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("drawing a block with the renderer " + dispatcher.getClass().getName(), e);
            return model;
        }
    }

    @SuppressWarnings("unchecked")
    static BakedModel ask(BlockRendererDispatcher dispatcher, BakedModel model, IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world) {
        Asking asking = ASKING.get();
        if (asking.open) return model; // asked from within a question: the game's look is what is wanted there
        BlockRenderLayer[] layers = BlockRenderLayer.values();
        boolean hooked = CoremodSitesChunk1122.blocks(), drawn = mixed && ownModel(state, pos, world);
        if (!drawn && !hooked && dispatcher == BlockRendererDispatcher.mcc$instance()) return model; // nobody waits for this block
        int accepted = 0, handedOn = 0; // the layers the block itself takes, and those it is handed on in
        List<BakedQuad>[] own = null;
        var previous = legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();
        BufferBuilder buffer = asking.buffer;
        try {
            asking.open = true;
            asking.drawn = drawn;
            asking.state = state;
            asking.pos = pos;
            asking.world = world;
            for (BlockRenderLayer layer : layers) {
                boolean takes = state.getBlock().canRenderInLayer(state, layer);
                if (takes) accepted |= 1 << layer.ordinal();
                if (hooked ? !CoremodSitesChunk1122.accepts(state, layer) : !takes) continue;
                asking.handedOn = false;
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(layer);
                if (hooked && CoremodSitesChunk1122.leftOut(state)) continue;
                buffer.begin(7, DefaultVertexFormats.BLOCK);
                // the chunk compiler's buffer lay at the chunk's origin; a model's quads are relative to the block
                buffer.setTranslation(-pos.getX(), -pos.getY(), -pos.getZ());
                if (hooked) {
                    CoremodSitesChunk1122.handedOut(buffer);
                    CoremodSitesChunk1122.draw(dispatcher, state, pos, world, buffer, layer);
                } else {
                    dispatcher.renderBlock(state, pos, world, buffer);
                }
                if (buffer.isDrawing) buffer.finishDrawing();
                if (asking.handedOn) handedOn |= 1 << layer.ordinal();
                if (buffer.getVertexCount() >= 4) {
                    if (own == null) own = new List[layers.length];
                    own[layer.ordinal()] = CustomRenderTypeModels1122.quads(buffer);
                }
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(previous);
            if (buffer.isDrawing) buffer.mcc$abort();
            asking.open = asking.drawn = false;
            asking.state = null;
            asking.pos = null;
            asking.world = null;
        }
        return own == null && handedOn == accepted ? model : new View(model, accepted, handedOn, own == null ? new List[layers.length] : own);
    }

    /** A block at one place as the mod's renderer drew it: its quads by layer, and the block's own model in the layers it was handed on in. */
    static final class View extends BakedModelWrapper<BakedModel> {
        private final int accepted, handedOn;
        private final List<BakedQuad>[] own;

        View(BakedModel model, int accepted, int handedOn, List<BakedQuad>[] own) {
            super(model);
            this.accepted = accepted;
            this.handedOn = handedOn;
            this.own = own;
        }

        /** Whether the game's model is drawn in the render type; one that stands for no layer of the old block goes with the others. */
        private boolean games(RenderType type) {
            if (type == null) return handedOn != 0;
            BlockRenderLayer old = CompiledChunk.mcc$layer(type);
            int layer = old == null ? 0 : 1 << old.ordinal();
            return (accepted & layer) != 0 ? (handedOn & layer) != 0 : handedOn != 0;
        }

        /** A hook had the block drawn in a layer that is not one of its own: its whole model is there as well. */
        private boolean besides(BlockRenderLayer layer) {
            return (handedOn & ~accepted & 1 << layer.ordinal()) != 0;
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            List<RenderType> types = new java.util.ArrayList<>(4);
            if (handedOn != 0) for (RenderType type : super.getRenderTypes(state, rand, data)) if (games(type)) types.add(type);
            for (BlockRenderLayer layer : BlockRenderLayer.values()) {
                if ((own[layer.ordinal()] != null || besides(layer)) && !types.contains(type(layer))) types.add(type(layer));
            }
            return types.isEmpty() ? ChunkRenderTypeSet.none() : ChunkRenderTypeSet.of(types);
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            BlockRenderLayer old = type == null ? null : CompiledChunk.mcc$layer(type);
            List<BakedQuad> game = games(type) && (type == null || super.getRenderTypes(state, rand, data).contains(type)) ? super.getQuads(state, side, rand, data, type)
                    : old != null && besides(old) ? super.getQuads(state, side, rand, data, null) : List.of();
            if (side != null) return game;
            List<BakedQuad> all = null;
            for (BlockRenderLayer layer : BlockRenderLayer.values()) {
                List<BakedQuad> quads = own[layer.ordinal()];
                if (quads == null || type != null && type != type(layer)) continue;
                if (all == null) all = new java.util.ArrayList<>(game);
                all.addAll(quads);
            }
            return all == null ? game : all;
        }

        private static RenderType type(BlockRenderLayer layer) {
            RenderType type = CompiledChunk.mcc$type(layer);
            return type == null ? RenderType.cutout() : type; // a layer a mod added
        }
    }
}
