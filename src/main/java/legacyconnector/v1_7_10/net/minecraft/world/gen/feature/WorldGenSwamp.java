package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.worldgen.OldForestTrees;

/** 1.7.10's swamp oak, hung with vines (it may stand in shallow water): the same shape from the same random numbers. */
public class WorldGenSwamp extends WorldGenAbstractTree {
    public WorldGenSwamp() {
        super(false);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        TreeSite site = TreeSite.replacing(this, world, 0);
        return OldForestTrees.swampOak(site, site, new OldForestTrees.Water() {
            @Override
            public boolean deep(int x, int y, int z) {
                return world.getBlock(x, y, z).getMaterial() == Material.water;
            }

            @Override
            public boolean water(int x, int y, int z) {
                Block block = world.getBlock(x, y, z);
                return block == Blocks.water || block == Blocks.flowing_water;
            }
        }, random, x, y, z, 256);
    }
}
