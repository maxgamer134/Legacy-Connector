package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

/**
 * Bone meal an old mod's own code puts on a block ({@code ItemDye.applyBonemeal}: farm machines, growth items). Grass took it whatever stood on it (1.7.10
 * {@code BlockGrass.func_149851_a}, 1.12.2 {@code BlockGrass.canGrow}: always true) and grew plants on the free places around; 1.21.1 asks for air above. A
 * player's bone meal and a modern mod's keep today's rule.
 */
public final class OldBoneMeal {
    private record Place(LevelReader level, BlockPos pos) {}

    /** The block this thread is giving bone meal for an old mod. */
    private static final ThreadLocal<Place> NOW = new ThreadLocal<>();

    private OldBoneMeal() {}

    public static boolean apply(ItemStack stack, Level level, BlockPos pos, Player player) {
        Place outer = NOW.get();
        NOW.set(new Place(level, pos.immutable()));
        try {
            return BoneMealItem.applyBonemeal(stack, level, pos, player);
        } finally {
            if (outer == null) NOW.remove();
            else NOW.set(outer);
        }
    }

    /** Whether an old mod's bone meal is asking about this very block. */
    public static boolean asks(LevelReader level, BlockPos pos) {
        Place now = NOW.get();
        return now != null && now.level == level && now.pos.equals(pos);
    }
}
