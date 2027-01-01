package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.world.entity.player.Player;

/**
 * Where a player's legacy {@code LivingUpdateEvent} is posted: at {@code Player.tick}'s {@code super.tick()} call
 * ({@code PlayerLivingUpdateMixin}). 1.7.10 and 1.12.2 posted it first in {@code EntityLivingBase.onUpdate}, after
 * the start of {@code EntityPlayer.onUpdate}, where 1.12.2 reset noClip to {@code isSpectator()} (1.7.10 did not); posted before
 * the tick, a handler's noClip (Speedster Heroes' and Fisk's Heroes' phasing) was undone before the move. Every other living entity still gets the event before its tick. Holds no
 * legacy types, so the mixin reads it whatever versions are loaded.
 */
public final class PlayerLivingUpdate {
    private static final List<Predicate<Player>> HOOKS = new CopyOnWriteArrayList<>();

    private PlayerLivingUpdate() {
    }

    /** A version's event bridge: posts its LivingUpdateEvent for the player, true when a handler cancelled it. */
    public static void add(Predicate<Player> hook) {
        HOOKS.add(hook);
    }

    /** Posts every version's event in turn, as the tick listeners did; true (the living tick is skipped) once one is cancelled. */
    public static boolean post(Player player) {
        for (Predicate<Player> hook : HOOKS) {
            if (hook.test(player)) return true;
        }
        return false;
    }
}
