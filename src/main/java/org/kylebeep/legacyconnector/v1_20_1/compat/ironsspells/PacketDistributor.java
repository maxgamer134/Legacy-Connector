package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Stands in for the mod's {@code setup.PacketDistributor} of 1.20.1. Add-ons send the mod's own packets through it, which are NeoForge payloads in 1.21.1. */
public class PacketDistributor {
    static CustomPacketPayload payload(Object message) {
        if (message instanceof CustomPacketPayload p) return p;
        throw new IllegalArgumentException("Not a packet of Iron's Spells 'n Spellbooks: " + (message == null ? "null" : message.getClass().getName()));
    }

    public static void register() {
    }

    public static void sendToServer(Object message) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(payload(message));
    }

    public static void sendToPlayer(ServerPlayer player, Object message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload(message));
    }

    public static void sendToAllPlayers(Object message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToAllPlayers(payload(message));
    }

    public static void sendToPlayersTrackingEntity(Entity entity, Object message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(entity, payload(message));
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, Object message) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload(message));
    }
}
