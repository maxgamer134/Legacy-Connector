package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** Mods' blocks that call themselves air (a light in the air, a gas): Forge's {@code isAirBlock} asked {@code Block.isAir}, which is the air material unless a mod answers. */
public final class OwnAir1710 {
    /** Whether a class of blocks has its own answer; most have not, and world generation asks very often. */
    private static final ClassValue<Boolean> ANSWERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("isAir", IBlockAccess.class, int.class, int.class, int.class).getDeclaringClass() != Block.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return true; // the class names something that is missing here: the call itself does not need it
            }
        }
    };

    private OwnAir1710() {}

    public static boolean says(BlockState state, IBlockAccess world, int x, int y, int z) {
        return state.getBlock() instanceof LegacyBlockAdapter adapter && adapter.legacy() instanceof Block block && says(block, world, x, y, z);
    }

    static boolean says(Block block, IBlockAccess world, int x, int y, int z) {
        return ANSWERS.get(block.getClass()) ? block.isAir(world, x, y, z) : block.getMaterial() == Material.air;
    }
}
