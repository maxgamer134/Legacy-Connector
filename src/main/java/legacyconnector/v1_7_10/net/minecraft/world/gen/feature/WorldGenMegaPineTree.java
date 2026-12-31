package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import org.kylebeep.legacyconnector.core.worldgen.OldGiantTrees;

/** The 2x2 spruce of mega taigas (the bushier one with {@code spruce}), by 1.7.10's algorithm, with the podzol around it. */
public class WorldGenMegaPineTree extends WorldGenHugeTrees {
    private final boolean field_150542_e;

    public WorldGenMegaPineTree(boolean notify, boolean spruce) {
        super(notify, 13, 15, 1, 1);
        this.field_150542_e = spruce;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        int height = func_150533_a(random);
        if (!func_150537_a(world, random, x, y, z, height)) return false;
        return OldGiantTrees.pine(new GiantSite(this, world, random), random, x, y, z, height, field_150542_e ? baseHeight : 3);
    }

    @Override
    public void func_150524_b(World world, Random random, int x, int y, int z) {
        OldGiantTrees.podzol(new OldGiantTrees.Ground() {
            @Override
            public boolean podzol(int px, int py, int pz) {
                Block block = world.getBlock(px, py, pz);
                if (!block.canSustainPlant(world, px, py, pz, ForgeDirection.UP, LegacyFeatures.sapling())) return false;
                setBlockAndNotifyAdequately(world, px, py, pz, Blocks.dirt, 2);
                return true;
            }

            @Override
            public boolean ends(int px, int py, int pz) {
                return world.getBlock(px, py, pz).isAir(world, px, py, pz);
            }
        }, random, x, y, z);
    }
}
