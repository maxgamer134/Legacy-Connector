package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RegionRenderCacheBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.VisGraph;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.ChunkCache;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of 1.12.2's {@code RenderChunk.rebuildChunk} that decide how the blocks of a chunk are drawn, and geometry of a mod's own for the whole
 * chunk. They work on the chunk building threads, and with every chunk builder:
 * <ul>
 * <li>The block loop ({@link #LAYER_ASKED}, {@link #BLOCK_ASKED}, {@link #LAYER_BUFFER}, {@link #BLOCK_DRAWN}, {@link #BLOCK_ANSWER}): each block is asked through
 * {@link MeshReplaced1122}, which hands the chunk builder (the game's, Sodium's, Embeddium's) a model with what the hooks drew.</li>
 * <li>The start of the loop ({@link #BLOCKS_START}): NeoForge's {@link AddSectionGeometryEvent}, the game's own place for more geometry in a section, which
 * Sodium runs too. The hook gets 1.12.2's buffers, one per layer; their quads go into the section.</li>
 * <li>The places of {@link CoremodSitesR8B1122} (tile entities found, layers finished and uploaded) come from the game's compile; where another builder does
 * the work they are run from here, with a {@link RenderChunk} that stands for the place.</li>
 * </ul>
 * Each place does nothing unless the loader listed a hook for it. Nothing here knows a mod.
 */
public final class CoremodSitesChunk1122 {
    private CoremodSitesChunk1122() {}

    private static final String R = "net/minecraft/client/renderer/";
    private static final String REBUILD = R + "chunk/RenderChunk.func_178581_b(FFFLnet/minecraft/client/renderer/chunk/ChunkCompileTaskGenerator;)V#";
    private static final String RENDER_BLOCK = "func_175018_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/IBlockAccess;"
            + "Lnet/minecraft/client/renderer/BufferBuilder;)Z";

    /** In place of {@code block.canRenderInLayer(state, layer)}: whether the block is drawn in the layer. Values: the block, its state, the layer. */
    public static final Site LAYER_ASKED = CoremodSites.site("block's layer in a compiled chunk", new Class<?>[] {Block.class, IBlockState.class, BlockRenderLayer.class},
            REBUILD + "replace:canRenderInLayer(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockRenderLayer;)Z").returns(boolean.class);
    /** After a layer took the block: false leaves the block out of it. Value: the state. */
    public static final Site BLOCK_ASKED = CoremodSites.site("block left out of a compiled chunk", new Class<?>[] {IBlockState.class},
            REBUILD + "after:istore 21").returns(boolean.class);
    /** {@code RegionRenderCacheBuilder.getWorldRendererByLayerId}, at the end: the buffer the next block is drawn into. Value: the buffer. */
    public static final Site LAYER_BUFFER = CoremodSites.site("layer buffer of a compiled chunk", new Class<?>[] {BufferBuilder.class},
            R + "RegionRenderCacheBuilder.func_179039_a(I)Lnet/minecraft/client/renderer/BufferBuilder;#tail").returns(void.class);
    /** In place of {@code dispatcher.renderBlock(...)}. Values: the dispatcher, the state, its place, the chunk's blocks, the buffer, the layer. */
    public static final Site BLOCK_DRAWN = CoremodSites.site("block drawn in a compiled chunk",
            new Class<?>[] {BlockRendererDispatcher.class, IBlockState.class, BlockPos.class, IBlockAccess.class, BufferBuilder.class, BlockRenderLayer.class},
            REBUILD + "replace:" + RENDER_BLOCK).returns(boolean.class);
    /** The answer of {@code renderBlock}, whether the layer is used. Values: the answer, the block. */
    public static final Site BLOCK_ANSWER = CoremodSites.site("block drawn in a compiled chunk or not", new Class<?>[] {boolean.class, Block.class},
            REBUILD + "after:invokevirtual net/minecraft/client/renderer/BlockRendererDispatcher." + RENDER_BLOCK).returns(boolean.class);
    /**
     * Before the block loop. Values: the chunk, the camera x, y, z, the task (with a buffer per layer), the compiled chunk, the first and the last block, the
     * world, the chunk's blocks, the visibility graph, the tile entities drawn from anywhere, the layers used, the dispatcher.
     */
    public static final Site BLOCKS_START = CoremodSites.site("blocks of a compiled chunk about to be drawn",
            new Class<?>[] {RenderChunk.class, float.class, float.class, float.class, ChunkCompileTaskGenerator.class, CompiledChunk.class, BlockPos.class, BlockPos.class,
                    World.class, IBlockAccess.class, VisGraph.class, HashSet.class, boolean[].class, BlockRendererDispatcher.class},
            REBUILD + "after:aload 8").returns(void.class).plain();
    /** {@code RenderGlobal.loadRenderers}: every chunk is about to be built anew. Value: the renderer. */
    public static final Site CHUNKS_RELOADED = CoremodSites.site("all chunks built anew", new Class<?>[] {RenderGlobal.class},
            R + "RenderGlobal.func_72712_a()V#after:aload 0").returns(void.class);

    /** {@code WorldClient.showBarrierParticles}, after a block's {@code randomDisplayTick}. Values: the world, the state, its place. */
    public static final Site DISPLAY_TICKED = CoremodSites.site("block's display tick done", new Class<?>[] {World.class, IBlockState.class, BlockPos.class},
            "net/minecraft/client/multiplayer/WorldClient.func_184153_a(IIIILjava/util/Random;ZLnet/minecraft/util/math/BlockPos$MutableBlockPos;)V"
                    + "#after:invokevirtual net/minecraft/block/Block.func_180655_c(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;"
                    + "Lnet/minecraft/util/math/BlockPos;Ljava/util/Random;)V").returns(void.class);
    /**
     * {@code RenderGlobal.drawBlockDamageTexture}, before the cracks of a block are drawn: a hook that answers false drew them. Values: the tessellator, its buffer,
     * the block's place and state, the world, the sprite, the dispatcher.
     */
    public static final Site CRACKS_ASKED = CoremodSites.site("block cracks asked for", new Class<?>[] {Tessellator.class, BufferBuilder.class, BlockPos.class, IBlockState.class,
            WorldClient.class, TextureAtlasSprite.class, BlockRendererDispatcher.class},
            R + "RenderGlobal.func_174981_a(Lnet/minecraft/client/renderer/Tessellator;Lnet/minecraft/client/renderer/BufferBuilder;Lnet/minecraft/entity/Entity;F)V#after:aload 26")
            .returns(boolean.class);

    /** Whether a hook has a say in how a block is drawn into a chunk (fixed at start). */
    private static boolean blocks = LAYER_ASKED.listed() || BLOCK_ASKED.listed() || LAYER_BUFFER.listed() || BLOCK_DRAWN.listed() || BLOCK_ANSWER.listed();

    public static boolean blocks() {
        return blocks;
    }

    /** Initialises the places and, when something is to be drawn into whole sections, listens for them. */
    public static void register(IEventBus gameBus) {
        if (BLOCKS_START.listed() || CoremodSitesR8B1122.COMPILE) gameBus.addListener(AddSectionGeometryEvent.class, CoremodSitesChunk1122::gather);
    }

    // ---- one block in one layer

    /** Whether the layer takes the block. */
    public static boolean accepts(IBlockState state, BlockRenderLayer layer) {
        Block block = state.getBlock();
        if (LAYER_ASKED.listed() && LAYER_ASKED.active()) {
            Object[] answer = LAYER_ASKED.answer(block, state, layer);
            if (answer != null && answer[0] instanceof Boolean said) return said;
        }
        return block.canRenderInLayer(state, layer);
    }

    /** Whether a hook leaves the block out of the layer that took it. */
    public static boolean leftOut(IBlockState state) {
        return BLOCK_ASKED.listed() && BLOCK_ASKED.active() && BLOCK_ASKED.vetoes(state);
    }

    /** The buffer is the one the next block is drawn into. */
    public static void handedOut(BufferBuilder buffer) {
        if (LAYER_BUFFER.listed() && LAYER_BUFFER.active()) LAYER_BUFFER.fire(buffer);
    }

    /** Draws the block into the buffer; whether the layer counts as used then. */
    public static boolean draw(BlockRendererDispatcher dispatcher, IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder buffer, BlockRenderLayer layer) {
        boolean drawn;
        Object[] answer = BLOCK_DRAWN.listed() && BLOCK_DRAWN.active() ? BLOCK_DRAWN.answer(dispatcher, state, pos, world, buffer, layer) : null;
        if (answer != null && answer[0] instanceof Boolean said) drawn = said;
        else drawn = dispatcher.renderBlock(state, pos, world, buffer);
        return BLOCK_ANSWER.listed() && BLOCK_ANSWER.active() && BLOCK_ANSWER.modify(0, drawn, state.getBlock()) instanceof Boolean said ? said : drawn;
    }

    // ---- a whole section

    /** What the client thread sees of a section that is to be built: 1.12.2 took its copy of the blocks there too. */
    record Section(Level level, net.minecraft.core.BlockPos origin, Cache cache, List<BlockEntity> tiles, Set<BlockRenderLayer> layers) {}

    /** The chunk and a border of a block: states and light are read from the chunk builder's own copy once it works. */
    static final class Cache extends ChunkCache {
        private IBlockAccess copy;

        Cache(World world, BlockPos from, BlockPos to) {
            super(world, from, to, 1);
        }

        Cache reading(IBlockAccess copy) {
            this.copy = copy;
            return this;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return copy == null ? super.getBlockState(pos) : copy.getBlockState(pos);
        }

        @Override
        public int getCombinedLight(BlockPos pos, int lightValue) {
            return copy == null ? super.getCombinedLight(pos, lightValue) : copy.getCombinedLight(pos, lightValue);
        }
    }

    private static void gather(AddSectionGeometryEvent event) {
        boolean start = BLOCKS_START.listed() && BLOCKS_START.active();
        if (!start && !CoremodSitesR8B1122.COMPILE) return;
        Level level = event.getLevel();
        net.minecraft.core.BlockPos origin = event.getSectionOrigin().immutable();
        Section section = section(level, origin);
        if (section != null) event.addRenderer(context -> draw(section, start, context));
    }

    /** Null for a section 1.12.2 did not build: nothing but air in it and around it. */
    static Section section(Level level, net.minecraft.core.BlockPos origin) {
        int index = level.getSectionIndex(origin.getY());
        if (index < 0 || index >= level.getSectionsCount()) return null;
        BlockPos from = new BlockPos(origin.getX(), origin.getY(), origin.getZ());
        Cache cache = new Cache(WorldBridge1122.wrap(level), from.add(-1, -1, -1), from.add(16, 16, 16));
        if (cache.isEmpty()) return null;
        LevelChunk chunk = level.getChunk(SectionPos.blockToSectionCoord(origin.getX()), SectionPos.blockToSectionCoord(origin.getZ()));
        List<BlockEntity> tiles = new ArrayList<>(0);
        Set<BlockRenderLayer> layers = EnumSet.noneOf(BlockRenderLayer.class);
        if (CoremodSitesR8B1122.COMPILE) {
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                int y = be.getBlockPos().getY();
                if (y >= origin.getY() && y < origin.getY() + 16) tiles.add(be);
            }
            // every kind of block of the section is shown to the question; a section with too many of them answers without showing any
            boolean unknown = chunk.getSection(index).maybeHas(state -> {
                layersOf(state, layers);
                return false;
            });
            if (unknown) layers.addAll(EnumSet.allOf(BlockRenderLayer.class));
        }
        return new Section(level, origin, cache, tiles, layers);
    }

    private static void layersOf(BlockState state, Set<BlockRenderLayer> layers) {
        if (!state.isAir()) {
            for (RenderType type : ItemBlockRenderTypes.getRenderLayers(state)) add(layers, type);
        }
        if (!state.getFluidState().isEmpty()) add(layers, ItemBlockRenderTypes.getRenderLayer(state.getFluidState()));
    }

    private static void add(Set<BlockRenderLayer> layers, RenderType type) {
        BlockRenderLayer layer = CompiledChunk.mcc$layer(type);
        if (layer != null) layers.add(layer);
    }

    /** On the chunk building thread, after the game's or another builder's blocks are in the section. */
    private static void draw(Section section, boolean start, AddSectionGeometryEvent.SectionRenderingContext context) {
        try {
            section.cache.reading(WorldBridge1122.access(context.getRegion()));
            RenderChunk building = CoremodSitesR8B1122.building(section.origin);
            RenderChunk chunk = building != null ? building : standsFor(section.level, section.origin);
            if (start) start(chunk, section, context::getOrCreateChunkBuffer);
            // the game's own compile runs these places itself
            if (building == null && CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.builtElsewhere(chunk, section.origin, section.tiles, section.layers, context::getOrCreateChunkBuffer);
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("running the chunk compile hooks", e);
        }
    }

    private static final ThreadLocal<RegionRenderCacheBuilder> BUFFERS = ThreadLocal.withInitial(RegionRenderCacheBuilder::mcc$small);

    /** {@link #BLOCKS_START}: what the hooks drew into the layers' buffers goes into the section. */
    static void start(RenderChunk chunk, Section section, java.util.function.Function<RenderType, com.mojang.blaze3d.vertex.VertexConsumer> layers) {
        RegionRenderCacheBuilder buffers = BUFFERS.get();
        abort(buffers);
        net.minecraft.core.BlockPos origin = section.origin;
        BlockPos from = new BlockPos(origin.getX(), origin.getY(), origin.getZ());
        Vec3 camera = CoremodSitesR8B1122.camera();
        double cx = camera == null ? origin.getX() + 8.0D : camera.x, cy = camera == null ? origin.getY() + 8.0D : camera.y, cz = camera == null ? origin.getZ() + 8.0D : camera.z;
        double dx = origin.getX() + 8.0D - cx, dy = origin.getY() + 8.0D - cy, dz = origin.getZ() + 8.0D - cz;
        var task = new ChunkCompileTaskGenerator(chunk, ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, dx * dx + dy * dy + dz * dz);
        CompiledChunk compiled = new CompiledChunk();
        task.setCompiledChunk(compiled);
        task.setRegionRenderCacheBuilder(buffers);
        task.setStatus(ChunkCompileTaskGenerator.Status.COMPILING);
        try {
            BLOCKS_START.fire(chunk, (float) cx, (float) cy, (float) cz, task, compiled, from, from.add(15, 15, 15), section.cache.mcc$world(), section.cache, new VisGraph(),
                    new HashSet<>(), new boolean[BlockRenderLayer.values().length], dispatcher());
            for (BlockRenderLayer layer : BlockRenderLayer.values()) {
                RenderType type = CompiledChunk.mcc$type(layer);
                BufferBuilder buffer = buffers.getWorldRendererByLayer(layer);
                if (type == null || buffer.getVertexCount() < 4) continue;
                CoremodSitesR8B1122.append(buffer, layers.apply(type));
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(null);
            abort(buffers);
        }
    }

    /** The renderer blocks are drawn with: a mod's that is in place, or the game's. */
    static BlockRendererDispatcher dispatcher() {
        var minecraft = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var own = minecraft == null ? null : minecraft.blockRenderDispatcher;
        return own == null ? BlockRendererDispatcher.mcc$instance() : own;
    }

    private static void abort(RegionRenderCacheBuilder buffers) {
        for (BlockRenderLayer layer : BlockRenderLayer.values()) if (CompiledChunk.mcc$type(layer) != null) buffers.getWorldRendererByLayer(layer).mcc$abort();
    }

    /** The chunks that stand for the places another chunk builder works on, for as long as legacy code keeps them. */
    private static final ConcurrentMap<Long, RenderChunk> STANDING = new com.google.common.collect.MapMaker().weakValues().makeMap();

    static RenderChunk standsFor(Level level, net.minecraft.core.BlockPos origin) {
        World world = WorldBridge1122.wrap(level);
        RenderChunk known = STANDING.get(origin.asLong());
        if (known != null && known.getWorld() == world) return known;
        RenderChunk made = new RenderChunk(world, RenderGlobal.mcc$instance(), 0);
        made.setPosition(origin.getX(), origin.getY(), origin.getZ());
        STANDING.put(origin.asLong(), made);
        return made;
    }

    /** {@link #DISPLAY_TICKED}: a block near the player had its display tick. */
    public static void displayTicked(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos, BlockState state) {
        if (!DISPLAY_TICKED.active()) return;
        IBlockState legacy = StatesBridge1122.toLegacy(state);
        if (legacy != null) DISPLAY_TICKED.fire(WorldBridge1122.wrap(level), legacy, BlockPos.mcc$of(pos));
    }

    /**
     * {@link #CRACKS_ASKED}, in the legacy drawing that has the world's corner at its origin: the tessellator is open as 1.12.2 had it (block format, no colour of
     * its own, over the block by the darkening blend), and what a hook put into it is drawn here.
     */
    static boolean cracksDrawn(IBlockState state, BlockPos pos, TextureAtlasSprite sprite, World world) {
        if (!(world instanceof WorldClient client)) return false;
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getTextureManager()
                .bindTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.SRC_COLOR, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.enableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 0.5F);
        GlStateManager.doPolygonOffset(-3.0F, -3.0F);
        GlStateManager.enablePolygonOffset();
        GlStateManager.alphaFunc(516, 0.1F);
        GlStateManager.enableAlpha();
        try {
            buffer.begin(7, DefaultVertexFormats.BLOCK);
            buffer.noColor();
            boolean taken = CRACKS_ASKED.vetoes(tessellator, buffer, pos, state, client, sprite, dispatcher());
            if (buffer.isDrawing) tessellator.draw();
            return taken;
        } finally {
            if (buffer.isDrawing) buffer.mcc$abort();
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            GlStateManager.disableBlend();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /** The game's renderer is about to build every chunk anew. */
    public static void reloaded() {
        STANDING.clear();
        if (CHUNKS_RELOADED.listed() && CHUNKS_RELOADED.active()) CHUNKS_RELOADED.fire(RenderGlobal.mcc$instance());
    }
}
