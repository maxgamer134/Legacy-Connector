package legacyconnector.v1_12_2.net.minecraft.world.gen;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;

/**
 * 1.12.2 nether cave carver: fewer, wider tunnels than the overworld's, cut through netherrack (and the dirt/grass a mod's nether
 * may use) and kept away from the game's lava; carved blocks become air. Its worm is its own, not the overworld's: it ends at y=120, under the nether's roof.
 */
public class MapGenCavesHell extends MapGenBase {
    /** The 1.12 nether carver exposes this air state to subclasses. */
    protected static final IBlockState AIR = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();

    protected void addRoom(long seed, int originalX, int originalZ, ChunkPrimer primer, double x, double y, double z) {
        this.addTunnel(seed, originalX, originalZ, primer, x, y, z, 1.0F + this.rand.nextFloat() * 6.0F, 0.0F, 0.0F, -1, -1, 0.5D);
    }

    protected void addTunnel(long seed, int originalX, int originalZ, ChunkPrimer primer, double x, double y, double z, float width, float yaw, float pitch,
            int step, int maxStep, double scaleY) {
        double centerX = originalX * 16 + 8;
        double centerZ = originalZ * 16 + 8;
        float yawDrift = 0.0F;
        float pitchDrift = 0.0F;
        Random random = new Random(seed);
        if (maxStep <= 0) {
            int limit = this.range * 16 - 16;
            maxStep = limit - random.nextInt(limit / 4);
        }
        boolean room = false;
        if (step == -1) {
            step = maxStep / 2;
            room = true;
        }
        int branchAt = random.nextInt(maxStep / 2) + maxStep / 4;
        for (boolean steep = random.nextInt(6) == 0; step < maxStep; ++step) {
            double radius = 1.5D + (double) (MathHelper.sin((float) step * (float) Math.PI / (float) maxStep) * width);
            double radiusY = radius * scaleY;
            float cos = MathHelper.cos(pitch);
            float sin = MathHelper.sin(pitch);
            x += MathHelper.cos(yaw) * cos;
            y += sin;
            z += MathHelper.sin(yaw) * cos;
            pitch = steep ? pitch * 0.92F : pitch * 0.7F;
            pitch += pitchDrift * 0.1F;
            yaw += yawDrift * 0.1F;
            pitchDrift *= 0.9F;
            yawDrift *= 0.75F;
            pitchDrift += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            yawDrift += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
            if (!room && step == branchAt && width > 1.0F) {
                this.addTunnel(random.nextLong(), originalX, originalZ, primer, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw - ((float) Math.PI / 2F),
                        pitch / 3.0F, step, maxStep, 1.0D);
                this.addTunnel(random.nextLong(), originalX, originalZ, primer, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw + ((float) Math.PI / 2F),
                        pitch / 3.0F, step, maxStep, 1.0D);
                return;
            }
            if (room || random.nextInt(4) != 0) {
                double dx = x - centerX;
                double dz = z - centerZ;
                double remaining = maxStep - step;
                double reach = width + 2.0F + 16.0F;
                if (dx * dx + dz * dz - remaining * remaining > reach * reach) return;
                if (x >= centerX - 16.0D - radius * 2.0D && z >= centerZ - 16.0D - radius * 2.0D && x <= centerX + 16.0D + radius * 2.0D
                        && z <= centerZ + 16.0D + radius * 2.0D) {
                    int minX = Math.max(MapGenCaves.floor(x - radius) - originalX * 16 - 1, 0);
                    int maxX = Math.min(MapGenCaves.floor(x + radius) - originalX * 16 + 1, 16);
                    int minY = Math.max(MapGenCaves.floor(y - radiusY) - 1, 1);
                    int maxY = Math.min(MapGenCaves.floor(y + radiusY) + 1, 120);
                    int minZ = Math.max(MapGenCaves.floor(z - radius) - originalZ * 16 - 1, 0);
                    int maxZ = Math.min(MapGenCaves.floor(z + radius) - originalZ * 16 + 1, 16);
                    boolean lava = false;
                    for (int bx = minX; !lava && bx < maxX; ++bx) {
                        for (int bz = minZ; !lava && bz < maxZ; ++bz) {
                            for (int by = maxY + 1; !lava && by >= minY - 1; --by) {
                                if (by >= 0 && by < 128) {
                                    Block block = primer.getBlockState(bx, by, bz).getBlock();
                                    if (block == Blocks.FLOWING_LAVA || block == Blocks.LAVA) lava = true;
                                    if (by != minY - 1 && bx != minX && bx != maxX - 1 && bz != minZ && bz != maxZ - 1) by = minY;
                                }
                            }
                        }
                    }
                    if (!lava) {
                        for (int bx = minX; bx < maxX; ++bx) {
                            double rx = ((double) (bx + originalX * 16) + 0.5D - x) / radius;
                            for (int bz = minZ; bz < maxZ; ++bz) {
                                double rz = ((double) (bz + originalZ * 16) + 0.5D - z) / radius;
                                if (rx * rx + rz * rz < 1.0D) {
                                    for (int by = maxY; by > minY; --by) {
                                        double ry = ((double) (by - 1) + 0.5D - y) / radiusY;
                                        if (ry > -0.7D && rx * rx + ry * ry + rz * rz < 1.0D) {
                                            Block block = primer.getBlockState(bx, by, bz).getBlock();
                                            if (block == Blocks.NETHERRACK || block == Blocks.DIRT || block == Blocks.GRASS) primer.setBlockState(bx, by, bz, AIR);
                                        }
                                    }
                                }
                            }
                        }
                        if (room) break;
                    }
                }
            }
        }
    }

    @Override
    protected void recursiveGenerate(World worldIn, int chunkX, int chunkZ, int originalX, int originalZ, ChunkPrimer chunkPrimerIn) {
        int count = this.rand.nextInt(this.rand.nextInt(this.rand.nextInt(10) + 1) + 1);
        if (this.rand.nextInt(5) != 0) count = 0;
        for (int j = 0; j < count; ++j) {
            double x = chunkX * 16 + this.rand.nextInt(16);
            double y = this.rand.nextInt(128);
            double z = chunkZ * 16 + this.rand.nextInt(16);
            int tunnels = 1;
            if (this.rand.nextInt(4) == 0) {
                this.addRoom(this.rand.nextLong(), originalX, originalZ, chunkPrimerIn, x, y, z);
                tunnels += this.rand.nextInt(4);
            }
            for (int l = 0; l < tunnels; ++l) {
                float yaw = this.rand.nextFloat() * ((float) Math.PI * 2F);
                float pitch = (this.rand.nextFloat() - 0.5F) * 2.0F / 8.0F;
                float width = this.rand.nextFloat() * 2.0F + this.rand.nextFloat();
                this.addTunnel(this.rand.nextLong(), originalX, originalZ, chunkPrimerIn, x, y, z, width * 2.0F, yaw, pitch, 0, 0, 0.5D);
            }
        }
    }
}
