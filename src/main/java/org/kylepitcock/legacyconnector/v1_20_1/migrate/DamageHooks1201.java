package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingAttackEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingDamageEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingHurtEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 1.20.1's damage hooks ({@code ForgeHooks.onLivingAttack/onLivingHurt/onLivingDamage/onShieldBlock}), which mods call when they run their own damage
 * code. NeoForge 21 replaced them with the {@code DamageContainer} pipeline. These keep 1.20.1's contract: they post the same 1.20.1 event a mod's
 * listeners know (the layer posts those events from NeoForge's own pipeline for vanilla damage, {@code Forge1201Events}) and answer as Forge did.
 */
public final class DamageHooks1201 {
    private DamageHooks1201() {
    }

    /** True when the attack goes on: always for players (Forge posts their attack event from the player's own hurt path), else unless a listener cancels. */
    public static boolean onLivingAttack(LivingEntity entity, DamageSource source, float amount) {
        return entity instanceof Player || !NeoForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount)).isCanceled();
    }

    /** The hurt amount after the listeners (before armor); 0 when one cancels. */
    public static float onLivingHurt(LivingEntity entity, DamageSource source, float amount) {
        LivingHurtEvent event = NeoForge.EVENT_BUS.post(new LivingHurtEvent(entity, source, amount));
        return event.isCanceled() ? 0 : event.getAmount();
    }

    /** The damage after the listeners (after armor and enchantments); 0 when one cancels. */
    public static float onLivingDamage(LivingEntity entity, DamageSource source, float amount) {
        LivingDamageEvent event = NeoForge.EVENT_BUS.post(new LivingDamageEvent(entity, source, amount));
        return event.isCanceled() ? 0 : event.getAmount();
    }

    /** The shield block event after the listeners; the caller reads whether it was cancelled, the blocked damage and whether the shield takes damage. */
    public static ShieldBlockEvent onShieldBlock(LivingEntity blocker, DamageSource source, float blocked) {
        return NeoForge.EVENT_BUS.post(new ShieldBlockEvent(blocker, source, blocked));
    }
}
