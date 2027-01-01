package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Scatters two-block-tall plants (tall grass, sunflowers, roses, peonies ...): vanilla's double plant generator. */
public class WorldGenDoublePlant extends WorldGenerator {
    private int field_150549_a;
    /** Only of the one generator all biomes share: the type each thread chose last. Two chunks are decorated at once, 1.7.10 did one after the other. */
    private final ThreadLocal<Integer> mcc$ofThread;

    public WorldGenDoublePlant() {
        this(null);
    }

    private WorldGenDoublePlant(ThreadLocal<Integer> ofThread) {
        this.mcc$ofThread = ofThread;
    }

    /** {@code BiomeGenBase.genTallFlowers}: what a thread chooses is what that thread places. */
    public static WorldGenDoublePlant mcc$shared() {
        return new WorldGenDoublePlant(new ThreadLocal<>());
    }

    private int mcc$chosen() {
        Integer mine = mcc$ofThread == null ? null : mcc$ofThread.get();
        return mine != null ? mine : field_150549_a;
    }

    /** func_150548_a: the plant type, the lower half's metadata. */
    public void func_150548_a(int type) {
        this.field_150549_a = type;
        if (mcc$ofThread != null) mcc$ofThread.set(type);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1710(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.DOUBLE_PLANTS, this, world, random, x, y, z, Blocks.double_plant, null, field_150549_a, null, null, 0);
        if (answered != null) return answered;
        boolean placed = false;
        Block plant = Blocks.double_plant;
        int type = mcc$chosen();
        for (int i = 0; i < 64; i++) {
            int px = x + random.nextInt(8) - random.nextInt(8);
            int py = y + random.nextInt(4) - random.nextInt(4);
            int pz = z + random.nextInt(8) - random.nextInt(8);
            if (world.isAirBlock(px, py, pz) && (!World.mcc$get$provider(world).hasNoSky || py < 254) && plant.canPlaceBlockAt(world, px, py, pz)) {
                world.setBlock(px, py, pz, plant, type, 2);
                world.setBlock(px, py + 1, pz, plant, 8, 2);
                placed = true;
            }
        }
        return placed;
    }
}
