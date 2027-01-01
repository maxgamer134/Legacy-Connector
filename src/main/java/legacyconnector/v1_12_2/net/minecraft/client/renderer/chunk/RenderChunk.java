package legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk;

import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexBuffer;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesChunk1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;

/**
 * 1.12.2 RenderChunk: one 16x16x16 section of the chunk renderer. In the 1.21 game each section is a {@code SectionRenderDispatcher.RenderSection}; a
 * RenderChunk here is a view of one ({@link #mcc$view}, one view per section for its whole life, so legacy code that keys maps by the RenderChunk sees
 * the same object every frame), reading its position, compiled state and dirty flags from it. A RenderChunk that legacy code creates itself is detached
 * (its own position, nothing compiled). The section is held weakly: views live in a weak map keyed by the section, which must not keep it alive.
 *
 * <p>The chunk renderer's coremod hook places of 1.12.2 ({@code CoremodSitesR8B1122}) hand these views to legacy hooks at 1.21's places: drawing a section
 * layer, moving a section, compiling, uploading and resorting it.
 */
public class RenderChunk {
    public static int renderChunksUpdated;

    private static final ConcurrentMap<SectionRenderDispatcher.RenderSection, RenderChunk> MCC_VIEWS = new MapMaker().weakKeys().makeMap();

