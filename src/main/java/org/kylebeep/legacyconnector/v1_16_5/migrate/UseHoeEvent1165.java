package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Forge 36's {@code UseHoeEvent} (removed in Forge 37: hoes till through {@code BlockToolModificationEvent}). Posted on the game bus when a player tills
 * for real (not a simulation), before the block answers, as Forge 36's {@code HoeItem.useOn} did through {@code ForgeEventFactory.onHoeUse}: cancelled,
 * the hoe does nothing; {@code ALLOW}, a mod tilled the block itself, so the hoe takes one point of damage and the block is not changed again.
 * The bridge is installed with the layer's 1.20.1 runtime ({@code Registry1165.install}).
 */
@legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult
public class UseHoeEvent1165 extends PlayerEvent implements ICancellableEvent {
    private final UseOnContext context;

    private static boolean installed;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(UseHoeEvent1165::fromToolModification);
    }

    public UseHoeEvent1165(UseOnContext context) {
        super(context.getPlayer());
        this.context = context;
    }

    public UseOnContext getContext() {
        return context;
    }

    /** Forge 36's {@code PlayerEvent.getPlayer()}. */
    public Player getPlayer() {
        return getEntity();
    }

    public void setResult(legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result result) {
        legacyconnector.v1_20_1.ForgeApi1201.eventSetResult(this, result);
    }

    public legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result getResult() {
        return legacyconnector.v1_20_1.ForgeApi1201.eventGetResult(this);
    }

    public boolean hasResult() {
        return true;
    }

    public boolean isCancelable() {
        return true;
    }

    private static void fromToolModification(BlockEvent.BlockToolModificationEvent event) {
        if (event.isSimulated() || event.getItemAbility() != ItemAbilities.HOE_TILL) return;
        UseOnContext context = event.getContext();
        if (context.getPlayer() == null) return;   // Forge 36 posted it only for a player's hoe
        UseHoeEvent1165 hoe = new UseHoeEvent1165(context);
        NeoForge.EVENT_BUS.post(hoe);
        if (hoe.isCanceled()) {
            event.setCanceled(true);
            return;
        }
        if (legacyconnector.v1_20_1.ForgeApi1201.storedResult(hoe) == legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW) {
            if (!context.getLevel().isClientSide) {
                context.getItemInHand().hurtAndBreak(1, context.getPlayer(), net.minecraft.world.entity.LivingEntity.getSlotForHand(context.getHand()));
            }
            event.setCanceled(true);
        }
    }
}
