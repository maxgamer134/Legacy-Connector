package legacyconnector.v1_12_2.net.minecraft.world.chunk.storage;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.NibbleArray;

/**
 * 1.12.2 16-block-high chunk section. A section of a chunk ({@code Chunk.getBlockStorageArray}) reads and writes through that
 * chunk (the modern chunk, or a generator's primer); one a mod creates keeps its own states and light until it is put into a chunk
 * ({@code ChunkSections1122}), from then on it is that chunk's section.
 */
public class ExtendedBlockStorage {
    private int yBase;
    private volatile Chunk mcc$chunk;
    /** The height of the section in its chunk: the slot it sits in, which is what 1.12 went by. */
    private int mcc$bottom;
    /** The states of a section that belongs to no chunk. A mod may set it from outside ({@link #mcc$set$data}), also on a section made without a constructor. */
    private BlockStateContainer mcc$own;
    private NibbleArray blockLight = new NibbleArray();
    private NibbleArray skyLight;
    private int mcc$blocks;
    /** The states as 1.8's char array, when they were read and whether that still holds ({@code StateIds189.data}). */
    public char[] mcc$chars;
    public long mcc$charsAt;
    public boolean mcc$charsRead;

    public ExtendedBlockStorage(int y, boolean storeSkylight) {
        this.yBase = y;
        this.mcc$own = new BlockStateContainer();
        if (storeSkylight) this.skyLight = new NibbleArray();
    }

    /** A view of the section of a chunk starting at {@code y}. */
    public ExtendedBlockStorage(Chunk chunk, int y) {
        this.yBase = y;
        this.mcc$bottom = y;
        this.mcc$chunk = chunk;
        this.skyLight = new NibbleArray();
    }

    /** The light of a mod's own world, for a section of a chunk there; null for any other. */
    private org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122 mcc$ownWorldLight() {
        return mcc$chunk == null || mcc$bottom < 0 || mcc$bottom >= 256 ? null : mcc$chunk.mcc$ownLight();
    }

