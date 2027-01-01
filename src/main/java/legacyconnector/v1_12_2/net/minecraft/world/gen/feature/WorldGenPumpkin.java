package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's pumpkin patch: 64 tries on grass (the modern one makes 96), each pumpkin with a face that looks a random way, as every pumpkin had one. */
public class WorldGenPumpkin extends WorldGenerator {
    public WorldGenPumpkin() {
        super(false);
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1122(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.PUMPKINS, this, worldIn, rand, position, null, net.minecraft.world.level.block.Blocks.PUMPKIN, 0,
                pos -> worldIn.mcc$stateAtLegacy(pos).isAir() && worldIn.mcc$stateAtLegacy(pos.down()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
        if (answered != null) return answered;
        var access = worldIn == null ? null : worldIn.mcc$access();
        if (access == null || position == null) return false;
        var center = position.mcc$modern();
        var pumpkin = net.minecraft.world.level.block.Blocks.CARVED_PUMPKIN.defaultBlockState();
        for (int i = 0; i < 64; ++i) {
            var p = center.offset(rand.nextInt(8) - rand.nextInt(8), rand.nextInt(4) - rand.nextInt(4), rand.nextInt(8) - rand.nextInt(8));
            if (!worldIn.mcc$state(p).isAir() || !worldIn.mcc$state(p.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) continue;
            // EnumFacing.Plane.HORIZONTAL's order
            var face = switch (rand.nextInt(4)) {
                case 0 -> net.minecraft.core.Direction.NORTH;
                case 1 -> net.minecraft.core.Direction.EAST;
                case 2 -> net.minecraft.core.Direction.SOUTH;
                default -> net.minecraft.core.Direction.WEST;
            };
            worldIn.mcc$setModernState(new BlockPos(p.getX(), p.getY(), p.getZ()), pumpkin.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, face), 2);
        }
        return true;
    }
}
