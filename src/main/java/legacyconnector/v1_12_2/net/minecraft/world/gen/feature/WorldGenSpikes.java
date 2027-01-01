package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2's obsidian pillar of the End with its crystal, by 1.12.2's algorithm. */
public class WorldGenSpikes extends WorldGenerator {
    private boolean crystalInvulnerable;
    private EndSpike spike;
    private BlockPos beamTarget;

    public WorldGenSpikes() {
        super(false);
    }

    public void setSpike(EndSpike spikeIn) {
        this.spike = spikeIn;
    }

    public void setCrystalInvulnerable(boolean invulnerable) {
        this.crystalInvulnerable = invulnerable;
    }

    public void setBeamTarget(BlockPos pos) {
        this.beamTarget = pos;
    }

    @Override
    public boolean generate(World worldIn, Random rand, BlockPos position) {
        if (spike == null) throw new IllegalStateException("Decoration requires priming with a spike");
        int radius = spike.getRadius(), top = spike.getHeight();
        BlockPos from = new BlockPos(position.getX() - radius, 0, position.getZ() - radius);
        BlockPos to = new BlockPos(position.getX() + radius, top + 10, position.getZ() + radius);
        // the pillar, and air around and above it where the island could reach it
        for (BlockPos.MutableBlockPos at : BlockPos.getAllInBoxMutable(from, to)) {
            if (at.distanceSq(position.getX(), at.getY(), position.getZ()) <= (double) (radius * radius + 1) && at.getY() < top) {
                setBlockAndNotifyAdequately(worldIn, at, Blocks.OBSIDIAN.getDefaultState());
            } else if (at.getY() > 65) {
                setBlockAndNotifyAdequately(worldIn, at, Blocks.AIR.getDefaultState());
            }
        }
        if (spike.isGuarded()) {
            for (int i = -2; i <= 2; i++) {
                for (int k = -2; k <= 2; k++) {
                    if (Math.abs(i) == 2 || Math.abs(k) == 2) {
                        for (int up = 0; up < 3; up++) bars(worldIn, position.getX() + i, top + up, position.getZ() + k);
                    }
                    bars(worldIn, position.getX() + i, top + 3, position.getZ() + k);
                }
            }
        }
        EntityEnderCrystal crystal = new EntityEnderCrystal(worldIn);
        crystal.setBeamTarget(beamTarget);
        crystal.setEntityInvulnerable(crystalInvulnerable);
        crystal.setLocationAndAngles((float) position.getX() + 0.5F, top + 1, (float) position.getZ() + 0.5F, rand.nextFloat() * 360.0F, 0.0F);
        worldIn.spawnEntity(crystal);
        setBlockAndNotifyAdequately(worldIn, new BlockPos(position.getX(), top, position.getZ()), Blocks.BEDROCK.getDefaultState());
        return true;
    }

    private void bars(World world, int x, int y, int z) {
        setBlockAndNotifyAdequately(world, new BlockPos(x, y, z), Blocks.IRON_BARS.getDefaultState());
    }

    /** One End pillar: centre, radius, height and whether iron bars guard its crystal. */
    public static class EndSpike {
        private final int centerX;
        private final int centerZ;
        private final int radius;
        private final int height;
        private final boolean guarded;
        private final AxisAlignedBB topBoundingBox;

        public EndSpike(int centerXIn, int centerZIn, int radiusIn, int heightIn, boolean guardedIn) {
            this(new net.minecraft.world.level.levelgen.feature.SpikeFeature.EndSpike(centerXIn, centerZIn, radiusIn, heightIn, guardedIn));
        }

        private EndSpike(net.minecraft.world.level.levelgen.feature.SpikeFeature.EndSpike modern) {
            this.centerX = modern.getCenterX();
            this.centerZ = modern.getCenterZ();
            this.radius = modern.getRadius();
            this.height = modern.getHeight();
            this.guarded = modern.isGuarded();
            this.topBoundingBox = new AxisAlignedBB(centerX - radius, 0.0D, centerZ - radius, centerX + radius, 256.0D, centerZ + radius);
        }

        public static EndSpike mcc$of(net.minecraft.world.level.levelgen.feature.SpikeFeature.EndSpike modern) {
            return modern == null ? null : new EndSpike(modern);
        }

        public boolean doesStartInChunk(BlockPos pos) {
            int i = this.centerX - this.radius;
            int j = this.centerZ - this.radius;
            return pos.getX() == (i & -16) && pos.getZ() == (j & -16);
        }

        public int getCenterX() {
            return centerX;
        }

        public int getCenterZ() {
            return centerZ;
        }

        public int getRadius() {
            return radius;
        }

        public int getHeight() {
            return height;
        }

        public boolean isGuarded() {
            return guarded;
        }

        public AxisAlignedBB getTopBoundingBox() {
            return topBoundingBox;
        }
    }
}
