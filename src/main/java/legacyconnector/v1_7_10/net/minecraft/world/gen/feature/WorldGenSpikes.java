package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** The obsidian pillars of the End: {@code generate} builds one pillar of random height and radius, with its crystal, on the given ground. */
public class WorldGenSpikes extends WorldGenerator {
    private final Block field_150520_a;

    public WorldGenSpikes(Block block) {
        this.field_150520_a = block;
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        if (!world.isAirBlock(x, y, z) || world.getBlock(x, y - 1, z) != field_150520_a) return false;
        int height = random.nextInt(32) + 6;
        int radius = random.nextInt(4) + 1;
        // the whole foot has to stand on the ground block
        for (int px = x - radius; px <= x + radius; px++) {
            for (int pz = z - radius; pz <= z + radius; pz++) {
                if (inside(px - x, pz - z, radius) && world.getBlock(px, y - 1, pz) != field_150520_a) return false;
            }
        }
        for (int py = y; py < y + height && py < world.mcc$buildTop(); py++) {
            for (int px = x - radius; px <= x + radius; px++) {
                for (int pz = z - radius; pz <= z + radius; pz++) {
                    if (inside(px - x, pz - z, radius)) world.setBlock(px, py, pz, Blocks.obsidian, 0, 2);
                }
            }
        }
        EntityEnderCrystal crystal = new EntityEnderCrystal(world);
        crystal.setLocationAndAngles((float) x + 0.5F, y + height, (float) z + 0.5F, random.nextFloat() * 360.0F, 0.0F);
        world.spawnEntityInWorld(crystal);
        world.setBlock(x, y + height, z, Blocks.bedrock, 0, 2);
        return true;
    }

    private static boolean inside(int dx, int dz, int radius) {
        return dx * dx + dz * dz <= radius * radius + 1;
    }
}
