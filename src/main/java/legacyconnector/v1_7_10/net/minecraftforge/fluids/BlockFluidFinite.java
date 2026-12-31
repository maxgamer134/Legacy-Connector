package legacyconnector.v1_7_10.net.minecraftforge.fluids;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Forge 1.7.10 fluid with a conserved amount: it falls as a whole, and levels out between neighbours. */
public class BlockFluidFinite extends BlockFluidBase {
    public BlockFluidFinite(Fluid fluid, Material material) {
        super(fluid, material);
    }

    @Override
    public int getQuantaValue(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null || block.isAir(world, x, y, z)) return 0;
        if (block != this) return -1;
        return world.getBlockMetadata(x, y, z) + 1;
    }

    @Override
    public boolean canCollideCheck(int meta, boolean fullHit) {
        return fullHit && meta == quantaPerBlock - 1;
    }

    @Override
    public int getMaxRenderHeightMeta() {
        return quantaPerBlock - 1;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random rand) {
        int before = world.getBlockMetadata(x, y, z) + 1;
        int quanta = tryToFlowVerticallyInto(world, x, y, z, before);
        if (quanta < 1) return;
        boolean changed = quanta != before;
        if (quanta == 1) {
            if (changed) world.setBlockMetadataWithNotify(x, y, z, 0, 2);
            return;
        }

        // what stands in the way beside it goes
        int[][] sides = {{x, z - 1}, {x, z + 1}, {x - 1, z}, {x + 1, z}};
        for (int[] at : sides) {
            if (displaceIfPossible(world, at[0], y, at[1])) world.setBlock(at[0], y, at[1], Blocks.air);
        }

        // levels out with the neighbours that hold less
        int[] theirs = new int[4];
        int total = quanta;
        int count = 1;
        for (int i = 0; i < 4; i++) {
            theirs[i] = getQuantaValueBelow(world, sides[i][0], y, sides[i][1], quanta - 1);
            if (theirs[i] >= 0) {
                count++;
                total += theirs[i];
            }
        }
        if (count == 1) {
            if (changed) world.setBlockMetadataWithNotify(x, y, z, quanta - 1, 2);
            return;
        }
        int each = total / count;
        int rest = total % count;
        for (int i = 0; i < 4; i++) {
            if (theirs[i] < 0) continue;
            int share = each;
            if (rest == count || rest > 1 && rand.nextInt(count - rest) != 0) {
                share++;
                rest--;
            }
            if (share != theirs[i]) {
                if (share == 0) world.setBlock(sides[i][0], y, sides[i][1], Blocks.air);
                else world.setBlock(sides[i][0], y, sides[i][1], this, share - 1, 2);
                world.scheduleBlockUpdate(sides[i][0], y, sides[i][1], this, tickRate);
            }
            count--;
        }
        if (rest > 0) each++;
        world.setBlockMetadataWithNotify(x, y, z, each - 1, 2);
    }

    /** Lets an amount fall (or rise) into the next cell, changing places with a fluid that belongs above it; answers what is left here. */
    public int tryToFlowVerticallyInto(World world, int x, int y, int z, int amount) {
        int next = y + densityDir;
        if (next < world.mcc$buildBottom() || next >= world.getHeight()) { // Forge asked for a y below 0, the old bottom
            world.setBlock(x, y, z, Blocks.air);
            return 0;
        }
        int there = getQuantaValueBelow(world, x, next, z, quantaPerBlock);
        if (there >= 0) {
            there += amount;
            if (there > quantaPerBlock) {
                world.setBlock(x, next, z, this, quantaPerBlock - 1, 3);
                world.scheduleBlockUpdate(x, next, z, this, tickRate);
                return there - quantaPerBlock;
            }
            if (there <= 0) return amount;
            world.setBlock(x, next, z, this, there - 1, 3);
            world.scheduleBlockUpdate(x, next, z, this, tickRate);
            world.setBlock(x, y, z, Blocks.air);
            return 0;
        }
        int other = getDensity(world, x, next, z);
        if (other == Integer.MAX_VALUE) {
            if (!displaceIfPossible(world, x, next, z)) return amount;
            world.setBlock(x, next, z, this, amount - 1, 3);
            world.scheduleBlockUpdate(x, next, z, this, tickRate);
            world.setBlock(x, y, z, Blocks.air);
            return 0;
        }
        if (densityDir < 0 ? other >= density : other <= density) return amount;
        BlockFluidBase block = (BlockFluidBase) world.getBlock(x, next, z);
        int meta = world.getBlockMetadata(x, next, z);
        world.setBlock(x, next, z, this, amount - 1, 3);
        world.setBlock(x, y, z, block, meta, 3);
        world.scheduleBlockUpdate(x, next, z, this, tickRate);
        world.scheduleBlockUpdate(x, y, z, block, block.tickRate(world));
        return 0;
    }

    /** Whatever is there; Forge empties the block before it counts, so what a real drain hands out is empty. */
    @Override
    public FluidStack drain(World world, int x, int y, int z, boolean doDrain) {
        if (doDrain) world.setBlock(x, y, z, Blocks.air);
        return new FluidStack(getFluid(), legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_float(
                getQuantaPercentage(world, x, y, z) * FluidContainerRegistry.BUCKET_VOLUME));
    }

    @Override
    public boolean canDrain(World world, int x, int y, int z) {
        return true;
    }
}
