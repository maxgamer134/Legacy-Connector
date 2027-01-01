package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;

/** 1.12.2's bonus chest with its torches, by 1.12.2's algorithm. */
public class WorldGeneratorBonusChest extends WorldGenerator {
    public WorldGeneratorBonusChest() {
        super(false);
    }

    private static boolean free(World world, BlockPos at) {
        return world.isAirBlock(at) && world.getBlockState(at.down()).isSideSolid(world, at.down(), EnumFacing.UP);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        for (IBlockState state = worldIn.getBlockState(position); (state.getBlock().isAir(state, worldIn, position) || state.getBlock().isLeaves(state, worldIn, position))
                && position.getY() > 1; state = worldIn.getBlockState(position)) {
            position = position.down();
        }
        if (position.getY() < 1) return false;
        position = position.up();
        for (int i = 0; i < 4; ++i) {
            BlockPos at = position.add(rand.nextInt(4) - rand.nextInt(4), rand.nextInt(3) - rand.nextInt(3), rand.nextInt(4) - rand.nextInt(4));
            if (!free(worldIn, at)) continue;
            worldIn.setBlockState(at, Blocks.CHEST.getDefaultState(), 2);
            TileEntity tile = worldIn.getTileEntity(at);
            if (tile instanceof TileEntityChest) ((TileEntityChest) tile).setLootTable(LootTableList.CHESTS_SPAWN_BONUS_CHEST, rand.nextLong());
            for (BlockPos beside : new BlockPos[] {at.west(), at.east(), at.north(), at.south()}) {
                if (free(worldIn, beside)) worldIn.setBlockState(beside, Blocks.TORCH.getDefaultState(), 2);
            }
            return true;
        }
        return false;
    }
}
