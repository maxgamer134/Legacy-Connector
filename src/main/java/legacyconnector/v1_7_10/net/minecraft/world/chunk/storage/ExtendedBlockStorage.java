package legacyconnector.v1_7_10.net.minecraft.world.chunk.storage;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;

/**
 * A 16-block-high section of a chunk (legacy direct chunk storage). A view: reads and writes go through the chunk's
 * world, so mods that write ores or blocks straight into storage change the real modern chunk.
 */
public class ExtendedBlockStorage implements legacyconnector.v1_7_10.com.falsepattern.endlessids.mixin.helpers.SubChunkBlockHook {
    private final int yBase;
    private final Chunk chunk;
    /** A section a mod created itself ({@code new ExtendedBlockStorage(y, true)}) holds its own data until it is merged into the chunk. */
    private Block[] ownBlocks;
    private short[] ownMeta;
    private boolean ownDirty;

    public ExtendedBlockStorage(int yBase, boolean hasSky) {
        this(null, yBase);
        this.ownBlocks = new Block[4096];
        this.ownMeta = new short[4096];
    }

    /** Whether this section shows that chunk's blocks at that height, so that there is nothing to take over from it. */
    public boolean mcc$isView(Chunk of, int y) {
        return ownBlocks == null && chunk == of && yBase == y;
    }

    public boolean mcc$standalone() {
        return ownBlocks != null;
    }

