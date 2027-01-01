package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;

/**
 * The 16x256x16 block buffer 1.12.2 chunk generators fill. As in 1.12, {@link #data} holds each position's state id
 * ({@code blockId << 4 | meta}, 0 = air) and fast generators write it directly. The state objects set through
 * {@link #setBlockState} are kept beside it, so states the id cannot express (blocks above id 4095, state not stored in the
 * metadata) survive; a position whose id a mod changed reads back the state of the new id.
 */
public class ChunkPrimer {
    /** 1.12's state ids of the buffer (index {@code x << 12 | z << 8 | y}). */
    public final char[] data = new char[65536];
    private final IBlockState[] mcc$states = new IBlockState[65536];
    private final char[] mcc$codes = new char[65536];
    /** States by legacy id, filled as ids are read. */
    private static volatile IBlockState[] BY_ID = new IBlockState[65536];
    /** The id of a state whose block id does not fit (never decoded). */
    private static final char WIDE = (char) 0xFFFF;
    /**
     * A mod's own buffer class: it may override the accessors and keep the states in an array of its own, and
     * then nothing here knows them. 1.12.2's chunk takes every block through {@link #getBlockState}, so such a buffer is always asked that way.
     */
    private final boolean mcc$ofMod = getClass() != ChunkPrimer.class;
    /**
     * A buffer class of a 1.8 mod. 1.8 had a second pair of accessors, by index: its chunk asked those, and the pair by position only worked the index
     * out and called them, so a mod may override the pair by index alone. 1.9.4 has no such pair; there a method of that shape is the mod's own business.
     */
    private final boolean mcc$byIndex = mcc$ofMod && mcc$BY_INDEX.get(getClass());
    private static final ClassValue<Boolean> mcc$BY_INDEX = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(type).startsWith("1.8");
        }
    };

    /** The blocks' numbers changed: another world was opened, or the open one was left. */
    public static void mcc$forgetNumbers() {
        BY_ID = new IBlockState[65536]; // a chunk thread that is still at it fills the old one
    }

    public ChunkPrimer() {
    }

    private static int getBlockIndex(int x, int y, int z) {
        return x << 12 | z << 8 | y;
    }

    private static char code(IBlockState state) {
        if (state == null) return 0;
        Block block = state.getBlock();
        int id = Block.getIdFromBlock(block);
        if (id < 0 || id >= 4096) return WIDE;
        return (char) (id << 4 | block.getMetaFromState(state) & 15);
    }

    private static IBlockState decode(char c) {
        if (c == 0 || c == WIDE) return air();
        IBlockState[] known = BY_ID;
        IBlockState s = known[c];
        if (s == null) {
            Block block = Block.getBlockById(c >> 4);
            s = block == null ? air() : block.getStateFromMeta(c & 15);
            if (s == null) s = air();
            known[c] = s;
        }
        return s;
    }

    private IBlockState at(int index) {
        char c = data[index];
        IBlockState s = mcc$states[index];
        if (s != null && mcc$codes[index] == c) return s;
        return decode(c);
    }

    public IBlockState getBlockState(int x, int y, int z) {
        if (x < 0 || x > 15 || y < 0 || y > 255 || z < 0 || z > 15) return air();
        int i = getBlockIndex(x, y, z);
        return mcc$byIndex ? getBlockState(i) : at(i);
    }

    public void setBlockState(int x, int y, int z, IBlockState state) {
        if (x < 0 || x > 15 || y < 0 || y > 255 || z < 0 || z > 15) return;
        int i = getBlockIndex(x, y, z);
        if (mcc$byIndex) setBlockState(i, state);
        else mcc$store(i, state);
    }

    private void mcc$store(int i, IBlockState state) {
        char c = code(state);
        mcc$states[i] = state;
        mcc$codes[i] = c;
        data[i] = c;
    }

    /** 1.8: the state at an index of the buffer ({@code x << 12 | z << 8 | y}). */
    public IBlockState getBlockState(int index) {
        return index < 0 || index >= data.length ? air() : at(index);
    }

    /** 1.8: sets the state at an index of the buffer ({@code x << 12 | z << 8 | y}). */
    public void setBlockState(int index, IBlockState state) {
        if (index < 0 || index >= data.length) return;
        if (mcc$byIndex) mcc$store(index, state);
        else setBlockState(index >> 12, index & 255, index >> 8 & 15, state);
    }

    /** The y above the highest non-air block of a column (0 when it is empty). */
    public int findGroundBlockIdx(int x, int z) {
        int base = (x << 4 | z) << 8;
        for (int y = 255; y >= 0; y--) {
            IBlockState state = at(base + y);
            if (state != null && state != air()) return y;
        }
        return 0;
    }

    /** A hash of the buffer's states (the same states in the same places: the same hash), for comparing two generations of a chunk. */
    public int mcc$contentHash() {
        int h = 1;
        boolean ask = mcc$ofMod || rewired;
        for (int i = 0; i < 65536; i++) h = 31 * h + System.identityHashCode(ask ? getBlockState(i >> 12, i & 255, i >> 8 & 15) : at(i));
        return h;
    }

    /** Whether anything was set at a position (generators leave most of the buffer untouched). */
    public boolean mcc$isSet(int x, int y, int z) {
        if (mcc$ofMod) {
            IBlockState state = getBlockState(x, y, z);
            return state != null && state != air();
        }
        int i = getBlockIndex(x, y, z);
        if (data[i] != 0 || mcc$states[i] != null) {
            IBlockState state = at(i);
            return state != null && state != air();
        }
        if (!rewired) return false;
        // storage a mod rewired: 1.12 ID extenders' mixins (RoughlyEnoughIDs' int array) keep the states elsewhere and redirect the
        // accessors, so the buffer here stays empty; asked through the accessor they redirect, such a chunk is not read as all air
        IBlockState state = getBlockState(x, y, z);
        return state != null && state != air();
    }

    /**
     * Whether a mod changed this class (a mixin added fields or interfaces): then its storage may not be {@link #data}. Checked once; an
     * untouched primer keeps the fast path.
     */
    private static final boolean rewired = rewired();

    private static boolean rewired() {
        try {
            if (ChunkPrimer.class.getInterfaces().length > 0) return true;
            for (var f : ChunkPrimer.class.getDeclaredFields()) {
                String n = f.getName();
                if (!n.equals("data") && !n.startsWith("mcc$") && !n.equals("BY_ID") && !n.equals("WIDE") && !n.equals("AIR") && !n.equals("rewired")) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static IBlockState AIR;

    private static IBlockState air() {
        IBlockState a = AIR;
        if (a == null) AIR = a = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        return a;
    }
}
