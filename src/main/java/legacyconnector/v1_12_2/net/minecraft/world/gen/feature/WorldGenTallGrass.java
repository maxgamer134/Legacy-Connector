package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 patch of tall grass: from the surface below the position (through air and leaves), 128 tries scatter the plant (grass, fern or
 * dead bush, by the {@code BlockTallGrass.EnumType} it was made with) where it can stay.
 */
public class WorldGenTallGrass extends WorldGenerator {
    private net.minecraft.world.level.block.Block mcc$plant = net.minecraft.world.level.block.Blocks.SHORT_GRASS;

    public WorldGenTallGrass() {
        super(false);
    }

    public WorldGenTallGrass(legacyconnector.v1_12_2.net.minecraft.block.BlockTallGrass.EnumType type) {
        super(false);
        mcc$setType(type == null ? null : type.name());
    }

    /** The plant by its legacy type name (DEAD_BUSH, GRASS, FERN). */
    public WorldGenTallGrass mcc$setType(String name) {
        if ("FERN".equals(name)) mcc$plant = net.minecraft.world.level.block.Blocks.FERN;
        else if ("DEAD_BUSH".equals(name)) mcc$plant = net.minecraft.world.level.block.Blocks.DEAD_BUSH;
        else mcc$plant = net.minecraft.world.level.block.Blocks.SHORT_GRASS;
        return this;
    }

    private static boolean mcc$stays(World world, net.minecraft.world.level.block.state.BlockState plant, net.minecraft.core.BlockPos at) {
        var access = world.mcc$access();
        if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.outOfReach(access, at.getX(), at.getZ())) return plant.canSurvive(access, at);
        var ground = world.mcc$state(at.below());
        return plant.is(net.minecraft.world.level.block.Blocks.DEAD_BUSH) ? ground.is(net.minecraft.tags.BlockTags.DEAD_BUSH_MAY_PLACE_ON)
                : ground.is(net.minecraft.tags.BlockTags.DIRT) || ground.is(net.minecraft.world.level.block.Blocks.FARMLAND);
    }

    /** Whether there is air and the plant can stay there. */
    static boolean mcc$takes(World world, net.minecraft.world.level.block.Block plant, BlockPos pos) {
        return world.mcc$stateAtLegacy(pos).isAir() && mcc$stays(world, plant.defaultBlockState(), pos.mcc$modern());
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.TALL_GRASS, this, worldIn, rand, position, null, mcc$plant, 0,
                pos -> mcc$takes(worldIn, mcc$plant, pos));
        if (answered != null) return answered;
        var access = worldIn == null ? null : worldIn.mcc$access();
        if (access == null || position == null) return false;
        try {
            var p = position.mcc$modern();
            while (p.getY() > 0) {
                var s = worldIn.mcc$state(p);
                if (!s.isAir() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) break;
                p = p.below();
            }
            var state = mcc$plant.defaultBlockState();
            for (int i = 0; i < 128; ++i) {
                var q = p.offset(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
                // past the region the plant is kept for its chunk, which 1.12 made on the spot
                if (worldIn.mcc$state(q).isAir() && mcc$stays(worldIn, state, q)) worldIn.mcc$setModernState(new BlockPos(q.getX(), q.getY(), q.getZ()), state, 2);
            }
        } catch (RuntimeException e) {
            // a position outside the generation region
        }
        return true;
    }
}
