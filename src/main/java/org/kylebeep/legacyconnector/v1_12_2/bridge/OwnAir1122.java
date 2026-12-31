package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/** Mods' blocks that call themselves air (a light in the air, a gas): Forge's {@code isAirBlock} asked {@code Block.isAir}, which is the air material unless a mod answers. */
public final class OwnAir1122 {
    /** Whether a class of blocks has its own answer; most have not, and world generation asks very often. */
    private static final ClassValue<Boolean> ANSWERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("isAir", IBlockState.class, IBlockAccess.class, BlockPos.class).getDeclaringClass() != Block.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return true; // the class names something that is missing here: the call itself does not need it
            }
        }
    };

    private OwnAir1122() {}

    public static boolean says(BlockState state, IBlockAccess world, BlockPos pos) {
        if (!(state.getBlock() instanceof Legacy1122Block host)) return false;
        Block block = host.legacy();
        if (block == null) return false;
        var legacy = world.getBlockState(pos);
        return ANSWERS.get(block.getClass()) ? block.isAir(legacy, world, pos) : legacy.getMaterial() == Material.AIR;
    }
}
