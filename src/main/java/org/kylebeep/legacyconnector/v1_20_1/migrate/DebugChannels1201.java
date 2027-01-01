package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.ResourceLocation;

/** The channels of the game's debug packets, constants of {@code ClientboundCustomPayloadPacket} up to 1.20.1 (payload types of their own now). */
public final class DebugChannels1201 {
    private DebugChannels1201() {}

    public static ResourceLocation debugNeighborsUpdate() {
        return ResourceLocation.withDefaultNamespace("debug/neighbors_update");
    }

    public static ResourceLocation debugStructures() {
        return ResourceLocation.withDefaultNamespace("debug/structures");
    }

    public static ResourceLocation debugWorldgenAttempt() {
        return ResourceLocation.withDefaultNamespace("debug/worldgen_attempt");
    }

    public static ResourceLocation debugPoiTicketCount() {
        return ResourceLocation.withDefaultNamespace("debug/poi_ticket_count");
    }

    public static ResourceLocation debugPoiAdded() {
        return ResourceLocation.withDefaultNamespace("debug/poi_added");
    }

    public static ResourceLocation debugPoiRemoved() {
        return ResourceLocation.withDefaultNamespace("debug/poi_removed");
    }

    public static ResourceLocation debugVillageSections() {
        return ResourceLocation.withDefaultNamespace("debug/village_sections");
    }

    public static ResourceLocation debugGoalSelector() {
        return ResourceLocation.withDefaultNamespace("debug/goal_selector");
    }

    public static ResourceLocation debugBrain() {
        return ResourceLocation.withDefaultNamespace("debug/brain");
    }

    public static ResourceLocation debugBee() {
        return ResourceLocation.withDefaultNamespace("debug/bee");
    }

    public static ResourceLocation debugHive() {
        return ResourceLocation.withDefaultNamespace("debug/hive");
    }

    public static ResourceLocation debugGameTestAddMarker() {
        return ResourceLocation.withDefaultNamespace("debug/game_test_add_marker");
    }

    public static ResourceLocation debugGameTestClear() {
        return ResourceLocation.withDefaultNamespace("debug/game_test_clear");
    }

    public static ResourceLocation debugRaids() {
        return ResourceLocation.withDefaultNamespace("debug/raids");
    }

    public static ResourceLocation debugGameEvent() {
        return ResourceLocation.withDefaultNamespace("debug/game_event");
    }

    public static ResourceLocation debugGameEventListeners() {
        return ResourceLocation.withDefaultNamespace("debug/game_event_listeners");
    }


    /** 1.20.1's private {@code DebugPackets.sendPacketToAllPlayers(level, data, channel)}: the payload is an object of its own type now. */
    public static void sendToAll(net.minecraft.server.level.ServerLevel level, net.minecraft.network.FriendlyByteBuf data, ResourceLocation channel) {
        var packet = FacadeCompat.newClientboundPayload(channel, data);
        for (net.minecraft.server.level.ServerPlayer player : level.players()) player.connection.send(packet);
    }
}
