package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Helpers of the {@code changed-*} tables: what 1.20.5 and 1.20.6 code calls and 1.21 takes in another form. */
public final class Later120Compat {
    private Later120Compat() {}

    /** The burning time was a whole number of seconds until 1.21. */
    public static void igniteForSeconds(Entity entity, int seconds) {
        entity.igniteForSeconds((float) seconds);
    }

    /** The same for a holder that may be no player. */
    public static void hurtAndBreak(ItemStack stack, int amount, RandomSource random, net.minecraft.world.entity.LivingEntity holder, Runnable broken) {
        var level = holder != null && holder.level() instanceof net.minecraft.server.level.ServerLevel own ? own : ServerLifecycleHooks.getCurrentServer().overworld();
        stack.hurtAndBreak(amount, level, holder, item -> broken.run());
    }

    /** 1.20.5 damaged a stack with a random source and no level; 1.21 takes the level and draws from it. The player may be null, as then. */
    public static void hurtAndBreak(ItemStack stack, int amount, RandomSource random, ServerPlayer player, Runnable broken) {
        var level = player != null ? player.serverLevel() : ServerLifecycleHooks.getCurrentServer().overworld();
        stack.hurtAndBreak(amount, level, player, item -> broken.run());
    }
}
