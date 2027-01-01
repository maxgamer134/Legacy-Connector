package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.IRenderChunkFactory;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 ViewFrustum: the grid of render chunks around the camera. The 1.21 game keeps that grid itself (its sections, placed by the game), so
 * the game's frustum ({@link RenderGlobal#viewFrustum}) is a view of it: its chunks are views of the game's sections and it moves nothing.
 * What it does keep is 1.12's stream of changes: every section the game marks dirty passes through {@link #markBlocksForUpdate} with the
 * section's block range, as 1.12's RenderGlobal passed block changes, so a mod that hooks it (SecurityCraft marks its camera feeds' own
 * chunks there) hears them. A mod's own call marks the game's sections.
 */
public class ViewFrustum {
    protected final RenderGlobal renderGlobal;
    protected final World world;
    protected int countChunksY;
    protected int countChunksX;
    protected int countChunksZ;
    /** A change the game made is being passed on: the game's sections are marked already. */
    private static boolean mcc$fromGame;

    public ViewFrustum(World worldIn, int renderDistanceChunks, RenderGlobal renderGlobalIn, IRenderChunkFactory renderChunkFactory) {
        this.renderGlobal = renderGlobalIn;
        this.world = worldIn;
        this.setCountChunksXYZ(renderDistanceChunks);
        this.createRenderChunks(renderChunkFactory);
    }

    /** Whether the factory is none or one of 1.12.2's two: the game's sections stand for their chunks. */
    static boolean mcc$gamesOwn(IRenderChunkFactory factory) {
        return factory == null || factory.getClass() == legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.VboChunkFactory.class
                || factory.getClass() == legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ListChunkFactory.class;
    }

    /** The game places its own sections, none are made here for it; a mod's factory makes the whole grid, in 1.12.2's order. */
    protected void createRenderChunks(IRenderChunkFactory renderChunkFactory) {
        if (mcc$gamesOwn(renderChunkFactory)) return;
        mcc$own = new RenderChunk[countChunksX * countChunksY * countChunksZ];
        mcc$ofFactory = true;
        int made = 0;
        for (int x = 0; x < countChunksX; x++) {
            for (int y = 0; y < countChunksY; y++) {
                for (int z = 0; z < countChunksZ; z++) {
                    RenderChunk chunk = renderChunkFactory.create(world, renderGlobal, made++);
                    mcc$own[(z * countChunksY + y) * countChunksX + x] = chunk;
                    if (chunk != null) chunk.setPosition(x * 16, y * 16, z * 16);
                }
            }
        }
    }

    /** The grid was made by a mod's factory: a change marks its chunks too. */
    private boolean mcc$ofFactory;

    private void mcc$markOwn(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean immediate) {
        for (int x = Math.floorDiv(minX, 16); x <= Math.floorDiv(maxX, 16); x++)
            for (int y = Math.max(0, Math.floorDiv(minY, 16)); y <= Math.min(countChunksY - 1, Math.floorDiv(maxY, 16)); y++)
                for (int z = Math.floorDiv(minZ, 16); z <= Math.floorDiv(maxZ, 16); z++) {
                    RenderChunk chunk = mcc$own[(Math.floorMod(z, countChunksZ) * countChunksY + y) * countChunksX + Math.floorMod(x, countChunksX)];
                    if (chunk != null) chunk.setNeedsUpdate(immediate);
                }
    }

    /** Frees the buffers of the chunks a mod put in the grid itself; the game's sections are the game's to free. */
    public void deleteGlResources() {
        if (mcc$own != null) for (RenderChunk chunk : mcc$own) if (chunk != null) chunk.deleteGlResources();
    }

    protected void setCountChunksXYZ(int renderDistanceChunks) {
        int i = renderDistanceChunks * 2 + 1;
        this.countChunksX = i;
        this.countChunksY = 16;
        this.countChunksZ = i;
    }

    /**
     * Phantom: the grid's chunks ({@link #mcc$get$renderChunks}): views of the game's sections, in the game's grid order, or the ones a mod's own grid was
     * given (a subclass that makes them in {@link #createRenderChunks}).
     */
    @Deprecated
    public RenderChunk[] renderChunks;

