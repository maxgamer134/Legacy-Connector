package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartInteractEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.core.EntityClickOnce;

/** Forge 1.7.10's events for what mobs and carts of the game do. */
public final class GameAsks1710 {
    private GameAsks1710() {}

    static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOW, GameAsks1710::cartClicked); // after EntityInteractEvent, which came first
    }

    /** A living entity remembers who hurt it: Forge posted the same event as for a mob's target. */
    public static void revenge(LivingEntity entity, LivingEntity attacker) {
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(LivingSetAttackTargetEvent.class) || !(EntityBridge.wrap(entity) instanceof EntityLivingBase living)) return;
        MinecraftForge.EVENT_BUS.post(new LivingSetAttackTargetEvent(living, attacker != null && EntityBridge.wrap(attacker) instanceof EntityLivingBase by ? by : null));
    }

    /** A click on a cart of the game; a mod's own cart posts it in its {@code interactFirst}. */
    static void cartClicked(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof AbstractMinecart) || !MinecraftForge.EVENT_BUS.mcc$hasListeners(MinecartInteractEvent.class)) return;
        if (!(EntityBridge.wrap(e.getTarget()) instanceof EntityMinecart cart) || !(EntityBridge.wrap(e.getEntity()) instanceof EntityPlayer player)) return;
        if (EntityClickOnce.canceled(e.getEntity(), e.getTarget(), e.getHand() == InteractionHand.MAIN_HAND, () -> MinecraftForge.EVENT_BUS.post(new MinecartInteractEvent(cart, player)))) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
