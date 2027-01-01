package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * A bucket of a 1.16 or 1.17 mod that pours in its own way ({@code emptyBucket(player, level, pos, hit)}, 1.17's {@code emptyContents}). The game asked that
 * method when the bucket was used, when a dispenser poured it and when the place beside a full block was tried; 1.21.1 asks one that is given the stack too, and
 * that one never asks the old.
 */
public final class Buckets1165 {
    private Buckets1165() {}

    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Class<?> owner = pourer(type);
            return owner != null && old(LegacyCallers.sourceVersion(owner));
        }
    };

    /** Whether the bucket's class, one of a mod of 1.17.1 or older, has the old method itself. */
    public static boolean poursItself(BucketItem bucket) {
        return bucket.getClass() != BucketItem.class && OWN.get(bucket.getClass());
    }

    /** The class below the game's bucket that has the method without the stack, if it is the last word: none below it has the one with the stack. */
    static Class<?> pourer(Class<?> bucket) {
        for (Class<?> c = bucket; c != null && c != BucketItem.class; c = c.getSuperclass()) {
            if (declares(c, Player.class, Level.class, BlockPos.class, BlockHitResult.class, net.minecraft.world.item.ItemStack.class)) return null;
            if (declares(c, Player.class, Level.class, BlockPos.class, BlockHitResult.class)) return c;
        }
        return null;
    }

    private static boolean declares(Class<?> c, Class<?>... params) {
        return org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "emptyContents", params);
    }

    /** Forge 40 (1.18.2) brought the method with the stack. */
    static boolean old(String version) {
        return version != null && (version.startsWith("1.13") || version.startsWith("1.14") || version.startsWith("1.15") || version.startsWith("1.16") || version.startsWith("1.17"));
    }
}
