package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Scatters a plant (tall grass, ferns, mod plants) on the ground around a position. */
public class WorldGenTallGrass extends WorldGenerator {
    private Block block;
    /** The block of a 1.6.4 id constructor, looked up when generating (1.6.4 read {@code blocksList[id]} then). */
    private java.util.function.Supplier<Block> mcc$byId;
    private int meta;

    public WorldGenTallGrass(Block block, int meta) {
        this.block = block;
        this.meta = meta;
    }

    /** 1.6.4: {@code new WorldGenTallGrass(blockId, meta)}. */
    public WorldGenTallGrass(int blockId, int meta) {
        this.mcc$byId = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(blockId);
        this.meta = meta;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1710(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.TALL_GRASS, this, world, random, x, y, z, block, mcc$byId, meta, null, null, 0);
        if (answered != null) return answered;
        if (block == null && mcc$byId != null) block = mcc$byId.get();
        if (block == null) return false;
        while (y > 0 && LegacyFeatures.airOrLeaves(world, x, y, z)) y--;
        for (int i = 0; i < 128; i++) {
            int px = x + random.nextInt(8) - random.nextInt(8);
            int py = y + random.nextInt(4) - random.nextInt(4);
            int pz = z + random.nextInt(8) - random.nextInt(8);
            if (world.isAirBlock(px, py, pz) && block.canBlockStay(world, px, py, pz)) world.setBlock(px, py, pz, block, meta, 2);
        }
        return true;
    }
}
