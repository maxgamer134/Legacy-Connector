package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** {@code MinecartCollisionEvent} for the carts of the game and of modern mods (an old mod's own cart posts it itself). */
public final class CartCollisions {
    private CartCollisions() {}

    public static void touched(AbstractMinecart cart, Entity other) {
        if (other == null) return;
        var old = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (old.mcc$hasListeners(legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent.class)
                && EntityBridge.wrap(cart) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart view) {
            old.post(new legacyconnector.v1_7_10.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent(view, EntityBridge.wrap(other)));
        }
        var bus = legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        if (bus.mcc$hasListeners(legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent.class)
                && EntityBridge1122.wrap(cart) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart view) {
            bus.post(new legacyconnector.v1_12_2.net.minecraftforge.event.entity.minecart.MinecartCollisionEvent(view, EntityBridge1122.wrap(other)));
        }
    }
}
