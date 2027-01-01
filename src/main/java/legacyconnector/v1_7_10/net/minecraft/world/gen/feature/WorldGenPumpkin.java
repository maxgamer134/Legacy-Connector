package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A patch of pumpkins facing random ways on grass (64 attempts around the origin). */
public class WorldGenPumpkin extends WorldGenerator {
    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1710(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.PUMPKINS, this, world, random, x, y, z, Blocks.pumpkin, null, 0, null, null, 0);
        if (answered != null) return answered;
        for (int i = 0; i < 64; i++) {
            int px = x + random.nextInt(8) - random.nextInt(8);
            int py = y + random.nextInt(4) - random.nextInt(4);
            int pz = z + random.nextInt(8) - random.nextInt(8);
            if (world.isAirBlock(px, py, pz) && world.getBlock(px, py - 1, pz) == Blocks.grass && Blocks.pumpkin.canPlaceBlockAt(world, px, py, pz)) {
                world.setBlock(px, py, pz, Blocks.pumpkin, random.nextInt(4), 2);
            }
        }
        return true;
    }
}