    /** Copies what was written into this section's own storage into the detached chunk's arrays (once per change). */
    public void mcc$mergeInto(Block[] blocks, byte[] meta) {
        if (ownBlocks == null || !ownDirty) return;
        ownDirty = false;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int i = y << 8 | z << 4 | x;
                    Block b = ownBlocks[i];
                    if ((b == null || b == Blocks.air) && ownMeta[i] == 0) continue;
                    int at = (x * 16 + z) * (blocks.length / 256) + yBase + y;
                    blocks[at] = b == null ? Blocks.air : b; // a section keeps the metadata of its air
                    meta[at] = (byte) ownMeta[i];
                }
            }
        }
    }

    /**
     * {@code sections[index]} of mod code (loader {@code SectionArrayRewriter}): inside the array as the array; outside (a height below 0 or above
     * 255 of a modern world) the chunk's section at that height, or null (no section) where the world has none or the array is no chunk's.
     */
    public static ExtendedBlockStorage mcc$sectionAt(ExtendedBlockStorage[] sections, int index) {
        if (index >= 0 && index < sections.length) return sections[index];
        Chunk owner = mcc$owner(sections);
        if (owner == null) return null; // not a chunk's array: no section there (as ChunkSections.section)
        return owner.mcc$sectionOutside(index);
    }

    /** {@code sections[index] = section} of mod code: outside the array a chunk's section needs no storing (it is a view already); dropped. */
    public static void mcc$storeSectionAt(ExtendedBlockStorage[] sections, int index, ExtendedBlockStorage section) {
        if (index >= 0 && index < sections.length) {
            sections[index] = section;
            return;
        }
        if (mcc$owner(sections) == null) sections[index] = section;
    }

    private static Chunk mcc$owner(ExtendedBlockStorage[] sections) {
        for (ExtendedBlockStorage s : sections) if (s != null && s.chunk != null) return s.chunk;
        return null;
    }

    public ExtendedBlockStorage(Chunk chunk, int yBase) {
        this.chunk = chunk;
        this.yBase = yBase;
    }

    public int getYLocation() {
        return yBase;
    }

    public Block getBlockByExtId(int x, int y, int z) {
        if (ownBlocks != null) {
            Block b = ownBlocks[(y & 15) << 8 | (z & 15) << 4 | (x & 15)];
            return b == null ? Blocks.air : b;
        }
        return chunk == null ? Blocks.air : chunk.getBlock(x, yBase + y, z);
    }

    public void func_150818_a(int x, int y, int z, Block block) {
        if (ownBlocks != null) {
            ownBlocks[(y & 15) << 8 | (z & 15) << 4 | (x & 15)] = block;
            ownDirty = true;
        } else if (chunk != null) {
            // 1.7.10 wrote the block array only and kept the metadata
            chunk.mcc$rawStorageWrite(x, yBase + y, z, block, -1);
        }
    }

    public int getExtBlockMetadata(int x, int y, int z) {
        if (ownBlocks != null) return ownMeta[(y & 15) << 8 | (z & 15) << 4 | (x & 15)] & org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.METADATA;
        return chunk == null ? 0 : chunk.getBlockMetadata(x, yBase + y, z);
    }

    public void setExtBlockMetadata(int x, int y, int z, int meta) {
        if (ownBlocks != null) {
            ownMeta[(y & 15) << 8 | (z & 15) << 4 | (x & 15)] = (short) meta;
            ownDirty = true;
        } else if (chunk != null) {
            chunk.mcc$rawStorageWrite(x, yBase + y, z, null, meta);
        }
    }

    public boolean isEmpty() {
        if (ownBlocks != null) {
            for (Block b : ownBlocks) if (b != null && b != Blocks.air) return false;
            return true;
        }
        return chunk == null || chunk.getAreLevelsEmpty(yBase, yBase + 15);
    }

    /** Whether any block of the section wants random ticks. */
    public boolean getNeedsRandomTick() {
        if (ownBlocks != null) {
            for (Block b : ownBlocks) if (b != null && b.getTickRandomly()) return true;
            return false;
        }
        var modern = chunk == null ? null : chunk.mcc$modern();
        if (modern == null || yBase < modern.getMinBuildHeight() || yBase >= modern.getMaxBuildHeight()) return false;
        return modern.getSection(modern.getSectionIndex(yBase)).isRandomlyTickingBlocks();
    }

    /** Light a mod gave a section it made itself; null until then. */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray mcc$ownSky, mcc$ownLight;

    /** The stored sky light of a block of a world's section; a section a mod made itself has full light until the mod sets some. */
    public int getExtSkylightValue(int x, int y, int z) {
        if (mcc$ownSky != null) return mcc$ownSky.get(x & 15, y & 15, z & 15);
        if (ownBlocks != null || chunk == null || chunk.worldObj == null) return 15;
        return chunk.getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, x, yBase + y, z);
    }

    /** The light of a mod's own world, for a section of a chunk there; null for any other. */
    private org.kylebeep.legacyconnector.v1_7_10.bridge.OwnLight1710 mcc$ownWorldLight() {
        return ownBlocks != null || chunk == null || yBase < 0 || yBase >= 256 ? null : chunk.mcc$ownLight();
    }

    /** Hands the light of a section a mod made itself to the chunk of its own world that takes the section. */
    public void mcc$lightInto(org.kylebeep.legacyconnector.v1_7_10.bridge.OwnLight1710 light) {
        if (ownBlocks == null) return;
        if (mcc$ownSky == null) mcc$ownSky = getSkylightArray();
        if (mcc$ownLight == null) mcc$ownLight = getBlocklightArray();
        light.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, yBase >> 4, mcc$ownSky);
        light.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, yBase >> 4, mcc$ownLight);
    }

    public void setExtSkylightValue(int x, int y, int z, int value) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, yBase >> 4).set(x & 15, y & 15, z & 15, value);
        if (ownBlocks == null) return; // the world's light engine keeps it
        if (mcc$ownSky == null) mcc$ownSky = getSkylightArray();
        mcc$ownSky.set(x & 15, y & 15, z & 15, value);
    }

    /** The stored block light of a block of a world's section; a section a mod made itself is dark until the mod sets some. */
    public int getExtBlocklightValue(int x, int y, int z) {
        if (mcc$ownLight != null) return mcc$ownLight.get(x & 15, y & 15, z & 15);
        if (ownBlocks != null || chunk == null || chunk.worldObj == null) return 0;
        return chunk.getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, x, yBase + y, z);
    }

    public void setExtBlocklightValue(int x, int y, int z, int value) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, yBase >> 4).set(x & 15, y & 15, z & 15, value);
        if (ownBlocks == null) return;
        if (mcc$ownLight == null) mcc$ownLight = getBlocklightArray();
        mcc$ownLight.set(x & 15, y & 15, z & 15, value);
    }

    public void removeInvalidBlocks() {
    }

    /**
     * A copy of the section's sky light as the modern light engine computed it (same nibble layout, y << 8 | z << 4 | x):
     * full light where the engine holds none (a section a mod built itself, or one above all terrain). Writes to it change nothing.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray getSkylightArray() {
        var own = mcc$ownWorldLight();
        if (own != null) return own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, yBase >> 4);
        return mcc$ownSky != null ? mcc$ownSky : mcc$light(net.minecraft.world.level.LightLayer.SKY, 15);
    }

    /** A copy of the section's block light (see {@link #getSkylightArray}); dark where the engine holds none. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray getBlocklightArray() {
        var own = mcc$ownWorldLight();
        if (own != null) return own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, yBase >> 4);
        return mcc$ownLight != null ? mcc$ownLight : mcc$light(net.minecraft.world.level.LightLayer.BLOCK, 0);
    }

    private legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray mcc$light(net.minecraft.world.level.LightLayer layer, int fallback) {
        byte[] data = null;
        if (ownBlocks == null && chunk != null && chunk.worldObj != null && chunk.mcc$modern() != null) {
            try {
                var engine = chunk.worldObj.mcc$level().getLightEngine();
                var section = engine == null ? null : engine.getLayerListener(layer)
                        .getDataLayerData(net.minecraft.core.SectionPos.of(chunk.xPosition, yBase >> 4, chunk.zPosition));
                if (section != null) data = section.getData().clone();
            } catch (RuntimeException e) {
                // no light data: the fallback below
            }
        }
        if (data == null) {
            data = new byte[2048];
            java.util.Arrays.fill(data, (byte) (fallback | fallback << 4));
        }
        return new legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray(data, 4);
    }

    /** The low eight bits of each block's legacy id (index y << 8 | z << 4 | x), as a copy: writes to it change nothing. */
    public byte[] getBlockLSBArray() {
        byte[] out = new byte[4096];
        int[] ids = mcc$clientIds();
        if (ids != null) {
            for (int i = 0; i < 4096; i++) out[i] = (byte) (ids[i] & 255);
            return out;
        }
        for (int i = 0; i < 4096; i++) out[i] = (byte) (Block.getIdFromBlock(getBlockByExtId(i & 15, i >> 8, i >> 4 & 15)) & 255);
        return out;
    }

    private int[] mcc$idCache;
    private byte[] mcc$metaCache;
    private long mcc$idCacheAt;

    /**
     * The legacy ids of a section of a loaded client chunk (index y << 8 | z << 4 | x), computed in one pass and reused for 100 ms:
     * radar and map mods (Crafting Dead's minimap) ask for the LSB and MSB arrays of every section every tick, which cost two
     * 4096-block level walks each. Null where the generic path must answer.
     */
    private int[] mcc$clientIds() {
        if (ownBlocks != null || chunk == null || yBase < 1 || yBase + 15 > 255) return null;
        long now = System.nanoTime();
        if (mcc$idCache != null && now - mcc$idCacheAt < 100_000_000L) return mcc$idCache;
        if (chunk.mcc$clientState(0, yBase, 0) == null) return null;
        int[] ids = new int[4096];
        byte[] metas = new byte[4096];
        net.minecraft.world.level.block.state.BlockState last = null;
        int lastId = 0;
        byte lastMeta = 0;
        for (int i = 0; i < 4096; i++) {
            var state = chunk.mcc$clientState(i & 15, yBase + (i >> 8), i >> 4 & 15);
            if (state == null) return null;
            // runs of the same state (air, stone) are most of a section: translate each distinct state once in a row
            if (state != last) {
                last = state;
                lastId = Block.getIdFromBlock(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(state));
                lastMeta = (byte) (org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state) & 15);
            }
            ids[i] = lastId;
            metas[i] = lastMeta;
        }
        mcc$idCache = ids;
        mcc$metaCache = metas;
        mcc$idCacheAt = now;
        return ids;
    }

    /** The metadata of each block (index y << 8 | z << 4 | x, one nibble each), as a copy: writes to it change nothing. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray getMetadataArray() {
        legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray out = new legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray(4096, 4);
        boolean cached = mcc$clientIds() != null;
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = i >> 4 & 15;
            out.set(x, y, z, cached ? mcc$metaCache[i] : getExtBlockMetadata(x, y, z) & 15);
        }
        return out;
    }

    /**
     * 1.7.10's {@code createBlockMSBArray}: gives the section an array for the high bits of its block ids and returns it.
     * The view derives the bits from the real blocks, so the array it hands out is a copy of that (zeroes when no id passes 255).
     */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray createBlockMSBArray() {
        legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray out = getBlockMSBArray();
        return out != null ? out : new legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray(4096, 4);
    }

    /** The high four bits of the legacy ids above 255 (null when every id fits in eight bits, as 1.7.10 left it); a copy. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray getBlockMSBArray() {
        legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray out = null;
        int[] cached = mcc$clientIds();
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = i >> 4 & 15;
            int id = cached != null ? cached[i] : Block.getIdFromBlock(getBlockByExtId(x, y, z));
            if (id <= 255) continue;
            if (out == null) out = new legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray(4096, 4);
            out.set(x, y, z, id >> 8 & 15);
        }
        return out;
    }

    private int[] mcc$setIds;

    private void mcc$applyId(int i, int id) {
        Block b = Block.getBlockById(id);
        if (b == null) b = Blocks.air;
        int x = i & 15, y = i >> 8, z = i >> 4 & 15;
        if (ownBlocks != null || getBlockByExtId(x, y, z) != b) func_150818_a(x, y, z, b);
    }

    /** Sets the low eight bits of every block's legacy id (index y << 8 | z << 4 | x); the high bits set earlier by {@link #setBlockMSBArray} stay. */
    public void setBlockLSBArray(byte[] lsb) {
        if (lsb == null || lsb.length < 4096) return;
        if (mcc$setIds == null) mcc$setIds = new int[4096];
        for (int i = 0; i < 4096; i++) {
            mcc$setIds[i] = mcc$setIds[i] & ~255 | lsb[i] & 255;
            mcc$applyId(i, mcc$setIds[i]);
        }
    }

    /** Sets the high four bits of the legacy ids (null clears them). */
    public void setBlockMSBArray(legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray msb) {
        if (mcc$setIds == null) mcc$setIds = new int[4096];
        for (int i = 0; i < 4096; i++) {
            int hi = msb == null ? 0 : msb.get(i & 15, i >> 8, i >> 4 & 15) & 15;
            mcc$setIds[i] = mcc$setIds[i] & 255 | hi << 8;
            if (hi != 0 || msb == null) mcc$applyId(i, mcc$setIds[i]);
        }
    }

    public void setBlockMetadataArray(legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray meta) {
        if (meta == null) return;
        for (int i = 0; i < 4096; i++) {
            int x = i & 15, y = i >> 8, z = i >> 4 & 15;
            int m = meta.get(x, y, z) & 15;
            if (ownBlocks != null || getExtBlockMetadata(x, y, z) != m) setExtBlockMetadata(x, y, z, m);
        }
    }

    /** Gives the section this block light: kept by a section a mod made itself, handed to the light engine for one of a world. */
    public void setBlocklightArray(legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray light) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, yBase >> 4, light);
        else if (ownBlocks != null) mcc$ownLight = light;
        else mcc$give(net.minecraft.world.level.LightLayer.BLOCK, light);
    }

    /** Gives the section this sky light (see {@link #setBlocklightArray}). */
    public void setSkylightArray(legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray light) {
        var own = mcc$ownWorldLight();
        if (own != null) own.array(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, yBase >> 4, light);
        else if (ownBlocks != null) mcc$ownSky = light;
        else mcc$give(net.minecraft.world.level.LightLayer.SKY, light);
    }

    /** Stores a mod's light of a world's section, as the light a server sends is stored; the engine goes on from there when blocks change. */
    private void mcc$give(net.minecraft.world.level.LightLayer layer, legacyconnector.v1_7_10.net.minecraft.world.chunk.NibbleArray light) {
        if (light == null || light.data == null || light.data.length != 2048 || chunk == null || chunk.worldObj == null || chunk.mcc$modern() == null) return;
        var level = chunk.worldObj.mcc$level();
        if (!(level instanceof net.minecraft.world.level.Level) || java.util.Arrays.equals(light.data, mcc$light(layer, 0).data)) return;
        var at = net.minecraft.core.SectionPos.of(chunk.xPosition, yBase >> 4, chunk.zPosition);
        level.getLightEngine().queueSectionData(layer, at, new net.minecraft.world.level.chunk.DataLayer(light.data.clone()));
    }

    @Override
    public int eid$getBlockMask() {
        return 0xFFFFFF;
    }

    @Override
    public int eid$getID(int x, int y, int z) {
        return Block.getIdFromBlock(getBlockByExtId(x, y, z));
    }

    @Override
    public void eid$setID(int x, int y, int z, int id) {
        Block b = Block.getBlockById(id);
        func_150818_a(x, y, z, b == null ? Blocks.air : b);
    }

    @Override
    public int eid$getMetadataMask() {
        return 0xFFFF;
    }

    @Override
    public int eid$getMetadata(int x, int y, int z) {
        return getExtBlockMetadata(x, y, z);
    }

    @Override
    public void eid$setMetadata(int x, int y, int z, int meta) {
        setExtBlockMetadata(x, y, z, meta);
    }

    public void setExtBlockID(int x, int y, int z, Block block) {
        func_150818_a(x, y, z, block);
    }
}
