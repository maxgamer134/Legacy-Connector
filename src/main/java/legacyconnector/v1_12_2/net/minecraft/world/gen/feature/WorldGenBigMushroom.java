package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockHugeMushroom;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's huge mushroom (random kind unless given), by 1.12.2's algorithm. */
public class WorldGenBigMushroom extends WorldGenerator {
    private final Block mushroomType;

    public WorldGenBigMushroom(Block block) {
        super(true);
        this.mushroomType = block;
    }

    public WorldGenBigMushroom() {
        super(false);
        this.mushroomType = null;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Block cap = mushroomType;
        if (cap == null) cap = rand.nextBoolean() ? Blocks.BROWN_MUSHROOM_BLOCK : Blocks.RED_MUSHROOM_BLOCK;
        int height = rand.nextInt(3) + 4;
        if (rand.nextInt(12) == 0) height *= 2;
        int px = position.getX(), py = position.getY(), pz = position.getZ();
        int bottom = worldIn.mcc$buildBottom(), buildTop = worldIn.mcc$buildTop(); // 0 and 256 in 1.12.2
        if (py < bottom + 1 || py + height + 1 >= buildTop) return false;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = py; y <= py + 1 + height; ++y) {
            int r = y <= py + 3 ? 0 : 3;
            for (int x = px - r; x <= px + r; ++x) {
                for (int z = pz - r; z <= pz + r; ++z) {
                    if (y < bottom || y >= buildTop) return false;
                    IBlockState state = worldIn.getBlockState(at.setPos(x, y, z));
                    if (!state.getBlock().isAir(state, worldIn, at) && !state.getBlock().isLeaves(state, worldIn, at)) return false;
                }
            }
        }
        Block soil = worldIn.getBlockState(position.down()).getBlock();
        if (soil != Blocks.DIRT && soil != Blocks.GRASS && soil != Blocks.MYCELIUM) return false;

        boolean brown = cap == Blocks.BROWN_MUSHROOM_BLOCK;
        int top = py + height;
        for (int y = cap == Blocks.RED_MUSHROOM_BLOCK ? top - 3 : top; y <= top; ++y) {
            int r = brown ? 3 : y < top ? 2 : 1;
            int west = px - r, east = px + r, north = pz - r, south = pz + r;
            for (int x = west; x <= east; ++x) {
                for (int z = north; z <= south; ++z) {
                    int meta = 5;
                    if (x == west) --meta;
                    else if (x == east) ++meta;
                    if (z == north) meta -= 3;
                    else if (z == south) meta += 3;
                    if (brown || y < top) {
                        if ((x == west || x == east) && (z == north || z == south)) continue;
                        if (x == px - (r - 1) && z == north || x == west && z == pz - (r - 1)) meta = 1;
                        if (x == px + (r - 1) && z == north || x == east && z == pz - (r - 1)) meta = 3;
                        if (x == px - (r - 1) && z == south || x == west && z == pz + (r - 1)) meta = 7;
                        if (x == px + (r - 1) && z == south || x == east && z == pz + (r - 1)) meta = 9;
                    }
                    BlockHugeMushroom.EnumType faces = BlockHugeMushroom.EnumType.byMetadata(meta);
                    if (faces == BlockHugeMushroom.EnumType.CENTER && y < top) faces = BlockHugeMushroom.EnumType.ALL_INSIDE;
                    if (py >= top - 1 || faces != BlockHugeMushroom.EnumType.ALL_INSIDE) cap(worldIn, new BlockPos(x, y, z), cap, faces);
                }
            }
        }
        for (int i = 0; i < height; ++i) cap(worldIn, position.up(i), cap, BlockHugeMushroom.EnumType.STEM);
        return true;
    }

    private void cap(World world, BlockPos at, Block block, BlockHugeMushroom.EnumType faces) {
        IBlockState state = world.getBlockState(at);
        if (state.getBlock().canBeReplacedByLeaves(state, world, at)) {
            setBlockAndNotifyAdequately(world, at, block.getDefaultState().withProperty(BlockHugeMushroom.VARIANT, faces));
        }
    }
}
