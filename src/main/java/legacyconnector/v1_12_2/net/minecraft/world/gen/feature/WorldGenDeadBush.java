package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's dead bushes: four tries around the ground below, by the old block's rule for where it stays. */
public class WorldGenDeadBush extends WorldGenerator {
    public WorldGenDeadBush() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.DEAD_BUSHES, this, worldIn, rand, position, null,
                net.minecraft.world.level.block.Blocks.DEAD_BUSH, 0, pos -> WorldGenTallGrass.mcc$takes(worldIn, legacyconnector.v1_12_2.net.minecraft.init.Blocks.DEADBUSH, pos));
        if (answered != null) return answered;
        if (worldIn == null || worldIn.mcc$access() == null || position == null) return false;
        BlockPos ground = position;
        for (; ground.getY() > 0; ground = ground.down()) {
            var there = worldIn.mcc$stateAtLegacy(ground);
            if (!there.isAir() && !there.is(net.minecraft.tags.BlockTags.LEAVES)) break;
        }
        var bush = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DEADBUSH;
        for (int i = 0; i < 4; ++i) {
            BlockPos p = ground.add(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (WorldGenTallGrass.mcc$takes(worldIn, bush, p)) worldIn.setBlockState(p, bush.getDefaultState(), 2);
        }
        return true;
    }
}
