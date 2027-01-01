package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * 1.12.2 block states of a 16x16x16 section ({@code ExtendedBlockStorage.getData()}), indexed {@code y << 8 | z << 4 | x}. The
 * section's container reads and writes the section itself (and so the chunk it views); one a mod creates keeps its own states, or, once
 * the mod sets its bits, palette or storage (a copy made field by field), works on those as 1.12 did.
 * The NBT form is 1.12's: block id low bytes, a nibble of metadata and a nibble of high id bits per position.
 */
public class BlockStateContainer implements IBlockStatePaletteResizer {
    private final ExtendedBlockStorage mcc$section;
    private final IBlockState[] mcc$states;

    public BlockStateContainer() {
        this.mcc$section = null;
        this.mcc$states = new IBlockState[4096];
    }

    public BlockStateContainer(ExtendedBlockStorage section) {
        this.mcc$section = section;
        this.mcc$states = null;
    }

    private static IBlockState air() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
    }

    private static int getIndex(int x, int y, int z) {
        return y << 8 | z << 4 | x;
    }

    public void set(int x, int y, int z, IBlockState state) {
        set(getIndex(x & 15, y & 15, z & 15), state);
    }

    public void set(int index, IBlockState state) {
        mcc$snapshot = null;
        if (mcc$raw != null || mcc$section == null && mcc$states == null) {
            Snapshot raw = mcc$raw();
            if (raw.palette == null || raw.storage == null) return;
            int id = raw.palette.idFor(state == null ? air() : state);
            mcc$raw().storage.setAt(index & 4095, id); // a palette that was full has made a larger storage
        } else if (mcc$section != null) {
            mcc$section.set(index & 15, index >> 8 & 15, index >> 4 & 15, state == null ? air() : state);
        } else {
            mcc$states[index & 4095] = state;
        }
    }

    public IBlockState get(int x, int y, int z) {
        return get(getIndex(x & 15, y & 15, z & 15));
    }

    public IBlockState get(int index) {
        Snapshot raw = mcc$raw;
        if (raw != null || mcc$section == null && mcc$states == null) {
            IBlockState s = raw == null || raw.palette == null || raw.storage == null ? null : raw.palette.getBlockState(raw.storage.getAt(index & 4095));
            return s == null ? air() : s;
        }
        if (mcc$section != null) return mcc$section.get(index & 15, index >> 8 & 15, index >> 4 & 15);
        IBlockState s = mcc$states[index & 4095];
        return s == null ? air() : s;
    }

    /** Writes the states as 1.12's NBT arrays: block id low bytes into {@code blockIds}, metadata into {@code data}; returns the high id bits, or null when none are set. */
    public NibbleArray getDataForNBT(byte[] blockIds, NibbleArray data) {
        NibbleArray add = null;
        for (int i = 0; i < 4096; ++i) {
            IBlockState state = get(i);
            Block block = state.getBlock();
            int id = Block.getIdFromBlock(block);
            int meta = block.getMetaFromState(state) & 15;
            int x = i & 15, y = i >> 8 & 15, z = i >> 4 & 15;
            if ((id >> 8 & 15) != 0) {
                if (add == null) add = new NibbleArray();
                add.set(x, y, z, id >> 8 & 15);
            }
            blockIds[i] = (byte) (id & 255);
            data.set(x, y, z, meta);
        }
        return add;
    }

    /** Reads 1.12's NBT arrays (see {@link #getDataForNBT}); unknown ids become air. */
    public void setDataFromNBT(byte[] blockIds, NibbleArray data, NibbleArray blockIdExtension) {
        for (int i = 0; i < 4096; ++i) {
            int x = i & 15, y = i >> 8 & 15, z = i >> 4 & 15;
            int high = blockIdExtension == null ? 0 : blockIdExtension.get(x, y, z);
            int id = high << 8 | blockIds[i] & 255;
            int meta = data == null ? 0 : data.get(x, y, z);
            Block block = Block.getBlockById(id);
            IBlockState state = block == null ? null : block.getStateFromMeta(meta);
            set(i, state == null ? air() : state);
        }
    }

    /** The states as the chunk packet has them: the bits of an entry, the palette, and the packed entries as longs. */
    public void write(PacketBuffer buf) {
        Snapshot packed = mcc$snapshot();
        buf.writeByte(packed.bits);
        packed.palette.write(buf);
        buf.writeLongArray(packed.storage.getBackingLongArray());
    }

    /** Takes the states {@link #write} wrote; a container of a section sets them there. */
    public void read(PacketBuffer buf) {
        Snapshot sent = new Snapshot();
        int bits = buf.readByte();
        mcc$size(sent, bits);
        if (sent.palette == REGISTRY_BASED_PALETTE) sent.bits = bits; // the sender's numbers may be wider or narrower than ours
        sent.palette.idFor(air());
        sent.storage = new legacyconnector.v1_12_2.net.minecraft.util.BitArray(sent.bits, 4096);
        sent.palette.read(buf);
        buf.readLongArray(sent.storage.getBackingLongArray());
        mcc$snapshot = null;
        if (mcc$raw != null || mcc$section == null && mcc$states == null) {
            mcc$raw = sent;
            if (sent.palette == REGISTRY_BASED_PALETTE && sent.bits != mcc$registryBits()) onResize(mcc$registryBits(), air());
            return;
        }
        for (int i = 0; i < 4096; i++) {
            IBlockState state = sent.palette.getBlockState(sent.storage.getAt(i));
            set(i, state == null ? air() : state);
        }
    }

    /** How many bytes {@link #write} writes. */
    public int getSerializedSize() {
        Snapshot packed = mcc$snapshot();
        return 1 + packed.palette.getSerializedSize() + PacketBuffer.getVarIntSize(packed.storage.size()) + packed.storage.getBackingLongArray().length * 8;
    }

    // ------------------------------------------------------------------ legacy fields: storage, palette, bits

    /** 1.12's palette for sections of more than 256 distinct states. */
    public static final IBlockStatePalette REGISTRY_BASED_PALETTE = new BlockStatePaletteRegistry();

    /** Phantom: redirected to {@link #mcc$get$storage} (the section's palette ids packed as 1.12 stored them). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.BitArray storage;
    /** Phantom: redirected to {@link #mcc$get$palette}. */
    @Deprecated
    public IBlockStatePalette palette;
    /** Phantom: redirected to {@link #mcc$get$bits}. */
    @Deprecated
    public int bits;

    /** A packed copy of the section in 1.12's layout: palette kind by distinct states (up to 16 linear, 256 hash map, else global ids). */
    private static final class Snapshot {
        legacyconnector.v1_12_2.net.minecraft.util.BitArray storage;
        IBlockStatePalette palette;
        int bits;
    }

    private Snapshot mcc$snapshot;

    /** Drops the packed copy so the next read of {@code storage}/{@code palette}/{@code bits} sees the section as it is now. */
    public void mcc$invalidate() {
        mcc$snapshot = null;
    }

    /** The container's own bits, palette and storage once a mod has set one of them (also for one made without a constructor). */
    private Snapshot mcc$raw;

    private Snapshot mcc$raw() {
        if (mcc$raw == null) mcc$raw = mcc$section == null && mcc$states == null ? new Snapshot() : mcc$snapshot();
        return mcc$raw;
    }

    /** How many bits an entry has as it is sent. */
    public int mcc$entryBits() {
        return mcc$snapshot().bits;
    }

    private static int mcc$registryBits() {
        return Math.max(1, 32 - Integer.numberOfLeadingZeros(Block.BLOCK_STATE_IDS.size() - 1));
    }

    /** The palette for entries of {@code bits} bits: an array up to 4, a map up to 8, else the numbers of all states. */
    private void mcc$size(Snapshot raw, int bits) {
        if (bits <= 4) {
            raw.bits = 4;
            raw.palette = new BlockStatePaletteLinear(4, this);
        } else if (bits <= 8) {
            raw.bits = bits;
            raw.palette = new BlockStatePaletteHashMap(bits, this);
        } else {
            raw.bits = mcc$registryBits();
            raw.palette = REGISTRY_BASED_PALETTE;
        }
    }

    /** A palette of this container is full: everything moves to one with more bits, and the state gets its id there. */
    @Override
    public int onResize(int bits, IBlockState state) {
        Snapshot raw = mcc$raw();
        legacyconnector.v1_12_2.net.minecraft.util.BitArray oldStorage = raw.storage;
        IBlockStatePalette oldPalette = raw.palette;
        mcc$size(raw, bits);
        raw.palette.idFor(air());
        raw.storage = new legacyconnector.v1_12_2.net.minecraft.util.BitArray(raw.bits, 4096);
        for (int i = 0; oldStorage != null && oldPalette != null && i < oldStorage.size(); i++) {
            IBlockState s = oldPalette.getBlockState(oldStorage.getAt(i));
            if (s != null) set(i, s);
        }
        return raw.palette.idFor(state);
    }

    private Snapshot mcc$snapshot() {
        if (mcc$raw != null || mcc$section == null && mcc$states == null) return mcc$raw();
        Snapshot snap = mcc$snapshot;
        if (snap != null) return snap;
        IBlockState[] states = new IBlockState[4096];
        java.util.IdentityHashMap<IBlockState, Boolean> distinct = new java.util.IdentityHashMap<>();
        distinct.put(air(), Boolean.TRUE); // 1.12's palettes start with air: id 0 is an empty place
        for (int i = 0; i < 4096; i++) {
            states[i] = get(i);
            distinct.put(states[i], Boolean.TRUE);
        }
        int bits = 4;
        while ((1 << bits) < distinct.size() && bits < 9) bits++;
        snap = new Snapshot();
        if (bits <= 4) {
            snap.palette = new BlockStatePaletteLinear(4, this);
        } else if (bits <= 8) {
            snap.palette = new BlockStatePaletteHashMap(bits, this);
        } else {
            snap.palette = REGISTRY_BASED_PALETTE;
            bits = mcc$registryBits();
        }
        snap.palette.idFor(air());
        snap.bits = bits;
        snap.storage = new legacyconnector.v1_12_2.net.minecraft.util.BitArray(bits, 4096);
        for (int i = 0; i < 4096; i++) snap.storage.setAt(i, snap.palette.idFor(states[i]));
        mcc$snapshot = snap;
        return snap;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.BitArray mcc$get$storage(BlockStateContainer c) {
        return c.mcc$snapshot().storage;
    }

    public static IBlockStatePalette mcc$get$palette(BlockStateContainer c) {
        return c.mcc$snapshot().palette;
    }

    public static int mcc$get$bits(BlockStateContainer c) {
        return c.mcc$snapshot().bits;
    }

    public static void mcc$set$storage(BlockStateContainer c, legacyconnector.v1_12_2.net.minecraft.util.BitArray storage) {
        c.mcc$raw().storage = storage;
    }

    public static void mcc$set$palette(BlockStateContainer c, IBlockStatePalette palette) {
        c.mcc$raw().palette = palette;
    }

    public static void mcc$set$bits(BlockStateContainer c, int bits) {
        c.mcc$raw().bits = bits;
    }

    /** The air state, which an empty container holds everywhere. */
    protected static final legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState AIR_BLOCK_STATE = mcc$air();

    private static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState mcc$air() {
        try {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }
}
