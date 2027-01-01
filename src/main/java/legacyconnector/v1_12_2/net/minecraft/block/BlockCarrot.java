package legacyconnector.v1_12_2.net.minecraft.block;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;

/** 1.12.2 carrots: a crop whose seed and harvest are both carrots. */
public class BlockCarrot extends BlockCrops {
    private static final AxisAlignedBB[] CARROT_AABB = {new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.125D, 1.0D), new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.1875D, 1.0D),
            new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.25D, 1.0D), new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.3125D, 1.0D),
            new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.375D, 1.0D), new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.4375D, 1.0D),
            new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.5D, 1.0D), new AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.5625D, 1.0D)};

    @Override
    protected Item getSeed() {
        return legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT;
    }

    @Override
    protected Item getCrop() {
        return legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT;
    }

    /** Lower than wheat. */
    @Override
    public AxisAlignedBB mcc$staticBounds(IBlockState state) {
        return CARROT_AABB[Math.max(0, Math.min(7, state.getValue(getAgeProperty())))];
    }
}
