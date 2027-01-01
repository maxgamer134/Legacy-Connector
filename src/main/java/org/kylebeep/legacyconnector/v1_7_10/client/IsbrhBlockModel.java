package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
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
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A block drawn by a legacy {@link ISimpleBlockRenderingHandler}. While a chunk is meshed, the handler's
 * {@code renderWorldBlock} runs against the real world with the Tessellator capturing its quads; they are returned as
 * this block's (unculled) quads. Blocks whose handler does not draw anything keep the generated cube model.
 */
public class IsbrhBlockModel extends BakedModelWrapper<BakedModel> {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ISBRH");
    private static final ModelProperty<List<BakedQuad>> QUADS = new ModelProperty<>();
    private static final ModelProperty<List<BakedQuad>> TRANSLUCENT_QUADS = new ModelProperty<>();
    /** The quads are what a coremod added at the block; its generated model is shown as well. */
    private static final ModelProperty<Boolean> BESIDE = new ModelProperty<>();
    private static final java.util.Set<String> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Block classes whose handler threw: given up only after many failures in a row, a passing one leaves the next mesh to the handler. */
    private static final org.kylebeep.legacyconnector.core.client.ConsecutiveFailures<String> BROKEN =
            new org.kylebeep.legacyconnector.core.client.ConsecutiveFailures<>(32);
    /** Places whose handler threw: they show the generated model, so they are drawn again (see {@link org.kylebeep.legacyconnector.core.client.FailedDraws}). */
    private static final org.kylebeep.legacyconnector.core.client.FailedDraws FAILED_DRAWS = new org.kylebeep.legacyconnector.core.client.FailedDraws(place -> {
        int x = BlockPos.getX(place), y = BlockPos.getY(place), z = BlockPos.getZ(place);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.mcc$dirty(x, y, z, x, y, z);
    });

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(FAILED_DRAWS::clear);
    }

    /** Once a client tick: the blocks whose handler threw a while ago are drawn again. */
    static void drawFailedAgain() {
        FAILED_DRAWS.tick();
    }

    private final Block block;
    private final int renderId;
    /** A built-in handler of a vanilla render type (see VanillaBlockRenderers); null: the mod's handler of the render id. */
    private final ISimpleBlockRenderingHandler builtIn;
    /** Forge world passes the block is drawn in: 0 cut out, 1 translucent (pipes draw in both). */
    private final boolean pass0, pass1;
    /**
     * The block is a full opaque cube in 1.7.10's terms (isOpaqueCube, renderAsNormalBlock, full bounds): modern neighbours cull
     * their faces against it, so each of its faces the modern pipeline would show must be drawn (see {@link #fillMissingFaces}).
     */
    private final boolean opaqueCube;
    private final ChunkRenderTypeSet renderTypes;
    /** A 1.3.2 or older mod's block: the bounds its renderer leaves are the block's (see {@code LegacyBlockCore.settleBounds}). */
    private final boolean leavesBounds;
    /** A 1.6.4 or older mod's block: see {@link org.kylebeep.legacyconnector.core.client.FrontmostLayer}. */
    private final boolean frontmost;
    /** A coremod may draw something more at this block ({@code CoremodSitesBlockRender.BLOCK_DRAWN_LAST}). */
    private final boolean drawsLast;
    private static final ChunkRenderTypeSet BOTH = ChunkRenderTypeSet.of(net.minecraft.client.renderer.RenderType.cutout(),
            net.minecraft.client.renderer.RenderType.translucent());

    public IsbrhBlockModel(BakedModel original, Block block, int renderId) {
        this(original, block, renderId, null);
    }

    public IsbrhBlockModel(BakedModel original, Block block, int renderId, ISimpleBlockRenderingHandler builtIn) {
        super(original);
        this.block = block;
        this.renderId = renderId;
        this.builtIn = builtIn;
        this.drawsLast = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.drawsLast(block);
        boolean p0 = true, p1 = false;
        try {
            p0 = block.canRenderInPass(0);
            p1 = block.canRenderInPass(1);
        } catch (RuntimeException | LinkageError e) {
            // keep cutout
        }
        if (!p0 && !p1) p0 = true;
        this.leavesBounds = builtIn == null && org.kylebeep.legacyconnector.core.LegacyMods.isPre14(modOf(block));
        this.frontmost = p1 && org.kylebeep.legacyconnector.core.LegacyMods.isPre17(modOf(block));
        this.pass0 = p0;
        this.pass1 = p1;
        boolean cube = false;
        try {
            cube = block.isOpaqueCube() && block.renderAsNormalBlock() && block.getBlockBoundsMinX() <= 0.0D && block.getBlockBoundsMinY() <= 0.0D
                    && block.getBlockBoundsMinZ() <= 0.0D && block.getBlockBoundsMaxX() >= 1.0D && block.getBlockBoundsMaxY() >= 1.0D
                    && block.getBlockBoundsMaxZ() >= 1.0D;
        } catch (RuntimeException | LinkageError e) {
            // not a cube as far as we can tell
        }
        this.opaqueCube = cube;
        var cutout = net.minecraft.client.renderer.RenderType.cutout();
        var translucent = net.minecraft.client.renderer.RenderType.translucent();
        this.renderTypes = p0 && p1 ? ChunkRenderTypeSet.of(cutout, translucent) : ChunkRenderTypeSet.of(p1 ? translucent : cutout);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData base) {
        return DeepSprites.draw(deepslate, () -> capturedData(level, pos, state, base));
    }

    private ModelData capturedData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData base) {
        ISimpleBlockRenderingHandler handler = currentHandler();
        if (handler == null || BROKEN.givenUp(block.getClass().getName())) return base;
        var icon = Cracks1710.drawing();
        if (icon != null) {
            List<BakedQuad> cracked = cracked(handler, level, pos, state, icon);
            if (cracked != null) return base.derive().with(QUADS, cracked).with(TRANSLUCENT_QUADS, List.of()).build();
        }
        List<BakedQuad> solid = pass0 ? capture(handler, level, pos, 0) : List.of();
        if (solid == null || solid == NOBODY && !(pass1 && drawsLast)) return base;
        List<BakedQuad> translucent = pass1 ? capture(handler, level, pos, 1) : List.of();
        if (translucent == null) return base;
        if (solid instanceof Beside || translucent instanceof Beside) return base.derive().with(QUADS, solid).with(TRANSLUCENT_QUADS, translucent).with(BESIDE, true).build();
        if (solid == NOBODY || translucent == NOBODY) return base;
        // a full cube left to its tile entity's special renderer draws nothing here; 1.7.10 filled no face in
        if (opaqueCube && !(solid.isEmpty() && translucent.isEmpty() && hasTileRenderer(level, pos))) {
            List<BakedQuad> filled = fillMissingFaces(level, pos, state, solid, translucent);
            if (!filled.isEmpty()) {
                if (pass0) {
                    solid = new java.util.ArrayList<>(solid);
                    solid.addAll(filled);
                } else {
                    translucent = new java.util.ArrayList<>(translucent);
                    translucent.addAll(filled);
                }
            }
        }
        FAILED_DRAWS.drawn(pos.asLong());
        reconcile(level, pos, solid.isEmpty() && translucent.isEmpty());
        boolean fallback = false;
        if (solid.isEmpty() && translucent.isEmpty()) {
            // A full opaque cube must never vanish: the generated model (the block's icons on a cube) stands in.
            fallback = opaqueCube && !hasTileRenderer(level, pos);
            if (FAILED.add("empty:" + handler.getClass().getName() + ":" + block.getClass().getName())) {
                // A handler that draws nothing is no defect when the block is drawn by its tile entity's special renderer (Twilight
                // Forest's cicadas, fireflies and moonworms: their handler is empty), when the position is not a face of the block (a
                // Twilight Forest giant block shows only the faces on the border of its 4x4x4 cell), or when the block needs its other
                // half (Carpenter's beds draw nothing until both halves exist).
                if (hasTileRenderer(level, pos)) {
                    LOG.info("Legacy block renderer {} draws nothing for {} at {} (render id {}): its tile entity {} has a special renderer",
                            handler.getClass().getName(), block.getClass().getName(), pos, renderId, describeTile(level, pos));
                } else {
                    org.kylebeep.legacyconnector.core.degraded.RenderAudit.model(org.kylebeep.legacyconnector.core.degraded.DegradedOwners.of(block.getClass()),
                            "block " + block.getClass().getName() + " (render id " + renderId + ")", "ISBRH handler " + handler.getClass().getName() + " baked no quads");
                    LOG.warn("Legacy block renderer {} drew nothing for {} (render id {}, tile entity at {}: {})", handler.getClass().getName(),
                            block.getClass().getName(), renderId, pos, describeTile(level, pos));
                }
            }
        } else if (FAILED.add("count:" + block.getClass().getName())) {
            LOG.info("Legacy block renderer {} drew {} cut-out and {} translucent quad(s) for {}; {}", handler.getClass().getSimpleName(),
                    solid.size(), translucent.size(), block.getClass().getSimpleName(), IsbrhQuads.describeLast());
        }
        if (fallback) return base;
        if (frontmost && !translucent.isEmpty()) {
            translucent = org.kylebeep.legacyconnector.core.client.FrontmostLayer.seen(translucent,
                    org.kylebeep.legacyconnector.core.client.FrontmostLayer.sameAround(level, pos, state));
        }
        List<BakedQuad> underlays = IsbrhQuads.underlays(translucent, org.kylebeep.legacyconnector.core.client.AtlasSprites::opaque);
        if (!underlays.isEmpty()) {
            solid = new java.util.ArrayList<>(solid);
            solid.addAll(underlays);
            translucent = new java.util.ArrayList<>(translucent);
            translucent.removeAll(underlays);
        }
        return base.derive().with(QUADS, solid).with(TRANSLUCENT_QUADS, translucent).build();
    }

    /** Block classes whose handler left a block to its tile entity's special renderer at least once: their positions are followed. */
    private static final java.util.Set<Class<?>> HANDS_OVER = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Position -> (time of the last re-mesh request << 1) | (1 when the last capture there was empty). */
    private static final java.util.concurrent.ConcurrentHashMap<Long, Long> LAST_CAPTURE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A handler may choose, as a side effect of being called, whether it or the tile entity's special renderer draws the block (MineFactory
     * Reloaded's RedNet cable counts its calls and hands over to the special renderer when its chunk is re-rendered often). 1.7.10 called a
     * handler once per chunk update and always showed the result. Here a section may be meshed again while an earlier mesh is still under
     * way, and of two meshes only one is shown: when the one shown was made before the handler changed its mind, the block is in neither
     * (invisible until the next block update) or in both. So when a handler's answer for a position changes between "nothing" and
     * "something", the section is meshed once more; that mesh sees the handler's settled choice.
     */
    private void reconcile(BlockAndTintGetter level, BlockPos pos, boolean empty) {
        Class<?> type = block.getClass();
        if (!HANDS_OVER.contains(type)) {
            if (!empty || !hasTileRenderer(level, pos)) return;
            HANDS_OVER.add(type);
        }
        if (LAST_CAPTURE.size() > 200_000) LAST_CAPTURE.clear();
        long now = System.currentTimeMillis();
        Long key = pos.asLong();
        Long last = LAST_CAPTURE.get(key);
        // a position not followed yet that is left to the tile entity now may have been drawn by the handler in the mesh on screen
        if (last == null) {
            if (!empty) {
                LAST_CAPTURE.put(key, 0L);
                return;
            }
            last = 0L;
        } else if (((last & 1L) != 0) == empty) {
            return;
        }
        // at most one extra mesh a second per position: a handler that answers differently on every call must not mesh forever
        boolean again = now - (last >> 1) > 1000L;
        LAST_CAPTURE.put(key, ((again ? now : last >> 1) << 1) | (empty ? 1L : 0L));
        if (again) {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal.mcc$dirty(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1,
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
        }
    }

    /** Whether this is the model of the block's deepslate ore variant (see {@link DeepSprites}). */
    private boolean deepslate;

    IsbrhBlockModel onDeepslate() {
        this.deepslate = true;
        return this;
    }

    /** The model of a block: one that is not a full cube must not claim to cover the faces of its neighbours (see {@link Open}). */
    static IsbrhBlockModel create(BakedModel original, Block block, int renderId, ISimpleBlockRenderingHandler builtIn) {
        IsbrhBlockModel model = new IsbrhBlockModel(original, block, renderId, builtIn);
        return model.opaqueCube ? model : new Open(original, block, renderId, builtIn);
    }

    /**
     * A block drawn by a handler that is not a full cube (RedPower tubes, Applied Energistics cables, BuildCraft pipes). MoreCulling (a standard
     * performance mod, no dependency here) learns what a block covers from the generated cube model this one wraps, and culls the face of every
     * neighbour that touches such a block: the ground under a tube or a cable was a hole, the sky showing through. MoreCulling's mixin makes
     * {@link BakedModelWrapper} implement its {@code BakedOpacity}, delegating to the wrapped model; these two methods of that interface answer
     * for this block instead: no culling shape, no quads on any side and a translucent texture.
     */
    static final class Open extends IsbrhBlockModel {
        private static volatile java.lang.reflect.Method[] stateSetters;
        private static boolean noMoreCulling;

        Open(BakedModel original, Block block, int renderId, ISimpleBlockRenderingHandler builtIn) {
            super(original, block, renderId, builtIn);
        }

        public net.minecraft.world.phys.shapes.VoxelShape moreculling$getCullingShape(BlockState state) {
            return net.minecraft.world.phys.shapes.Shapes.empty();
        }

        public void moreculling$resetTranslucencyCache(BlockState state) {
            if (noMoreCulling) return;
            try {
                var setters = stateSetters;
                if (setters == null) {
                    setters = new java.lang.reflect.Method[] {state.getClass().getMethod("moreculling$setHasQuadsOnSide", byte.class),
                            state.getClass().getMethod("moreculling$setHasTextureTranslucency", boolean.class)};
                    stateSetters = setters;
                }
                setters[0].invoke(state, (byte) 0x3F);
                setters[1].invoke(state, true);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                noMoreCulling = true;
                LOG.warn("Could not tell MoreCulling that a legacy block covers no faces: {}", e.toString());
            }
        }
    }

    /**
     * The mod's handler as the block names it now. The render id is read again on every draw: a mod may register its handlers (and
     * so change the ids its blocks report) after the models were made, and the old id then names a stale instance that no longer
     * gets the pass the block hands to the live one (ChromatiCraft re-registers its renderers: pylon stone drew its overlay instead of its sides).
     */
    private ISimpleBlockRenderingHandler currentHandler() {
        if (builtIn != null) return builtIn;
        ISimpleBlockRenderingHandler handler = RenderingRegistry.mcc$blockHandler(currentRenderId());
        return handler != null ? handler : RenderingRegistry.mcc$blockHandler(renderId);
    }

    private int currentRenderId() {
        if (builtIn != null) return renderId;
        try {
            return block.getRenderType();
        } catch (RuntimeException | LinkageError e) {
            return renderId;
        }
    }

    /** The answer of {@link #capture} for a block no coremod drew in the dispatcher: its generated model shows it. */
    private static final List<BakedQuad> NOBODY = new java.util.ArrayList<>(0);

    /** What a coremod drew at a block its generated model shows. */
    private static final class Beside extends java.util.ArrayList<BakedQuad> {
        Beside(List<BakedQuad> quads) {
            super(quads);
        }
    }

    /** Whether what the data holds belongs beside the generated model, not in its place. */
    static boolean beside(ModelData data) {
        return Boolean.TRUE.equals(data.get(BESIDE));
    }

    /** Whether the data holds what a legacy renderer drew. */
    static boolean drew(ModelData data) {
        return data.get(QUADS) != null;
    }

    /**
     * What the handler draws for the cracks over its block: 1.7.10 asked it once more, with the crack picture set in its {@code RenderBlocks}
     * ({@code renderBlockUsingTexture}), and many handlers draw something else then. Nothing drawn is no cracks; null when the handler failed.
     */
    private List<BakedQuad> cracked(ISimpleBlockRenderingHandler handler, BlockAndTintGetter level, BlockPos pos, BlockState state,
            legacyconnector.v1_7_10.net.minecraft.util.IIcon icon) {
        List<BakedQuad> quads = capture(handler, handler, level, pos, pass0 ? 0 : 1, icon);
        if (quads == null || quads == NOBODY) return null;
        if (!opaqueCube || quads.isEmpty()) return quads;
        // the faces drawn besides the handler's own are part of the block that is seen
        List<BakedQuad> filled = fillMissingFaces(level, pos, state, quads, quads);
        if (filled.isEmpty()) return quads;
        List<BakedQuad> all = new java.util.ArrayList<>(quads);
        all.addAll(filled);
        return all;
    }

    /** One Forge world pass of the handler, as 1.7.10's chunk renderer ran it; null when the handler failed. */
    private List<BakedQuad> capture(ISimpleBlockRenderingHandler handler, BlockAndTintGetter level, BlockPos pos, int pass) {
        return capture(handler, handler, level, pos, pass, null);
    }

    /** {@code lock}: the mod's handler, even when {@code handler} is a stand-in that draws through the block (see {@link #fillMissingFaces}). */
    private List<BakedQuad> capture(ISimpleBlockRenderingHandler handler, Object lock, BlockAndTintGetter level, BlockPos pos, int pass,
            legacyconnector.v1_7_10.net.minecraft.util.IIcon cracks) {
        // Chunks are meshed on several worker threads (many more with Sodium/Embeddium), but a mod's handler is a singleton that
        // keeps the pass it is told by canRenderInPass in a field (ChromatiCraft's ISBRH.setRenderPass): two threads meshing blocks of
        // the same handler would draw each other's pass (the overlay twice and the stone never: a see-through block). The legacy
        // client had one render thread, so the calls of one handler are made one at a time (different handlers still run in parallel).
        if (builtIn != null && !drawsLast) return captureLocked(handler, level, pos, pass, cracks);
        // the capture lock first, then the handler's monitor: the order every thread uses (RenderContext.holdItemLock)
        RenderContext.holdCaptureLock();
        try {
            synchronized (lock) {
                return captureLocked(handler, level, pos, pass, cracks);
            }
        } finally {
            RenderContext.releaseCaptureLock();
        }
    }

    /** {@code cracks}: the picture of the cracks when those are drawn, else null. They are drawn outside the two world passes, whose number is -1 then. */
    private List<BakedQuad> captureLocked(ISimpleBlockRenderingHandler handler, BlockAndTintGetter level, BlockPos pos, int pass,
            legacyconnector.v1_7_10.net.minecraft.util.IIcon cracks) {
        boolean beside = false;
        int ox = relocation(pos.getX()), oz = relocation(pos.getZ());
        RenderContext.Capture capture = RenderContext.beginCapture();
        // 1.7.10's chunk renderer had the Tessellator drawing already when it called the handlers.
        var tessellator = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
        boolean started = !tessellator.isDrawing;
        if (started) tessellator.startDrawingQuads();
        var libraryTessellator = org.kylebeep.legacyconnector.compat.gtnhlib.MeshTessellator.begin();
        try {
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$worldRenderPass(cracks != null ? -1 : pass);
            // The Tessellator is shared: a renderer that added a translation and then threw (or never took it back) must not
            // shift every later block (Reika's pipes add the block position first and subtract it last).
            tessellator.setTranslation(0, 0, 0);
            // Called right before drawing, as the chunk renderer did: some blocks note the pass here (BuildCraft pipes). For the cracks 1.7.10 did not
            // call it and such a block had the pass drawn last: here always its first, as in a section without water.
            block.canRenderInPass(pass);
            BlockAccessView.mcc$clearWorldLights(); // see IsbrhQuads.emissive
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess access = BlockAccessView.of(level);
            // Far out (a Sable / Create Aeronautics ship's plot, ~20 million blocks away) the handler runs at coordinates moved
            // near the origin, over a view shifted back to the real blocks: its own float math (ChromatiCraft's crystals,
            // Thaumcraft's jars, vanilla's RenderBlocks) would otherwise snap vertices to the 2-block steps of a float there.
            BlockAccessView shifted = ox != 0 || oz != 0 ? BlockAccessView.shifted(level, ox, oz) : null;
            if (shifted != null) access = shifted;
            else {
                ox = oz = 0;
                access = RegionChunkCache.drawing(access, clientWorld(), level, pos);
            }
            if (builtIn == null && cracks == null) RenderContext.setDefaultSheet(ownSheet147(block));
            RenderBlocks renderBlocks = new RenderBlocks(access);
            // 1.7.10's renderBlockByRenderType, before it handed a block to its handler: the block's bounds for this position, then
            // the render bounds from them. A handler drawing renderStandardBlock without setting bounds drew the block's own box (a
            // flower pot subclass's pot was a full cube with the default render bounds).
            try {
                block.setBlockBoundsBasedOnState(access, pos.getX() - ox, pos.getY(), pos.getZ() - oz);
            } catch (RuntimeException | LinkageError e) {
                // the bounds the block already has
            }
            renderBlocks.setRenderBoundsFromBlock(block);
            if (cracks != null) renderBlocks.setOverrideBlockTexture(cracks);
            int type = currentRenderId();
            // the dispatcher's place for coremods that draw a block whatever its type, before the handler is looked up (not for the layer's own stand-in)
            Boolean drawn = VanillaBlockRenderers.dispatches(handler) || handler instanceof MissingFaces ? null
                    : org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.drawnInstead(renderBlocks, block, pos.getX() - ox, pos.getY(), pos.getZ() - oz, type);
            if (drawn == null) {
                beside = handler == VanillaBlockRenderers.DISPATCH
                        || handler == VanillaBlockRenderers.OTHER_ICONS && !StateShapes1710.otherIcons(block, access, pos.getX() - ox, pos.getY(), pos.getZ() - oz);
                // the cracks of such a block are those of its generated model
                if (beside && (!drawsLast || cracks != null)) return NOBODY;
                drawn = beside || handler.renderWorldBlock(access, pos.getX() - ox, pos.getY(), pos.getZ() - oz, block, type, renderBlocks);
            }
            // the dispatcher's last thing for coremods; a handler that goes through the dispatcher met it there
            if (drawsLast && !VanillaBlockRenderers.dispatches(handler) && !(handler instanceof MissingFaces)) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.drawnLast(renderBlocks, block, pos.getX() - ox, pos.getY(), pos.getZ() - oz, drawn);
            }
            if (leavesBounds) org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.settleBounds(block);
            if (cracks == null) BROKEN.succeeded(block.getClass().getName());
        } catch (RuntimeException | LinkageError e) {
            String name = block.getClass().getName();
            if (cracks != null) {
                // no reason to give the block's own look up
                if (FAILED.add("cracks:" + name)) LOG.warn("Legacy block renderer for {} failed drawing cracks; they follow the block's own look", name, e);
                return null;
            }
            // only a place that fails again when it is drawn again counts toward giving the class up: a chunk section may hold dozens of such
            // blocks, and one passing failure of each would have switched the handler off for the rest of the session
            boolean lasting = FAILED_DRAWS.failed(pos.asLong());
            if (lasting) BROKEN.failed(name);
            if (FAILED.add((lasting ? "threw again:" : "threw:") + name)) {
                LOG.error("Legacy block renderer for {} failed{}; this block keeps its generated model until it is drawn again (render id {}, tile entity at {}: {})",
                        name, lasting ? " again" : "", renderId, pos, describeTile(level, pos), e);
            }
            return null;
        } finally {
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.mcc$set$worldRenderPass(-1);
            tessellator.setTranslation(0, 0, 0);
            try {
                if (started && tessellator.isDrawing) tessellator.draw();
            } finally {
                try {
                    org.kylebeep.legacyconnector.compat.gtnhlib.MeshTessellator.end(libraryTessellator);
                } finally {
                    RenderContext.endCapture();
                }
            }
        }
        if (beside && capture.size() == 0) return NOBODY;
        List<BakedQuad> quads = IsbrhQuads.bake(capture, 0, capture.size(), pos.getX() - ox, pos.getY(), pos.getZ() - oz, getParticleIcon(ModelData.EMPTY), cracks == null);
        return beside ? new Beside(quads) : quads;
    }

    /** Null outside a world. */
    private static legacyconnector.v1_7_10.net.minecraft.world.World clientWorld() {
        var client = net.minecraft.client.Minecraft.getInstance();
        return client == null || client.level == null ? null : legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(client.level);
    }

    private static org.kylebeep.legacyconnector.core.LegacyModRecord modOf(Block block) {
        if (block == null || !(block.mcc$modern instanceof net.minecraft.world.level.block.Block modern)) return null;
        String ns = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern).getNamespace();
        return org.kylebeep.legacyconnector.core.LegacyMods.find(ns);
    }

    /** The 1.4.7 sprite sheet a block names ({@code getTextureFile}) when the pack cut it into tiles, else null (every later version). */
    private static String ownSheet147(Block block) {
        try {
            String own = block.getTextureFile();
            // a block that never named a sheet reads the default /terrain.png: 1.7.10 blocks have no sheet, their quads carry atlas UVs
            if (!block.mcc$hasTextureFile() && "/terrain.png".equals(own)) return null;
            return own != null && org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.isCutSheet(own) ? own : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * The faces of a full opaque legacy cube that the modern pipeline shows but the legacy renderer left out, drawn as 1.7.10's
     * standard cube face with the block's world icon. The modern neighbour of such a face culls its own face against the cube
     * (the block occludes), so a face the handler skips is a hole through the terrain: the sky shows through. That happens where
     * 1.7.10's view of a neighbour ({@code shouldSideBeRendered}: its {@code isOpaqueCube}) and the modern one
     * ({@code Block.shouldRenderFace}: occlusion shapes) disagree, or where the handler skipped the face for its own pass logic.
     */
    private List<BakedQuad> fillMissingFaces(BlockAndTintGetter level, BlockPos pos, BlockState state, List<BakedQuad> solid, List<BakedQuad> translucent) {
        int missing = 0;
        try {
            if (!state.canOcclude()) return List.of();
            BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
            for (Direction d : DIRECTIONS) {
                next.setWithOffset(pos, d);
                if (!net.minecraft.world.level.block.Block.shouldRenderFace(state, level, pos, d, next)) continue;
                // A block with a cut-out pass is covered by that pass alone: a second-pass overlay on the face (ChromatiCraft's glowing
                // rune edges) is no base, and counting it left the stone out when the base pass was missing.
                if (pass0 ? covers(solid, d) : covers(translucent, d)) continue;
                missing |= 1 << d.get3DDataValue();
            }
        } catch (RuntimeException | LinkageError e) {
            return List.of();
        }
        if (missing == 0) return List.of();
        if (FAILED.add("filled:" + block.getClass().getName())) {
            LOG.info("Legacy block renderer for {} left out visible faces of its full cube (sides {} at {}); they are drawn as standard faces",
                    block.getClass().getName(), Integer.toBinaryString(missing), pos);
        }
        // The stand-in calls the block's canRenderInPass, which sets the pass field of the mod's handler: it holds that handler's lock,
        // or it flips the pass of another thread's draw in progress.
        ISimpleBlockRenderingHandler real = currentHandler();
        List<BakedQuad> faces = capture(new MissingFaces(missing), real != null ? real : this, level, pos, pass0 ? 0 : 1, null);
        return faces == null ? List.of() : faces;
    }

    private static final Direction[] DIRECTIONS = Direction.values();

    /**
     * Whether the block's face {@code d} is drawn (positions are relative to the block): some quad lies in its plane, or the quads near it together
     * leave no gap in it, as a side drawn as a rough surface does (ChromatiCraft's geode ores: 64 slanted pieces, none of them in the plane; the
     * flat standard face laid over them hid all but their tips).
     */
    static boolean covers(List<BakedQuad> quads, Direction d) {
        int axis = d.getAxis().ordinal();
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            boolean onPlane = true;
            for (int i = 0; i < 4 && onPlane; i++) onPlane = Math.abs(Float.intBitsToFloat(v[i * stride + axis]) - plane) < 1.0F / 32.0F;
            if (onPlane) return true;
        }
        return coveredTogether(quads, d);
    }

    /** Points along each edge at which a rough side is looked at, and how deep below the face it may lie there. */
    private static final int SAMPLES = 16;
    private static final float ROUGH_DEPTH = 0.5F;

    /** Whether every sample point of the face has a quad less than {@link #ROUGH_DEPTH} below it, looking straight at the face. */
    private static boolean coveredTogether(List<BakedQuad> quads, Direction d) {
        int axis = d.getAxis().ordinal(), across = (axis + 1) % 3, up = (axis + 2) % 3;
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0F : 0.0F;
        boolean[] seen = new boolean[SAMPLES * SAMPLES];
        int left = seen.length;
        float[] x = new float[4], y = new float[4], depth = new float[4];
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            float nearest = Float.POSITIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                x[i] = Float.intBitsToFloat(v[i * stride + across]) * SAMPLES - 0.5F;
                y[i] = Float.intBitsToFloat(v[i * stride + up]) * SAMPLES - 0.5F;
                depth[i] = Math.abs(Float.intBitsToFloat(v[i * stride + axis]) - plane);
                nearest = Math.min(nearest, depth[i]);
            }
            if (nearest >= ROUGH_DEPTH) continue;
            left -= mark(seen, x, y, depth, 0, 1, 2) + mark(seen, x, y, depth, 0, 2, 3);
            if (left == 0) return true;
        }
        return false;
    }

    /** Marks the sample points inside one triangle (either way round) that lie near enough to the face; answers how many were new. */
    private static int mark(boolean[] seen, float[] x, float[] y, float[] depth, int a, int b, int c) {
        float area = (x[b] - x[a]) * (y[c] - y[a]) - (x[c] - x[a]) * (y[b] - y[a]);
        if (Math.abs(area) < 1.0E-4F) return 0; // seen edge on
        int x0 = Math.max(0, (int) Math.ceil(Math.min(x[a], Math.min(x[b], x[c])) - 1.0E-3F));
        int x1 = Math.min(SAMPLES - 1, (int) Math.floor(Math.max(x[a], Math.max(x[b], x[c])) + 1.0E-3F));
        int y0 = Math.max(0, (int) Math.ceil(Math.min(y[a], Math.min(y[b], y[c])) - 1.0E-3F));
        int y1 = Math.min(SAMPLES - 1, (int) Math.floor(Math.max(y[a], Math.max(y[b], y[c])) + 1.0E-3F));
        int added = 0;
        for (int py = y0; py <= y1; py++) {
            for (int px = x0; px <= x1; px++) {
                if (seen[py * SAMPLES + px]) continue;
                float wb = ((px - x[a]) * (y[c] - y[a]) - (x[c] - x[a]) * (py - y[a])) / area;
                float wc = ((x[b] - x[a]) * (py - y[a]) - (px - x[a]) * (y[b] - y[a])) / area;
                if (wb < -1.0E-3F || wc < -1.0E-3F || wb + wc > 1.001F) continue;
                if (depth[a] + wb * (depth[b] - depth[a]) + wc * (depth[c] - depth[a]) >= ROUGH_DEPTH) continue;
                seen[py * SAMPLES + px] = true;
                added++;
            }
        }
        return added;
    }

    /** Draws the faces in {@code mask} (bit = legacy side) as RenderBlocks' standard cube faces with the block's world icons. */
    private static final class MissingFaces implements ISimpleBlockRenderingHandler {
        private static final float[] SHADE = {0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F};
        private final int mask;

        MissingFaces(int mask) {
            this.mask = mask;
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, Block block, int modelId,
                RenderBlocks renderer) {
            var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
            int c = 0xFFFFFF;
            try {
                c = block.colorMultiplier(world, x, y, z) & 0xFFFFFF;
            } catch (RuntimeException e) {
                c = 0xFFFFFF;
            }
            float r = (c >> 16 & 255) / 255.0F, g = (c >> 8 & 255) / 255.0F, b = (c & 255) / 255.0F;
            t.mcc$standardFaces(true);
            for (int side = 0; side < 6; side++) {
                if ((mask & 1 << side) == 0) continue;
                float shade = SHADE[side];
                if (c != 0xFFFFFF) {
                    t.setColorOpaque_F(r * shade, g * shade, b * shade);
                } else {
                    t.mcc$setColorState(-1L);
                    t.mcc$noteFaceColor(shade);
                }
                var icon = renderer.getBlockIcon(block, world, x, y, z, side);
                switch (side) {
                    case 0 -> renderer.renderFaceYNeg(block, x, y, z, icon);
                    case 1 -> renderer.renderFaceYPos(block, x, y, z, icon);
                    case 2 -> renderer.renderFaceZNeg(block, x, y, z, icon);
                    case 3 -> renderer.renderFaceZPos(block, x, y, z, icon);
                    case 4 -> renderer.renderFaceXNeg(block, x, y, z, icon);
                    default -> renderer.renderFaceXPos(block, x, y, z, icon);
                }
            }
            t.mcc$standardFaces(false);
            return true;
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 0;
        }
    }

    /** Whether the legacy tile entity at the position is drawn by a tile entity special renderer. */
    private static boolean hasTileRenderer(BlockAndTintGetter level, BlockPos pos) {
        try {
            var te = BlockAccessView.of(level).getTileEntity(pos.getX(), pos.getY(), pos.getZ());
            return te != null && legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance
                    .getSpecialRendererByClass(te.getClass()) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** For the log: the legacy tile entity the handler sees at the position ("null" makes most pipe renderers draw nothing or throw). */
    private static String describeTile(BlockAndTintGetter level, BlockPos pos) {
        try {
            var te = BlockAccessView.of(level).getTileEntity(pos.getX(), pos.getY(), pos.getZ());
            return te == null ? "null" : te.getClass().getName();
        } catch (RuntimeException | LinkageError e) {
            return "lookup failed: " + e;
        }
    }

    /**
     * How far a coordinate is moved toward the origin for the handler: 0 within a million blocks (normal worlds draw as they
     * always did), else a multiple of 65536 (blocks keep their position within chunks and regions; what is left is below
     * 65536, where a float still resolves 1/256 of a block).
     */
    static int relocation(int c) {
        return c > -(1 << 20) && c < 1 << 20 ? 0 : c & ~0xFFFF;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, net.minecraft.client.renderer.RenderType renderType) {
        List<BakedQuad> quads = data.get(QUADS);
        if (quads == null) return super.getQuads(state, side, rand, data, renderType);
        if (side != null) return List.of();
        if (renderType == null) {
            List<BakedQuad> translucent = data.get(TRANSLUCENT_QUADS);
            if (translucent == null || translucent.isEmpty()) return quads;
            List<BakedQuad> all = new java.util.ArrayList<>(quads);
            all.addAll(translucent);
            return all;
        }
        return renderType == net.minecraft.client.renderer.RenderType.translucent() ? data.get(TRANSLUCENT_QUADS) : quads;
    }

    @Override
    public net.neoforged.neoforge.client.ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        if (!pass0) {
            // a block of the translucent pass alone may have faces that must be drawn before it (see IsbrhQuads.underlays)
            List<BakedQuad> quads = data.get(QUADS);
            if (quads != null && !quads.isEmpty()) return BOTH;
        }
        return renderTypes;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }
}