    /** Hands the light of a section a mod made itself to the chunk of its own world that takes the section. */
    public void mcc$lightInto(org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122 light, int section) {
        if (mcc$chunk != null) return;
        if (skyLight != null) light.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, section, skyLight);
        if (blockLight != null) light.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, section, blockLight);
    }

    private static IBlockState air() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
    }

    /** A mod put this section into a chunk, which has taken over its blocks: it shows the chunk from now on. */
    public void mcc$bind(Chunk chunk, int bottom) {
        mcc$bottom = bottom;
        mcc$charsRead = false;
        mcc$chunk = chunk;
        mcc$own = null;
    }

    public IBlockState get(int x, int y, int z) {
        BlockStateContainer own = mcc$own;
        if (mcc$chunk != null) return mcc$chunk.getBlockState(x & 15, mcc$bottom + (y & 15), z & 15);
        return own == null ? air() : own.get(x, y, z);
    }

    /** 1.8: the block there, without its state. */
    public legacyconnector.v1_12_2.net.minecraft.block.Block getBlockByExtId(int x, int y, int z) {
        return get(x, y, z).getBlock();
    }

    public void set(int x, int y, int z, IBlockState state) {
        mcc$charsRead = false;
        BlockStateContainer own = mcc$own;
        if (mcc$chunk != null) {
            mcc$chunk.mcc$setStored(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((mcc$chunk.x << 4) + (x & 15), mcc$bottom + (y & 15),
                    (mcc$chunk.z << 4) + (z & 15)), state);
            return;
        }
        if (own == null) mcc$own = own = new BlockStateContainer();
        if (!mcc$isAir(own.get(x, y, z))) mcc$blocks--;
        if (!mcc$isAir(state)) mcc$blocks++;
        own.set(x, y, z, state == null ? air() : state);
    }

    private static boolean mcc$isAir(IBlockState state) {
        return state == null || state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR;
    }

    public boolean isEmpty() {
        if (mcc$chunk != null) return mcc$chunk.isEmptyBetween(mcc$bottom, mcc$bottom + 15);
        return mcc$blocks == 0;
    }

    /** Phantom: {@link #mcc$get$blockRefCount}, how many blocks of the section are not air. */
    @Deprecated
    public int blockRefCount;

    public static int mcc$get$blockRefCount(ExtendedBlockStorage s) {
        return s.mcc$chunk != null ? s.mcc$chunk.mcc$filledBlocks(s.mcc$bottom) : s.mcc$blocks;
    }

    public static void mcc$set$blockRefCount(ExtendedBlockStorage s, int value) {
        s.mcc$blocks = value;
    }

    /** Phantom: the number of blocks of the section that tick randomly (the modern chunk section counts them itself). */
    @Deprecated
    public int tickRefCount;

    public static int mcc$get$tickRefCount(ExtendedBlockStorage s) {
        return s.needsRandomTick() ? 1 : 0;
    }

    public static void mcc$set$tickRefCount(ExtendedBlockStorage s, int value) {
    }

    public boolean needsRandomTick() {
        return !isEmpty();
    }

    /** The chunk this section is a view of (null for a section a mod made on its own). */
    public Chunk mcc$chunk() {
        return mcc$chunk;
    }

    public int getYLocation() {
        return yBase;
    }

    public void setSkyLight(int x, int y, int z, int value) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, mcc$bottom >> 4).set(x, y, z, value);
        else if (skyLight != null) skyLight.set(x, y, z, value);
    }

    public int getSkyLight(int x, int y, int z) {
        if (mcc$chunk != null && mcc$chunk.getWorld() != null) {
            return mcc$chunk.getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY,
                    new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((mcc$chunk.x << 4) + x, mcc$bottom + y, (mcc$chunk.z << 4) + z));
        }
        return skyLight == null ? 0 : skyLight.get(x, y, z);
    }

    public void setBlockLight(int x, int y, int z, int value) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, mcc$bottom >> 4).set(x, y, z, value);
        else blockLight.set(x, y, z, value);
    }

    public int getBlockLight(int x, int y, int z) {
        if (mcc$chunk != null && mcc$chunk.getWorld() != null) {
            return mcc$chunk.getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK,
                    new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((mcc$chunk.x << 4) + x, mcc$bottom + y, (mcc$chunk.z << 4) + z));
        }
        return blockLight.get(x, y, z);
    }

    public void recalculateRefCounts() {
        BlockStateContainer own = mcc$own;
        if (own == null) return;
        int n = 0;
        for (int i = 0; i < 4096; i++) if (!mcc$isAir(own.get(i))) n++;
        mcc$blocks = n;
    }

    /**
     * The section's block states. For a section of a chunk a new container that reads and writes the section: a caller reads its bits, palette and
     * storage one after the other, so another thread asking for the same section must not change them in between.
     */
    public BlockStateContainer getData() {
        BlockStateContainer own = mcc$own;
        if (mcc$chunk != null) return new BlockStateContainer(this);
        if (own == null) mcc$own = own = new BlockStateContainer();
        return own;
    }

    /** Phantom: redirected to {@link #mcc$get$data} (the section's block state container). */
    @Deprecated
    public BlockStateContainer data;

    public static BlockStateContainer mcc$get$data(ExtendedBlockStorage s) {
        return s.getData();
    }

    /** The section takes the container as its own; a section of a chunk takes its blocks. The block count stays the caller's business, as in 1.12. */
    public static void mcc$set$data(ExtendedBlockStorage s, BlockStateContainer data) {
        s.mcc$charsRead = false;
        if (s.mcc$chunk == null) s.mcc$own = data;
        else if (data != null) for (int i = 0; i < 4096; i++) s.set(i & 15, i >> 8 & 15, i >> 4 & 15, data.get(i));
    }

    public NibbleArray getBlockLight() {
        var own = mcc$ownWorldLight();
        if (own != null) return own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, mcc$bottom >> 4);
        return blockLight;
    }

    public NibbleArray getSkyLight() {
        var own = mcc$ownWorldLight();
        if (own != null) return own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, mcc$bottom >> 4);
        return skyLight;
    }

    public void setBlockLight(NibbleArray array) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.BLOCK, mcc$bottom >> 4, array);
        else this.blockLight = array;
    }

    public void setSkyLight(NibbleArray array) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, mcc$bottom >> 4, array);
        else this.skyLight = array;
    }
}
