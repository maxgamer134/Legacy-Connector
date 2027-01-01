package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSand;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSlab;
import legacyconnector.v1_12_2.net.minecraft.block.BlockStoneSlab;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's desert well, by 1.12.2's algorithm. */
public class WorldGenDesertWells extends WorldGenerator {
    private final IBlockState sandSlab = Blocks.STONE_SLAB.getDefaultState().withProperty(BlockStoneSlab.VARIANT, BlockStoneSlab.EnumType.SAND)
            .withProperty(BlockSlab.HALF, BlockSlab.EnumBlockHalf.BOTTOM);
    private final IBlockState sandstone = Blocks.SANDSTONE.getDefaultState();
    private final IBlockState water = Blocks.FLOWING_WATER.getDefaultState();

    public WorldGenDesertWells() {
        super(false);
    }

    /** The ground a well stands on: yellow sand. */
    private static boolean sand(IBlockState ground) {
        return ground.getBlock() == Blocks.SAND && ground.getValue(BlockSand.VARIANT) == BlockSand.EnumType.SAND;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.DESERT_WELL, this, worldIn, rand, position,
                sandstone, null, 0, pos -> sand(worldIn.getBlockState(pos)));
        if (answered != null) return answered;
        while (worldIn.isAirBlock(position) && position.getY() > 2) position = position.down();
        if (!sand(worldIn.getBlockState(position))) return false;
        for (int x = -2; x <= 2; ++x) {
            for (int z = -2; z <= 2; ++z) {
                if (worldIn.isAirBlock(position.add(x, -1, z)) && worldIn.isAirBlock(position.add(x, -2, z))) return false;
            }
        }
        for (int y = -1; y <= 0; ++y) {
            for (int x = -2; x <= 2; ++x) {
                for (int z = -2; z <= 2; ++z) worldIn.setBlockState(position.add(x, y, z), sandstone, 2);
            }
        }
        worldIn.setBlockState(position, water, 2);
        for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) worldIn.setBlockState(position.offset(side), water, 2);
        for (int x = -2; x <= 2; ++x) {
            for (int z = -2; z <= 2; ++z) {
                if (x == -2 || x == 2 || z == -2 || z == 2) worldIn.setBlockState(position.add(x, 1, z), sandstone, 2);
            }
        }
        worldIn.setBlockState(position.add(2, 1, 0), sandSlab, 2);
        worldIn.setBlockState(position.add(-2, 1, 0), sandSlab, 2);
        worldIn.setBlockState(position.add(0, 1, 2), sandSlab, 2);
        worldIn.setBlockState(position.add(0, 1, -2), sandSlab, 2);
        for (int x = -1; x <= 1; ++x) {
            for (int z = -1; z <= 1; ++z) worldIn.setBlockState(position.add(x, 4, z), x == 0 && z == 0 ? sandstone : sandSlab, 2);
        }
        for (int y = 1; y <= 3; ++y) {
            worldIn.setBlockState(position.add(-1, y, -1), sandstone, 2);
            worldIn.setBlockState(position.add(-1, y, 1), sandstone, 2);
            worldIn.setBlockState(position.add(1, y, -1), sandstone, 2);
            worldIn.setBlockState(position.add(1, y, 1), sandstone, 2);
        }
        return true;
    }
}
