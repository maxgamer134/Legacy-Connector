package org.kylebeep.legacyconnector.core.drive;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;

/**
 * The driver's player: a real server player (not a fake player, which mods and NeoForge treat differently) with no client behind it. What the game
 * sends it goes nowhere. It takes no harm, does not die, and stays in its dimension, but when the driver says so; the driver ticks it as a
 * connection would.
 */
final class DrivePlayer extends ServerPlayer {
    private static final GameProfile PROFILE = new GameProfile(UUID.nameUUIDFromBytes("legacyconnector:drive".getBytes(StandardCharsets.UTF_8)), "LcDriver");

    /** Set around the driver's own death and dimension steps. */
    boolean mortal, travels;

    DrivePlayer(MinecraftServer server, ServerLevel level) {
        super(server, level, PROFILE, ClientInformation.createDefault());
        Connection wire = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(wire); // a channel, so that a mod asking about it gets an answer
        new Deaf(server, wire, this);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !mortal;
    }

    @Override
    public void die(DamageSource source) {
        if (mortal) super.die(source);
        else setHealth(getMaxHealth());
    }

    @Override
    public Entity changeDimension(DimensionTransition transition) {
        return travels ? super.changeDimension(transition) : this;
    }

    private static final class Deaf extends ServerGamePacketListenerImpl {
        Deaf(MinecraftServer server, Connection wire, ServerPlayer player) {
            super(server, wire, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet) {}

        @Override
        public void send(Packet<?> packet, PacketSendListener listener) {}

        @Override
        public void disconnect(Component reason) {}

        @Override
        public void disconnect(DisconnectionDetails details) {}
    }
}
