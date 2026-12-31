package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.SweepAttackEvent;

/**
 * An attack that a mod from before 1.9 makes with a player. Those games had no attack cooldown and no sweep. A fake player never ticks, so its cooldown
 * never runs down and every hit would deal a fifth of its damage: it hits with full strength here, and only its target. A real player keeps the fighting
 * rules of the game, whoever asks for the attack.
 */
public final class FakePlayerAttacks {
    private static final Field TICKER = ObfuscationReflectionHelper.findField(LivingEntity.class, "attackStrengthTicker");
    /** The fake player whose attack is running on this thread. */
    private static final ThreadLocal<Player> ATTACKING = new ThreadLocal<>();

    static {
        NeoForge.EVENT_BUS.addListener(SweepAttackEvent.class, FakePlayerAttacks::onSweep);
    }

    private FakePlayerAttacks() {}

    static void onSweep(SweepAttackEvent e) {
        if (ATTACKING.get() == e.getEntity()) e.setSweeping(false);
    }

    public static void attack(Player player, Entity target) {
        if (!(player instanceof FakePlayer)) {
            player.attack(target);
            return;
        }
        try {
            TICKER.setInt(player, Math.max(TICKER.getInt(player), Mth.ceil(player.getCurrentItemAttackStrengthDelay())));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // findField opened it
        }
        Player outer = ATTACKING.get();
        ATTACKING.set(player);
        try {
            player.attack(target);
        } finally {
            if (outer == null) ATTACKING.remove();
            else ATTACKING.set(outer);
        }
    }
}