    private final WeakReference<SectionRenderDispatcher.RenderSection> mcc$section;
    private final int mcc$index;
    private final ReentrantLock mcc$lockCompileTask = new ReentrantLock();
    private final BlockPos.MutableBlockPos mcc$detachedPosition = new BlockPos.MutableBlockPos(-1, -1, -1);
    private volatile Position mcc$position;
    private int mcc$frameIndex = -1;
    /** What {@link #mcc$get$position} hands out for a view: one object for the view's life, as 1.12's field was. */
    private final BlockPos.MutableBlockPos mcc$viewPosition = new BlockPos.MutableBlockPos(-1, -1, -1);
    /** Detached: the compiled chunk legacy code set. */
    private CompiledChunk mcc$detachedCompiled = CompiledChunk.DUMMY;
    /** Detached: 1.12's update flags (a new chunk needs its first compile). */
    private volatile boolean mcc$detachedDirty = true;
    private volatile boolean mcc$detachedImmediate;
    /** Detached: the renderer took this chunk from the compile queue at its present place, so it answers with what was compiled there. */
    private volatile boolean mcc$detachedTaken;
    /** Detached and outside the game's grid: the section compiled and drawn for it in a second view. Render thread. */
    private org.kylebeep.legacyconnector.client.DetachedSection mcc$own;
    /** A view: the last compiled section seen and its view; a compile's fresh compiled chunk waiting for the section it produced. */
    private SectionRenderDispatcher.CompiledSection mcc$seen;
    private CompiledChunk mcc$seenView;
    private CompiledChunk mcc$pending;
    /** Detached: the world and the renderer legacy code made the chunk for. */
    private World mcc$world;
    private RenderGlobal mcc$renderGlobal;
    /** Detached and compiled by the mod's own {@link #rebuildChunk}: a buffer per layer (made when first asked for) and the global tile entities. */
    private VertexBuffer[] mcc$vertexBuffers;
    private final java.util.Set<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> mcc$globalTileEntities = new java.util.HashSet<>();
    private static final ClassValue<Boolean> MCC_COMPILES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != RenderChunk.class; c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.name().equals("rebuildChunk") && m.count() == 4 && m.takes(3, ChunkCompileTaskGenerator.class))) return true;
            }
            return false;
        }
    };

    /** Whether the class is of a 1.8 mod: its chunk's own list holds the tile entities that are drawn from anywhere too. */
    private static final ClassValue<Boolean> MCC_KEEPS_GLOBAL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(type).startsWith("1.8");
        }
    };

    private static final class Position {
        final long key;
        final BlockPos pos;

        Position(long key, BlockPos pos) {
            this.key = key;
            this.pos = pos;
        }
    }

    public RenderChunk(World worldIn, RenderGlobal renderGlobalIn, int indexIn) {
        mcc$world = worldIn;
        mcc$renderGlobal = renderGlobalIn;
        mcc$section = null;
        mcc$index = indexIn;
    }

    /** 1.8's constructor: made at its position. */
    public RenderChunk(World worldIn, RenderGlobal renderGlobalIn, BlockPos posIn, int indexIn) {
        this(worldIn, renderGlobalIn, indexIn);
        if (posIn != null) setPosition(posIn); // none: a mod's 1.8 chunk maker asked through 1.12's create(world, renderer, index), which places it next
    }

    private RenderChunk(SectionRenderDispatcher.RenderSection section) {
        mcc$section = new WeakReference<>(section);
        mcc$index = section.index;
    }

    /** The view of a 1.21 section (the same object for the section's whole life). */
    public static RenderChunk mcc$view(SectionRenderDispatcher.RenderSection section) {
        RenderChunk view = MCC_VIEWS.get(section);
        return view != null ? view : MCC_VIEWS.computeIfAbsent(section, RenderChunk::new);
    }

    /** The 1.21 section this is a view of, or null (detached, or the section is gone). */
    public SectionRenderDispatcher.RenderSection mcc$section() {
        return mcc$section == null ? null : mcc$section.get();
    }

    /**
     * Whether legacy code compiles this chunk: one it made itself, of a class with its own {@link #rebuildChunk} (a view of a world that is not
     * the client's: a building plan drawn over the terrain). The dispatcher then runs 1.12's compile and upload; every other chunk is compiled
     * by the game's section compiler. That includes one whose class overrides something else only, such as {@link #createRegionRenderCache}: it shows
     * the game's section of its place.
     */
    public boolean mcc$compilesItself() {
        return mcc$section == null && MCC_COMPILES.get(getClass());
    }

    /** Phantom: the world the chunk shows ({@link #mcc$get$world}). */
    @Deprecated
    public World world;

    public static World mcc$get$world(RenderChunk rc) {
        return rc.mcc$section == null ? rc.mcc$world
                : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    public static void mcc$set$world(RenderChunk rc, World value) {
        if (rc.mcc$section == null) rc.mcc$world = value;
    }

    /** Phantom: the lock of {@link #getLockCompileTask}. */
    @Deprecated
    public ReentrantLock lockCompileTask;

    public static ReentrantLock mcc$get$lockCompileTask(RenderChunk rc) {
        return rc.mcc$lockCompileTask;
    }

    /** The world the chunk was made for; a view's is the client's world. */
    public World getWorld() {
        return mcc$section == null ? mcc$world
                : legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** Phantom: {@link #getCompiledChunk}. */
    @Deprecated
    public CompiledChunk compiledChunk;
    /** Phantom: the frame the chunk was last found visible in ({@link #setFrameIndex}). */
    @Deprecated
    public int frameIndex;
    /** Phantom: {@link #getPosition}. */
    @Deprecated
    public BlockPos.MutableBlockPos position;

    public static CompiledChunk mcc$get$compiledChunk(RenderChunk rc) {
        return rc.getCompiledChunk();
    }

    public static void mcc$set$compiledChunk(RenderChunk rc, CompiledChunk compiled) {
        rc.setCompiledChunk(compiled);
    }

    public static int mcc$get$frameIndex(RenderChunk rc) {
        return rc.mcc$frameIndex;
    }

    public static void mcc$set$frameIndex(RenderChunk rc, int frame) {
        rc.mcc$frameIndex = frame;
    }

    public static BlockPos.MutableBlockPos mcc$get$position(RenderChunk rc) {
        if (rc.mcc$section == null) return rc.mcc$detachedPosition;
        BlockPos at = rc.getPosition();
        BlockPos.MutableBlockPos position = rc.mcc$viewPosition;
        if (!position.equals(at)) position.setPos(at.getX(), at.getY(), at.getZ());
        return position;
    }

    public static void mcc$set$position(RenderChunk rc, BlockPos.MutableBlockPos position) {
        rc.setPosition(position);
    }

    /** The index of the section in the renderer's grid. */
    public int mcc$index() {
        return mcc$index;
    }

    /**
     * Phantom: the section's box in the world ({@link #mcc$get$boundingBox}): the 1.21 section's box for a view, the box at the position
     * legacy code gave a detached chunk ({@link #setPosition}).
     */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB boundingBox;

    public static legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB mcc$get$boundingBox(RenderChunk rc) {
        SectionRenderDispatcher.RenderSection section = rc.mcc$section();
        if (section != null) {
            net.minecraft.world.phys.AABB b = section.getBoundingBox();
            return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        }
        BlockPos p = rc.mcc$detachedPosition;
        return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(p.getX(), p.getY(), p.getZ(), p.getX() + 16, p.getY() + 16, p.getZ() + 16);
    }

    /** The box follows the section's position; setting it does nothing (1.12 set it only from setPosition). */
    public static void mcc$set$boundingBox(RenderChunk rc, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box) {
    }

    /**
     * Phantom: the 1.12 compile task of this chunk while one is queued or running ({@link #mcc$get$compileTask}). The 1.21 game compiles its
     * sections in its own tasks, which are no 1.12 task: null, which 1.12 code reads as "no compile in flight" (it may ask for one).
     */
    @Deprecated
    public ChunkCompileTaskGenerator compileTask;

    public static ChunkCompileTaskGenerator mcc$get$compileTask(RenderChunk rc) {
        return rc.mcc$task;
    }

    public static void mcc$set$compileTask(RenderChunk rc, ChunkCompileTaskGenerator task) {
        if (rc.mcc$compilesItself()) rc.mcc$task = task;
    }

    /** Compiled by legacy code ({@link #mcc$compilesItself}): the task made last, under {@link #mcc$lockCompileTask}. */
    private ChunkCompileTaskGenerator mcc$task;

    /** Ends the chunk's task if it is not done: what it still compiles is thrown away. */
    protected void finishCompileTask() {
        mcc$lockCompileTask.lock();
        try {
            if (mcc$task != null && mcc$task.getStatus() != ChunkCompileTaskGenerator.Status.DONE) {
                mcc$task.finish();
                mcc$task = null;
            }
        } finally {
            mcc$lockCompileTask.unlock();
        }
    }

    /** Ends the chunk's task and forgets what was compiled. */
    public void stopCompileTask() {
        finishCompileTask();
        if (mcc$section == null) setCompiledChunk(CompiledChunk.DUMMY);
    }

    /** A new task to compile the chunk, in place of the one before. */
    public ChunkCompileTaskGenerator makeCompileTaskChunk() {
        mcc$lockCompileTask.lock();
        try {
            finishCompileTask();
            var task = new ChunkCompileTaskGenerator(this, ChunkCompileTaskGenerator.Type.REBUILD_CHUNK, getDistanceSq());
            if (mcc$compilesItself()) mcc$task = task;
            return task;
        } finally {
            mcc$lockCompileTask.unlock();
        }
    }

    /** A new task to sort the translucent layer; null while a task waits, which will do that too. */
    public ChunkCompileTaskGenerator makeCompileTaskTransparency() {
        mcc$lockCompileTask.lock();
        try {
            if (mcc$task != null && mcc$task.getStatus() == ChunkCompileTaskGenerator.Status.PENDING) return null;
            finishCompileTask();
            var task = new ChunkCompileTaskGenerator(this, ChunkCompileTaskGenerator.Type.RESORT_TRANSPARENCY, getDistanceSq());
            task.setCompiledChunk(getCompiledChunk());
            if (mcc$compilesItself()) mcc$task = task;
            return task;
        } finally {
            mcc$lockCompileTask.unlock();
        }
    }

    /**
     * 1.12 freed the chunk's vertex buffers and stopped its compile. A view's section belongs to the game (its buffers stay); a detached chunk
     * loses what legacy code compiled into it.
     */
    public void deleteGlResources() {
        if (mcc$section == null) {
            finishCompileTask();
            synchronized (this) {
                mcc$detachedCompiled = CompiledChunk.DUMMY;
                mcc$detachedTaken = false;
            }
            if (mcc$vertexBuffers != null) {
                for (VertexBuffer buffer : mcc$vertexBuffers) buffer.deleteGlBuffers();
                mcc$vertexBuffers = null;
            }
            if (mcc$own != null) {
                if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) mcc$releaseOwn();
                else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(this::mcc$releaseOwn);
            }
        }
    }

    public BlockPos getPosition() {
        SectionRenderDispatcher.RenderSection section = mcc$section();
        if (section == null) return mcc$detachedPosition;
        net.minecraft.core.BlockPos origin = section.getOrigin();
        int x = origin.getX(), y = origin.getY(), z = origin.getZ();
        long key = net.minecraft.core.BlockPos.asLong(x, y, z);
        Position p = mcc$position;
        if (p == null || p.key != key) mcc$position = p = new Position(key, new BlockPos(x, y, z));
        return p.pos;
    }

    /** 1.12 repositioned its chunks through this; the sections of the 1.21 game are placed by the game, so a view ignores it. */
    public void setPosition(int x, int y, int z) {
        if (mcc$section != null) return;
        if (x != mcc$detachedPosition.getX() || y != mcc$detachedPosition.getY() || z != mcc$detachedPosition.getZ()) {
            // coremod hook site (no-op unless listed)
            if (CoremodSitesR8B1122.SECTION_MOVED.listed() && CoremodSitesR8B1122.SECTION_MOVED.active()) CoremodSitesR8B1122.SECTION_MOVED.fire(this, x, y, z);
            if (mcc$compilesItself()) stopCompileTask(); // what was or is being compiled belongs to the old place
            mcc$detachedPosition.setPos(x, y, z);
            mcc$detachedTaken = false;
            if (mcc$own != null) mcc$own.moveTo(x, y, z);
        }
    }

    /** 1.8's form. */
    public void setPosition(BlockPos pos) {
        setPosition(pos.getX(), pos.getY(), pos.getZ());
    }

    public BlockPos getBlockPosOffset16(EnumFacing facing) {
        SectionRenderDispatcher.RenderSection section = mcc$section();
        if (section == null) {
            return new BlockPos(mcc$detachedPosition.getX() + facing.getXOffset() * 16, mcc$detachedPosition.getY() + facing.getYOffset() * 16,
                    mcc$detachedPosition.getZ() + facing.getZOffset() * 16);
        }
        net.minecraft.core.BlockPos p = section.getRelativeOrigin(net.minecraft.core.Direction.from3DDataValue(facing.getIndex()));
        return new BlockPos(p.getX(), p.getY(), p.getZ());
    }

    public boolean setFrameIndex(int frameIndexIn) {
        if (mcc$frameIndex == frameIndexIn) return false;
        mcc$frameIndex = frameIndexIn;
        return true;
    }

    /** 1.21 owns the section's vertex buffers (and their format): legacy code gets none, except for a chunk a mod made. Render thread. */
    public VertexBuffer getVertexBufferByLayer(int layer) {
        if (mcc$section != null) return null;
        if (mcc$vertexBuffers == null) {
            mcc$vertexBuffers = new VertexBuffer[BlockRenderLayer.values().length];
            for (int i = 0; i < mcc$vertexBuffers.length; i++) mcc$vertexBuffers[i] = new VertexBuffer(DefaultVertexFormats.BLOCK);
        }
        return mcc$vertexBuffers[layer];
    }

    /** The blocks a compile reads: the chunk with a border of a block. A mod answers with a cache of its own world here. */
    protected legacyconnector.v1_12_2.net.minecraft.world.ChunkCache createRegionRenderCache(World worldIn, BlockPos from, BlockPos to, int subtract) {
        return new legacyconnector.v1_12_2.net.minecraft.client.renderer.RegionRenderCache(worldIn, from, to, subtract); // 1.8.9's type, for its subclasses that call super
    }

    /**
     * 1.12's compile of the chunk: its blocks into the task's buffers, layer by layer, and its tile entities and visibility into the task's
     * compiled chunk. It runs for a chunk legacy code compiles itself ({@link #mcc$compilesItself}, through the mod's override).
     */
    public void rebuildChunk(float x, float y, float z, ChunkCompileTaskGenerator generator) {
        CompiledChunk compiled = new CompiledChunk();
        BlockPos from = new BlockPos(getPosition());
        BlockPos to = from.add(15, 15, 15);
        legacyconnector.v1_12_2.net.minecraft.world.ChunkCache cache;
        generator.getLock().lock();
        try {
            if (generator.getStatus() != ChunkCompileTaskGenerator.Status.COMPILING) return;
            cache = createRegionRenderCache(mcc$get$world(this), from.add(-1, -1, -1), to.add(1, 1, 1), 1);
            generator.setCompiledChunk(compiled);
        } finally {
            generator.getLock().unlock();
        }
        VisGraph graph = new VisGraph();
        java.util.HashSet<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> global = new java.util.HashSet<>();
        java.util.List<Object> found = new java.util.ArrayList<>(0); // what the hooks of TILE_FOUND collect for those of BLOCKS_DONE
        if (!cache.isEmpty()) {
            renderChunksUpdated++;
            BlockRenderLayer[] layers = BlockRenderLayer.values();
            boolean[] used = new boolean[layers.length];
            var dispatcher = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().getBlockRendererDispatcher();
            BlockRenderLayer before = legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();
            if (CoremodSitesChunk1122.BLOCKS_START.listed() && CoremodSitesChunk1122.BLOCKS_START.active()) {
                CoremodSitesChunk1122.BLOCKS_START.fire(this, x, y, z, generator, compiled, from, to, mcc$get$world(this), cache, graph, global, used, dispatcher);
            }
            try {
                for (BlockPos.MutableBlockPos pos : BlockPos.getAllInBoxMutable(from, to)) {
                    var state = cache.getBlockState(pos);
                    var block = state.getBlock();
                    if (state.isOpaqueCube()) graph.setOpaqueCube(pos);
                    if (block.hasTileEntity(state)) {
                        var tile = cache.getTileEntity(new BlockPos(pos), legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.EnumCreateEntityType.CHECK);
                        if (tile != null) {
                            if (CoremodSitesR8B1122.TILE_FOUND.listed() && CoremodSitesR8B1122.TILE_FOUND.active()) CoremodSitesR8B1122.TILE_FOUND.fire(found, tile);
                            var renderer = legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance.getRenderer(tile);
                            if (renderer != null) {
                                // one that is drawn from anywhere is the renderer's alone since 1.9; 1.8.9 kept it in the chunk's list as well
                                boolean everywhere = renderer.isGlobalRenderer(tile);
                                if (everywhere) global.add(tile);
                                if (!everywhere || MCC_KEEPS_GLOBAL.get(getClass())) compiled.addTileEntity(tile);
                            }
                        }
                    }
                    for (BlockRenderLayer layer : layers) {
                        if (!CoremodSitesChunk1122.accepts(state, layer)) continue;
                        legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(layer);
                        if (CoremodSitesChunk1122.leftOut(state)) continue;
                        if (block.getDefaultState().getRenderType() == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.INVISIBLE) continue;
                        BufferBuilder buffer = generator.getRegionRenderCacheBuilder().getWorldRendererByLayerId(layer.ordinal());
                        if (!compiled.isLayerStarted(layer)) {
                            compiled.setLayerStarted(layer);
                            preRenderBlocks(buffer, from);
                        }
                        used[layer.ordinal()] |= CoremodSitesChunk1122.draw(dispatcher, state, pos, cache, buffer, layer);
                    }
                    legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(null);
                }
            } finally {
                legacyconnector.v1_12_2.net.minecraftforge.client.ForgeHooksClient.setRenderLayer(before);
            }
            for (BlockRenderLayer layer : layers) {
                if (used[layer.ordinal()]) compiled.setLayerUsed(layer);
                if (compiled.isLayerStarted(layer)) postRenderBlocks(layer, x, y, z, generator.getRegionRenderCacheBuilder().getWorldRendererByLayer(layer), compiled);
            }
        }
        if (CoremodSitesR8B1122.BLOCKS_DONE.listed() && CoremodSitesR8B1122.BLOCKS_DONE.active()) CoremodSitesR8B1122.BLOCKS_DONE.fire(this, found);
        compiled.setVisibility(graph.computeVisibility());
        mcc$lockCompileTask.lock();
        try {
            java.util.Set<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> added = new java.util.HashSet<>(global);
            java.util.Set<legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity> removed = new java.util.HashSet<>(mcc$globalTileEntities);
            added.removeAll(mcc$globalTileEntities);
            removed.removeAll(global);
            mcc$globalTileEntities.clear();
            mcc$globalTileEntities.addAll(global);
            if (mcc$renderGlobal != null) mcc$renderGlobal.updateTileEntities(removed, added);
        } finally {
            mcc$lockCompileTask.unlock();
        }
    }

    /** 1.12 drew a chunk a millionth larger around its middle, against gaps between chunks. */
    public void multModelviewMatrix() {
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.translate(-8.0F, -8.0F, -8.0F);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.scale(1.000001F, 1.000001F, 1.000001F);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.translate(8.0F, 8.0F, 8.0F);
    }

    public ReentrantLock getLockCompileTask() {
        return mcc$lockCompileTask;
    }

    /** Squared distance of the section's centre to the camera. */
    public double getDistanceSq() {
        BlockPos pos = getPosition();
        net.minecraft.world.phys.Vec3 camera = CoremodSitesR8B1122.camera();
        if (camera == null) return 0.0D;
        double dx = pos.getX() + 8.0D - camera.x, dy = pos.getY() + 8.0D - camera.y, dz = pos.getZ() + 8.0D - camera.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public synchronized CompiledChunk getCompiledChunk() {
        SectionRenderDispatcher.RenderSection section = mcc$section();
        if (section == null) return mcc$section == null ? mcc$detachedCompiled() : CompiledChunk.DUMMY;
        SectionRenderDispatcher.CompiledSection compiled = section.getCompiled();
        if (compiled == null || compiled == SectionRenderDispatcher.CompiledSection.UNCOMPILED) return CompiledChunk.DUMMY;
        return mcc$viewOf(compiled);
    }

    private CompiledChunk mcc$viewOf(SectionRenderDispatcher.CompiledSection compiled) {
        if (compiled != mcc$seen) {
            CompiledChunk pending = mcc$pending;
            mcc$pending = null;
            mcc$seenView = pending != null ? pending.mcc$attach(compiled) : CompiledChunk.mcc$view(compiled);
            mcc$seen = compiled;
        }
        return mcc$seenView;
    }

    /** The renderer takes this chunk from the compile queue. */
    public void mcc$takenForCompile() {
        if (mcc$section == null) mcc$detachedTaken = true;
    }

    /**
     * Detached: what legacy code compiled into this chunk, else (once the renderer took it for compiling) the compiled section of its place: the one made
     * for it outside the game's grid, or the game's own. Legacy code reads from it which layers and faces the chunk has.
     */
    private CompiledChunk mcc$detachedCompiled() {
        if (mcc$detachedCompiled != CompiledChunk.DUMMY || !mcc$detachedTaken) return mcc$detachedCompiled;
        org.kylebeep.legacyconnector.client.DetachedSection own = mcc$own;
        SectionRenderDispatcher.CompiledSection compiled = own != null ? own.compiled()
                : org.kylebeep.legacyconnector.client.SecondWorldView.gameCompiledAt(mcc$detachedPosition.getX(), mcc$detachedPosition.getY(),
                        mcc$detachedPosition.getZ());
        return compiled == null ? CompiledChunk.DUMMY : mcc$viewOf(compiled);
    }

    public synchronized void setCompiledChunk(CompiledChunk compiledChunkIn) {
        if (mcc$section == null) mcc$detachedCompiled = compiledChunkIn;
        else mcc$pending = compiledChunkIn; // becomes the view of the section the game compiles next
    }

    /** A compile of the section finished with this legacy compiled chunk: it becomes the view of the section's next compiled state. */
    public synchronized void mcc$compiled(CompiledChunk compiled) {
        mcc$pending = compiled;
    }

    public void setNeedsUpdate(boolean immediate) {
        if (mcc$section == null) {
            mcc$detachedImmediate |= immediate;
            mcc$detachedDirty = true;
            org.kylebeep.legacyconnector.client.DetachedSection own = mcc$own;
            if (own != null) own.markDirty();
            return;
        }
        SectionRenderDispatcher.RenderSection section = mcc$section();
        if (section != null) section.setDirty(immediate);
    }

    public void clearNeedsUpdate() {
        if (mcc$section == null) {
            mcc$detachedDirty = false;
            mcc$detachedImmediate = false;
            return;
        }
        SectionRenderDispatcher.RenderSection section = mcc$section();
        if (section != null) section.setNotDirty();
    }

    public boolean needsUpdate() {
        if (mcc$section == null) return mcc$detachedDirty;
        SectionRenderDispatcher.RenderSection section = mcc$section();
        return section != null && section.isDirty();
    }

    public boolean needsImmediateUpdate() {
        if (mcc$section == null) return mcc$detachedDirty && mcc$detachedImmediate;
        SectionRenderDispatcher.RenderSection section = mcc$section();
        return section != null && section.isDirty() && section.isDirtyFromPlayer();
    }

    /**
     * Detached: the section compiled and drawn for this chunk in a second view while it is outside the game's grid (made on first use, render
     * thread); null for a view of a game section.
     */
    public org.kylebeep.legacyconnector.client.DetachedSection mcc$own() {
        if (mcc$section != null) return null;
        if (mcc$own == null) {
            mcc$own = org.kylebeep.legacyconnector.client.DetachedSection.create(this, mcc$detachedPosition.getX(), mcc$detachedPosition.getY(),
                    mcc$detachedPosition.getZ());
        }
        return mcc$own;
    }

    /** Detached: the section made for this chunk, if any. */
    public org.kylebeep.legacyconnector.client.DetachedSection mcc$ownIfAny() {
        return mcc$own;
    }

    /** Detached: frees the section made for this chunk (its place is in the game's grid now, or the chunk was freed). Render thread. */
    public void mcc$releaseOwn() {
        org.kylebeep.legacyconnector.client.DetachedSection own = mcc$own;
        mcc$own = null;
        if (own != null) own.release();
    }

    /** 1.12: starts a layer's buffer (quads in the block format) with its origin at the section's corner. */
    public void preRenderBlocks(BufferBuilder buffer, BlockPos pos) {
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        buffer.setTranslation(-pos.getX(), -pos.getY(), -pos.getZ());
    }

    /** 1.12: ends a layer's buffer; the translucent layer is sorted for the camera and its vertex state kept. */
    public void postRenderBlocks(BlockRenderLayer layer, float x, float y, float z, BufferBuilder buffer, CompiledChunk compiled) {
        // coremod hook site (no-op unless listed)
        if (CoremodSitesR8B1122.POST_RENDER.listed() && CoremodSitesR8B1122.POST_RENDER.active()) CoremodSitesR8B1122.POST_RENDER.fire(this, layer, x, y, z, buffer, compiled);
        if (layer == BlockRenderLayer.TRANSLUCENT && !compiled.isLayerEmpty(layer) && buffer.getVertexFormat() != null) {
            buffer.sortVertexData(x, y, z);
            compiled.setState(buffer.getVertexState());
        }
        if (buffer.isDrawing) buffer.finishDrawing();
    }

    /** 1.12: sorts the translucent layer again for a new camera position. */
    public void resortTransparency(float x, float y, float z, ChunkCompileTaskGenerator generator) {
        // coremod hook site (no-op unless listed): such a hook does the whole resort itself
        if (CoremodSitesR8B1122.RESORT.listed() && CoremodSitesR8B1122.RESORT.active()) {
            CoremodSitesR8B1122.RESORT.fire(this, x, y, z, generator);
            return;
        }
        CompiledChunk compiled = generator.getCompiledChunk();
        if (compiled == null || compiled.getState() == null || compiled.isLayerEmpty(BlockRenderLayer.TRANSLUCENT) || generator.getRegionRenderCacheBuilder() == null) return;
        BufferBuilder buffer = generator.getRegionRenderCacheBuilder().getWorldRendererByLayer(BlockRenderLayer.TRANSLUCENT);
        preRenderBlocks(buffer, getPosition());
        buffer.setVertexState(compiled.getState());
        postRenderBlocks(BlockRenderLayer.TRANSLUCENT, x, y, z, buffer, compiled);
    }
}
