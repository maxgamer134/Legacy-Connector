package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.IntSupplier;
import net.minecraft.util.RandomSource;

/**
 * The random source a mod hands to {@code ItemStack.hurt(amount, random, player)}: Unbreaking drew from it. 1.21.1's enchantments draw from the level's; while
 * the mod's call is under way they draw from the mod's ({@code EnchantmentWearRandom1201Mixin}).
 */
public final class WearRandom1201 {
    private WearRandom1201() {}

    private static final ThreadLocal<RandomSource> GIVEN = new ThreadLocal<>();

    static int with(RandomSource random, IntSupplier game) {
        if (random == null) return game.getAsInt();
        RandomSource outer = GIVEN.get();
        GIVEN.set(random);
        try {
            return game.getAsInt();
        } finally {
            if (outer == null) GIVEN.remove();
            else GIVEN.set(outer);
        }
    }

    public static RandomSource insteadOf(RandomSource levels) {
        RandomSource given = GIVEN.get();
        return given != null ? given : levels;
    }
}
