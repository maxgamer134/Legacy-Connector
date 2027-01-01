package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.util.Iterator;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.ObjectIntIdentityMap;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * The numbers 1.8 stored block states under: {@code id << 4 | meta}, both in a chunk section's char array and in {@code Block.BLOCK_STATE_IDS}, which mods
 * use to turn a char of the array back into a state. (The shim's own map answers {@code Block.getStateId}'s form, id plus meta above bit 12.)
 */
public final class StateIds189 {
    private StateIds189() {}

    private static final int SIZE = 16 * 16 * 16;

    /** The layer numbers blocks in the order they are registered; a 0 in a section meant air, so air and the block with the number 0 change places. */
    private static int swapAir(int number) {
        int air = Block.getIdFromBlock(Blocks.AIR);
        return air <= 0 ? number : number == 0 ? air : number == air ? 0 : number;
    }

    private static int id(IBlockState state) {
        Block block = state.getBlock();
        int number = swapAir(Block.mcc$knownId(block));
        return number < 0 ? -1 : number << 4 | block.getMetaFromState(state) & 15;
    }

    private static IBlockState state(int id) {
        int number = id < 0 ? -1 : swapAir(id >> 4);
        Block block = number < 0 ? null : Block.getBlockById(number);
        // the registry may answer air for a number nobody has, the map had null there
        return block == null || Block.getIdFromBlock(block) != number ? null : block.getStateFromMeta(id & 15);
    }

    public static final ObjectIntIdentityMap<IBlockState> BLOCK_STATE_IDS = new ObjectIntIdentityMap<>() {
        @Override
        public int get(IBlockState key) {
            return key == null ? -1 : id(key);
        }

        @Override
        public IBlockState getByValue(int value) {
            return state(value);
        }

        @Override
        public Iterator<IBlockState> iterator() {
            return Block.BLOCK_STATE_IDS.iterator();
        }

        /** One above the highest number. */
        @Override
        public int size() {
            int blocks = 0;
            for (Block block : Block.REGISTRY) blocks = Math.max(blocks, Block.getIdFromBlock(block) + 1);
            return blocks << 4;
        }
    };

    /** Mods ask for the array once per block of their loop, so it is not made anew each time: one tick. */
    private static final long KEEP_NANOS = 50_000_000L;

    /**
     * {@code section.getData()}: the 4096 states by {@code y << 8 | z << 4 | x}. 1.8's array was the section itself; this one is a copy, the same array for
     * the same section, read again when it is older than a tick or the section was written. Writing into it does not change the world ({@code set} does).
     * A block whose id does not fit the char (1.8 had ids up to 4095) reads as air, a cut number would name another block.
     */
    public static char[] data(ExtendedBlockStorage section) {
        char[] data = section.mcc$chars;
        long now = System.nanoTime();
        if (data != null && section.mcc$charsRead && now - section.mcc$charsAt < KEEP_NANOS) return data;
        if (data == null) data = new char[SIZE];
        for (int i = 0; i < SIZE; i++) {
            IBlockState state = section.get(i & 15, i >> 8, i >> 4 & 15);
            int id = state == null ? 0 : id(state);
            data[i] = id < 0 || id > Character.MAX_VALUE ? 0 : (char) id;
        }
        section.mcc$chars = data;
        section.mcc$charsAt = System.nanoTime();
        section.mcc$charsRead = true;
        return data;
    }
}
