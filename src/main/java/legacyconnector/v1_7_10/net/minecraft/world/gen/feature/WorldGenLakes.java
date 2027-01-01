package legacyconnector.v1_7_10.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A lake of {@code block}: a blob of blobs hollowed into the ground (water and lava lakes, mods' tar and oil lakes). */
public class WorldGenLakes extends WorldGenerator {
    private Block field_150556_a;
    /** The block of a 1.6.4 id constructor, looked up when generating (1.6.4 read {@code blocksList[id]} then). */
    private java.util.function.Supplier<Block> mcc$byId;

    public WorldGenLakes(Block block) {
        this.field_150556_a = block;
    }

    /** 1.6.4: {@code new WorldGenLakes(blockId)}. */
    public WorldGenLakes(int blockId) {
        this.mcc$byId = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(blockId);
    }

    @Override
    public boolean generate(World world, Random random, int x, int y, int z) {
        Boolean answered = org.kylebeep.legacyconnector.api.internal.GeneratorAnswers.ask1710(org.kylebeep.legacyconnector.api.LegacyGenerators.Kind.LAKE, this, world, random, x, y, z, field_150556_a, mcc$byId, 0, null, null, 0);
        if (answered != null) return answered;
        if (field_150556_a == null && mcc$byId != null) field_150556_a = mcc$byId.get();
        if (field_150556_a == null) return false;
        x -= 8;
        z -= 8;
        while (y > 5 && world.isAirBlock(x, y, z)) y--;
        if (y <= 4) return false;
        y -= 4;
        boolean[] shape = new boolean[2048];
        int blobs = random.nextInt(4) + 4;
        for (int i = 0; i < blobs; i++) {
            double dx = random.nextDouble() * 6.0 + 3.0;
            double dy = random.nextDouble() * 4.0 + 2.0;
            double dz = random.nextDouble() * 6.0 + 3.0;
            double cx = random.nextDouble() * (16.0 - dx - 2.0) + 1.0 + dx / 2.0;
            double cy = random.nextDouble() * (8.0 - dy - 4.0) + 2.0 + dy / 2.0;
            double cz = random.nextDouble() * (16.0 - dz - 2.0) + 1.0 + dz / 2.0;
            for (int px = 1; px < 15; px++) {
                for (int pz = 1; pz < 15; pz++) {
                    for (int py = 1; py < 7; py++) {
                        double rx = (px - cx) / (dx / 2.0);
                        double ry = (py - cy) / (dy / 2.0);
                        double rz = (pz - cz) / (dz / 2.0);
                        if (rx * rx + ry * ry + rz * rz < 1.0) shape[(px * 16 + pz) * 8 + py] = true;
                    }
                }
            }
        }
        // vanilla's abort check: liquid on the upper rim, or a non-solid, different block on the lower rim (a slope: the downhill side has no ground)
        for (int px = 0; px < 16; px++) {
            for (int pz = 0; pz < 16; pz++) {
                for (int py = 0; py < 8; py++) {
                    if (!rim(shape, px, pz, py)) continue;
                    Block b = world.getBlock(x + px, y + py, z + pz);
                    var material = b.getMaterial();
                    if (py >= 4 && material.isLiquid()) return false;
                    if (py < 4 && !material.isSolid() && b != field_150556_a) return false;
                }
            }
        }
        for (int px = 0; px < 16; px++) {
            for (int pz = 0; pz < 16; pz++) {
                for (int py = 0; py < 8; py++) {
                    if (!shape[(px * 16 + pz) * 8 + py]) continue;
                    // the lower part is filled with the fluid, the upper part is cleared
                    world.setBlock(x + px, y + py, z + pz, py >= 4 ? Blocks.air : field_150556_a, 0, 2);
                }
            }
        }
        // grass over the dirt the cleared part exposed
        for (int px = 0; px < 16; px++) {
            for (int pz = 0; pz < 16; pz++) {
                for (int py = 4; py < 8; py++) {
                    if (!shape[(px * 16 + pz) * 8 + py]) continue;
                    try {
                        if (world.getBlock(x + px, y + py - 1, z + pz) == Blocks.dirt
                                && world.getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, x + px, y + py, z + pz) > 0) {
                            var biome = world.getBiomeGenForCoords(x + px, z + pz);
                            world.setBlock(x + px, y + py - 1, z + pz, biome != null && biome.topBlock == Blocks.mycelium ? Blocks.mycelium : Blocks.grass, 0, 2);
                        }
                    } catch (RuntimeException e) {
                        // a generation view without light data: no grass pass
                    }
                }
            }
        }
        if (field_150556_a.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava) {
            for (int px = 0; px < 16; px++) {
                for (int pz = 0; pz < 16; pz++) {
                    for (int py = 0; py < 8; py++) {
                        if (rim(shape, px, pz, py) && (py < 4 || random.nextInt(2) != 0) && world.getBlock(x + px, y + py, z + pz).getMaterial().isSolid()) {
                            world.setBlock(x + px, y + py, z + pz, Blocks.stone, 0, 2);
                        }
                    }
                }
            }
        }
        if (field_150556_a.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water) {
            for (int px = 0; px < 16; px++) {
                for (int pz = 0; pz < 16; pz++) {
                    try {
                        if (world.isBlockFreezable(x + px, y + 4, z + pz)) world.setBlock(x + px, y + 4, z + pz, Blocks.ice, 0, 2);
                    } catch (RuntimeException e) {
                        // a generation view that cannot say: no ice pass
                    }
                }
            }
        }
        return true;
    }

    /** A cell outside the shape that touches it. */
    private static boolean rim(boolean[] s, int x, int z, int y) {
        if (s[(x * 16 + z) * 8 + y]) return false;
        return x < 15 && s[((x + 1) * 16 + z) * 8 + y] || x > 0 && s[((x - 1) * 16 + z) * 8 + y]
                || z < 15 && s[(x * 16 + z + 1) * 8 + y] || z > 0 && s[(x * 16 + z - 1) * 8 + y]
                || y < 7 && s[(x * 16 + z) * 8 + y + 1] || y > 0 && s[(x * 16 + z) * 8 + y - 1];
    }
}
