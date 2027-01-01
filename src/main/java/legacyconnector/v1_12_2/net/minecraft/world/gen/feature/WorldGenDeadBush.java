package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's dead bushes: the modern game's own feature (its successor) is placed. */
public class WorldGenDeadBush extends WorldGenerator {
    public WorldGenDeadBush() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.DEAD_BUSHES, this, worldIn, rand, position, null,
                net.minecraft.world.level.block.Blocks.DEAD_BUSH, 0, pos -> WorldGenTallGrass.mcc$takes(worldIn, net.minecraft.world.level.block.Blocks.DEAD_BUSH, pos));
        if (answered != null) return answered;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.ModernFeatures1122.place(worldIn, net.minecraft.data.worldgen.features.VegetationFeatures.PATCH_DEAD_BUSH, rand, position);
    }
}
