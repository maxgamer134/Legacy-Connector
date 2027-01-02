package legacyconnector.v1_7_10.net.minecraft.world.chunk;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A chunk with nothing in it that ignores every change (what a provider returns for a chunk it does not have). */
public class EmptyChunk extends Chunk {
    public EmptyChunk(World world, int x, int z) {
        super(world, x, z);
        // 1.7.10's constructor left both unset: "no terrain here" is what a generator that reads isTerrainPopulated of the result goes by
        mcc$set$isTerrainPopulated(this, false);
        isLightPopulated = false;
    }

    /** The provider's answer for a chunk that is not loaded (a mod's own {@code new EmptyChunk} stays empty). */
    private boolean mcc$provided;

    public EmptyChunk mcc$standInForUnloaded() {
        mcc$provided = true;
        return this;
    }

    /**
     * 1.7.10 had no chunk without its blocks: code that asked for one got it loaded, or made. A stand-in answers for a chunk that is not loaded; once the
     * real one is there it passes everything on to it. With {@code load} (a write, or the sections taken to write into) it is loaded now: metadata and tile
     * entities written into the stand-in were lost. Null when this is no stand-in, off the server's thread, during generation, or while the chunk is not to
     * be had.
     */
    private Chunk mcc$real(boolean load) {
        if (!mcc$provided || worldObj == null || !(worldObj.mcc$level() instanceof net.minecraft.server.level.ServerLevel sl) || !sl.getServer().isSameThread()) return null;
        if (!org.kylebeep.legacyconnector.core.ReadyChunks.ready(sl, xPosition, zPosition)) {
            if (!load || !World.mcc$loadForStandIn(sl, xPosition, zPosition)) return null;
        } else if (load) {
            org.kylebeep.legacyconnector.core.StandInLoads.written(sl, xPosition, zPosition);
        }
        Chunk real = worldObj.mcc$chunkOrNull(xPosition, zPosition);
        return real instanceof EmptyChunk ? null : real;
    }

    @Override
    public boolean isAtLocation(int x, int z) {
        return x == xPosition && z == zPosition;
    }

    @Override
    public int getHeightValue(int x, int z) {
        Chunk real = mcc$real(false);
        return real != null ? real.getHeightValue(x, z) : 0;
    }

    @Override
    public void generateHeightMap() {
    }

    @Override
    public void generateSkylightMap() {
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Chunk real = mcc$real(false);
        return real != null ? real.getBlock(x, y, z) : Blocks.air;
    }

    @Override
    public int getBlockLightOpacity(int x, int y, int z) {
        return 255;
    }

    @Override
    /** The SRG name of {@link #setBlockIDWithMetadata} (1.7.10's mappings name it {@code setBlockIDWithMetadata}); shim code still calls this one. */
    public boolean func_150807_a(int x, int y, int z, Block block, int meta) {
        return setBlockIDWithMetadata(x, y, z, block, meta);
    }

    public boolean setBlockIDWithMetadata(int x, int y, int z, Block block, int meta) {
        Chunk real = mcc$real(true);
        if (real != null) return real.func_150807_a(x, y, z, block, meta);
        mcc$rawStorageWrite(x, y, z, block == null ? Blocks.air : block, meta);
        return true;
    }

    /**
     * A generator that writes {@code ExtendedBlockStorage} of a chunk it got from {@code getChunkFromChunkCoords} outside the generation
     * region (giant trees cut at the 3x3 area): the write goes through the world, which queues it for the chunk (DeferredGenWrites).
     */
    @Override
    public void mcc$rawStorageWrite(int x, int y, int z, Block block, int meta) {
        Chunk real = mcc$real(true);
        if (real != null) {
            real.mcc$rawStorageWrite(x, y, z, block, meta);
            return;
        }
        if (worldObj == null || y < worldObj.mcc$buildBottom() || y >= worldObj.mcc$buildTop()) return;
        try {
            int wx = (xPosition << 4) + (x & 15), wz = (zPosition << 4) + (z & 15);
            if (block != null) World.mcc$ownSetBlock(worldObj, wx, y, wz, block, meta < 0 ? 0 : meta, 2);
            else if (meta >= 0) World.mcc$ownSetMetadata(worldObj, wx, y, wz, meta, 2);
        } catch (RuntimeException e) {
            // never break a generator over a write that has no place to go
        }
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        Chunk real = mcc$real(false);
        return real != null ? real.getBlockMetadata(x, y, z) : 0;
    }

    @Override
    public boolean setBlockMetadata(int x, int y, int z, int meta) {
        Chunk real = mcc$real(true);
        return real != null && real.setBlockMetadata(x, y, z, meta);
    }

    @Override
    public int getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        return 0;
    }

    @Override
    public void setLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z, int value) {
    }

    @Override
    public int getBlockLightValue(int x, int y, int z, int skylightSubtracted) {
        return 0;
    }

    @Override
    public void addEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
    }

    @Override
    public void removeEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
    }

    @Override
    public boolean canBlockSeeTheSky(int x, int y, int z) {
        Chunk real = mcc$real(false);
        return real != null && real.canBlockSeeTheSky(x, y, z);
    }

    @Override
    /** The SRG name of {@link #getBlockTileEntityInChunk} (1.7.10's mappings name it {@code getBlockTileEntityInChunk}); shim code still calls this one. */
    public TileEntity func_150806_e(int x, int y, int z) {
        return getBlockTileEntityInChunk(x, y, z);
    }

    public TileEntity getBlockTileEntityInChunk(int x, int y, int z) {
        Chunk real = mcc$real(false);
        return real != null ? real.func_150806_e(x, y, z) : null;
    }

    @Override
    public void addTileEntity(TileEntity te) {
        Chunk real = te == null ? null : mcc$real(true);
        if (real != null) real.addTileEntity(te);
    }

    @Override
    public void setBlockTileEntityInChunk(int x, int y, int z, TileEntity te) {
        Chunk real = te == null ? null : mcc$real(true);
        if (real != null) real.setBlockTileEntityInChunk(x, y, z, te);
    }

    @Override
    public void removeTileEntity(int x, int y, int z) {
        Chunk real = mcc$real(false);
        if (real != null) real.removeTileEntity(x, y, z);
    }

    @Override
    public void onChunkLoad() {
    }

    @Override
    public void onChunkUnload() {
    }

    @Override
    public void setChunkModified() {
        Chunk real = mcc$real(false);
        if (real != null) real.setChunkModified();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] getBlockStorageArray() {
        Chunk real = mcc$real(true);
        return real != null ? real.getBlockStorageArray() : super.getBlockStorageArray();
    }

    @Override
    public void setStorageArrays(legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] storage) {
        Chunk real = storage == null ? null : mcc$real(true);
        if (real != null) real.setStorageArrays(storage);
        else super.setStorageArrays(storage);
    }

    @Override
    public void removeEntityAtIndex(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int section) {
    }

    @Override
    public void getEntitiesWithinAABBForEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity except, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, java.util.List out,
            legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
    }

    @Override
    public void getEntitiesOfTypeWithinAAAB(Class type, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, java.util.List out,
            legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
    }

    @Override
    public boolean needsSaving(boolean all) {
        return false;
    }

    @Override
    public Random getRandomWithSeed(long seed) {
        if (worldObj == null) return new Random(seed);
        int x = xPosition, z = zPosition; // the products overflow as int, as in every chunk
        return new Random(worldObj.getSeed() + (long) (x * x * 4987142) + (long) (x * 5947611) + (long) (z * z) * 4392871L + (long) (z * 389711) ^ seed);
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public boolean getAreLevelsEmpty(int minY, int maxY) {
        return true;
    }
}