    private RenderChunk[] mcc$own; // no initialiser: the constructor fills it through createRenderChunks

    public static RenderChunk[] mcc$get$renderChunks(ViewFrustum f) {
        if (f.mcc$own != null) return f.mcc$own;
        var lr = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (lr == null || lr.viewArea == null) return new RenderChunk[0];
        var sections = lr.viewArea.sections;
        RenderChunk[] out = new RenderChunk[sections.length];
        for (int i = 0; i < sections.length; i++) out[i] = sections[i] == null ? null : RenderChunk.mcc$view(sections[i]);
        return out;
    }

    public static void mcc$set$renderChunks(ViewFrustum f, RenderChunk[] chunks) {
        f.mcc$own = chunks;
    }

    /** Moves the chunks a mod put in the grid itself around the viewer, those that fell out on one side to the other; the game moves its own sections. */
    public void updateChunkPositions(double viewEntityX, double viewEntityZ) {
        if (mcc$own == null) return;
        int x = net.minecraft.util.Mth.floor(viewEntityX) - 8, z = net.minecraft.util.Mth.floor(viewEntityZ) - 8;
        int blocks = countChunksX * 16;
        for (int i = 0; i < countChunksX; i++) {
            int bx = getBaseCoordinate(x, blocks, i);
            for (int k = 0; k < countChunksZ; k++) {
                int bz = getBaseCoordinate(z, blocks, k);
                for (int j = 0; j < countChunksY; j++) {
                    int at = (k * countChunksY + j) * countChunksX + i;
                    if (at < mcc$own.length && mcc$own[at] != null) mcc$own[at].setPosition(bx, j * 16, bz);
                }
            }
        }
    }

    private int getBaseCoordinate(int center, int blocks, int index) {
        int at = index * 16;
        int over = at - center + blocks / 2;
        if (over < 0) over -= blocks - 1;
        return at - over / blocks * blocks;
    }

    /** Marks the render chunks of a block range for an update: the game's sections in it. */
    public void markBlocksForUpdate(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean updateImmediately) {
        if (mcc$ofFactory) mcc$markOwn(minX, minY, minZ, maxX, maxY, maxZ, updateImmediately);
        if (mcc$fromGame) return;
        var lr = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        if (lr == null) return;
        mcc$fromGame = true;
        try {
            for (int sx = Math.floorDiv(minX, 16); sx <= Math.floorDiv(maxX, 16); sx++)
                for (int sy = Math.floorDiv(minY, 16); sy <= Math.floorDiv(maxY, 16); sy++)
                    for (int sz = Math.floorDiv(minZ, 16); sz <= Math.floorDiv(maxZ, 16); sz++)
                        lr.setSectionDirty(sx, sy, sz);
        } finally {
            mcc$fromGame = false;
        }
    }

    /** The game marked a section dirty: passed on as 1.12 passed a block change, with the section's block range. */
    public void mcc$gameMarked(int sectionX, int sectionY, int sectionZ, boolean immediate) {
        if (mcc$fromGame) return;
        mcc$fromGame = true;
        try {
            int x = sectionX << 4, y = sectionY << 4, z = sectionZ << 4;
            markBlocksForUpdate(x, y, z, x + 15, y + 15, z + 15, immediate);
        } finally {
            mcc$fromGame = false;
        }
    }

    /** The chunk of the grid that stands for the position: null only above and below it, a position beside the grid wraps around. */
    protected RenderChunk getRenderChunk(BlockPos pos) {
        if (mcc$own != null) {
            int y = Math.floorDiv(pos.getY(), 16);
            if (y < 0 || y >= countChunksY) return null;
            int at = (Math.floorMod(Math.floorDiv(pos.getZ(), 16), countChunksZ) * countChunksY + y) * countChunksX
                    + Math.floorMod(Math.floorDiv(pos.getX(), 16), countChunksX);
            return at < mcc$own.length ? mcc$own[at] : null;
        }
        var lr = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        var section = lr == null || lr.viewArea == null ? null : lr.viewArea.getRenderSectionAt(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()));
        return section == null ? null : RenderChunk.mcc$view(section);
    }
}
