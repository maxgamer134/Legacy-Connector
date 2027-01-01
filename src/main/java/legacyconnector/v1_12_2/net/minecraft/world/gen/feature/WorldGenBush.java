package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.BlockBush;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 patch of a small plant (mushrooms): 64 tries around the position, where the plant can stay. */
public class WorldGenBush extends WorldGenerator {
    private final BlockBush block;

    public WorldGenBush(BlockBush blockIn) {
        super(false);
        this.block = blockIn;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.FLOWERS, this, worldIn, rand, position, block == null ? null : block.getDefaultState(), null, 0,
                pos -> mcc$takes(worldIn, pos));
        if (answered != null) return answered;
        if (block == null) return false;
        for (int i = 0; i < 64; ++i) {
            BlockPos p = position.add(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (mcc$takes(worldIn, p)) {
                worldIn.setBlockState(p, block.getDefaultState(), 2);
            }
        }
        return true;
    }

    /** Air where the plant can stay; the top of the world counts in the Nether alone. */
    private boolean mcc$takes(World world, BlockPos p) {
        return world.isAirBlock(p) && (p.getY() < world.getHeight() || !World.mcc$get$provider(world).isNether()) && block.canBlockStay(world, p, block.getDefaultState());
    }
}
