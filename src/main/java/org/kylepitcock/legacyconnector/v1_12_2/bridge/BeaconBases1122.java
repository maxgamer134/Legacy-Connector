package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore;

/**
 * Forge 1.12's {@code Block.isBeaconBase}: a mod's block that may be built into a beacon pyramid. The modern beacon asks only the tag
 * {@code minecraft:beacon_base_blocks} (no per-block hook), so a block whose override says yes joins it. A tag names the whole modern block,
 * so the block is asked once per state it has (placed alone, one block under a beacon) and joins only when every state says yes: a block that
 * answers per state or by its surroundings cannot be expressed and stays out.
 */
public final class BeaconBases1122 {
    private BeaconBases1122() {}

    /** True when the block overrides isBeaconBase and every one of its states (the metas given, or all) answers yes. */
    public static boolean everyStateIsBase(Block block, Set<Integer> metas) {
        if (!Legacy1122BlockCore.overrides(block, "isBeaconBase", IBlockAccess.class, BlockPos.class, BlockPos.class)) return false;
        BlockPos pos = new BlockPos(0, 64, 0);
        BlockPos beacon = new BlockPos(0, 65, 0);
        boolean any = false;
        for (int meta = 0; meta < 16; meta++) {
            if (metas != null && !metas.contains(meta)) continue;
            IBlockState state;
            try {
                state = block.getStateFromMeta(meta);
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (state == null || metas == null && meta > 0 && block.getMetaFromState(state) != meta) continue;
            try {
                if (!block.isBeaconBase(new OneBlock(pos, state), pos, beacon)) return false;
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
            any = true;
        }
        return any;
    }

    /** A world holding one block: what a block's isBeaconBase reads of its own state. */
    static final class OneBlock implements IBlockAccess {
        private final BlockPos pos;
        private final IBlockState state;

        OneBlock(BlockPos pos, IBlockState state) {
            this.pos = pos;
            this.state = state;
        }

        @Override
        public TileEntity getTileEntity(BlockPos at) {
            return null;
        }

        @Override
        public int getCombinedLight(BlockPos at, int lightValue) {
            return 0;
        }

        @Override
        public IBlockState getBlockState(BlockPos at) {
            return pos.equals(at) ? state : legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState();
        }

        @Override
        public boolean isAirBlock(BlockPos at) {
            return !pos.equals(at);
        }

        @Override
        public Biome getBiome(BlockPos at) {
            return null;
        }

        @Override
        public int getStrongPower(BlockPos at, EnumFacing direction) {
            return 0;
        }

        @Override
        public WorldType getWorldType() {
            return WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(BlockPos at, EnumFacing side, boolean _default) {
            return pos.equals(at) && _default;
        }
    }
}
