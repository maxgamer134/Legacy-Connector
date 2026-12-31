package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingAttackEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingDamageEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingHurtEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * Forge 1.20.1's damage hooks ({@code ForgeHooks.onLivingAttack/onLivingHurt/onLivingDamage/onShieldBlock}), which mods call when they run their own damage
 * code. NeoForge 21 replaced them with the {@code DamageContainer} pipeline. These keep 1.20.1's contract: they post the same 1.20.1 event a mod's
 * listeners know and answer as Forge did. For the game's own damage the attack event comes from {@link #attackGoesOn} at the start of {@code hurt}, the
 * hurt and damage events from {@link #hurt} and {@link #damage} inside {@code actuallyHurt}, the shield event from {@code Forge1201Events}.
 */
public final class DamageHooks1201 {
    private DamageHooks1201() {
    }

    /** True when the attack goes on: always for players (Forge posts their attack event from the player's own hurt path), else unless a listener cancels. */
    public static boolean onLivingAttack(LivingEntity entity, DamageSource source, float amount) {
        return entity instanceof Player || !NeoForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount)).isCanceled();
    }

    /**
     * The hurt event at the start of {@code actuallyHurt}: after the shield, and inside the hurt time with the part above the last hit only. {@code before} is
     * the hit up to here ({@link HurtAmount1201}). The answer is what the armor gets; at 0 or less (cancelled, or nothing left) the method is to stop and the
     * container stays as it is: hurt time, anger, knock-back and the answer of {@code hurt} are those of a hit, as 1.20.1 left them.
     */
    public static float hurt(LivingEntity entity, DamageSource source, DamageContainer container, float before) {
        float amount = onLivingHurt(entity, source, before);
        if (!(amount <= 0) && amount != container.getNewDamage()) container.setNewDamage(amount);
        return amount;
    }

    /** The damage event, once the absorption hearts are used up: what goes off the health. NeoForge's {@code Pre} stands before the absorption. */
    public static float damage(LivingEntity entity, DamageSource source, DamageContainer container) {
        float before = container.getNewDamage();
        float amount = onLivingDamage(entity, source, before);
        if (amount != before) container.setNewDamage(amount);
        HurtAmount1201.done(container);
        return amount;
    }

    /** The event the game itself posts at the start of {@code hurt}, players included; false when a listener cancels. Nothing is asked without such a mod. */
    public static boolean attackGoesOn(LivingEntity entity, DamageSource source, float amount) {
        if (org.kylebeep.legacyconnector.core.AttackChecks.canceled(entity, source, amount)) return false;
        return !Forge1201Runtime.active() || !NeoForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount)).isCanceled();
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
