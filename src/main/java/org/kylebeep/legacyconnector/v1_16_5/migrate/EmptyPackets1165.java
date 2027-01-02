package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Defaults of 1.16's empty packets: {@code new X()} with every field at its default, used by a subclass's {@code super()} or a mod's own decoder.
 * 1.17+ has only whole constructors; the {@code =args} rows pass these defaults to them. The record packets (map data, custom payload) cannot be
 * built empty and filled later: a record's fields stay final. The particle packet is a plain class: the layer's access transformer drops
 * {@code final} from its fields, so 1.16's {@code read(buf)} fills it in place.
 */
public final class EmptyPackets1165 {
    private EmptyPackets1165() {}

    /** A line of the player list before it is set (1.16 left it null until then). */
    public static Component noText() {
        return Component.empty();
    }

    public static BlockPos noPos() {
        return null;
    }

    public static BlockEntityType<?> noType() {
        return null;
    }

    public static CompoundTag noTag() {
        return null;
    }

    public static ParticleOptions noParticle() {
        return null;
    }

    public static double zeroD() {
        return 0;
    }

    public static float zeroF() {
        return 0;
    }

    public static int zeroI() {
        return 0;
    }

    /** 1.16's {@code read(buf)} of a particle packet (a mod's own subclass built empty): read by the packet's codec, the fields copied in. */
    public static void readParticles(ClientboundLevelParticlesPacket packet, FriendlyByteBuf buf) {
        ClientboundLevelParticlesPacket read = ClientboundLevelParticlesPacket.STREAM_CODEC.decode(MigrateContext.registryBuf(buf));
        packet.particle = read.getParticle();
        packet.overrideLimiter = read.isOverrideLimiter();
        packet.x = read.getX();
        packet.y = read.getY();
        packet.z = read.getZ();
        packet.xDist = read.getXDist();
        packet.yDist = read.getYDist();
        packet.zDist = read.getZDist();
        packet.maxSpeed = read.getMaxSpeed();
        packet.count = read.getCount();
    }

    /** 1.16's {@code write(buf)} of a particle packet: written by the packet's codec. */
    public static void writeParticles(ClientboundLevelParticlesPacket packet, FriendlyByteBuf buf) {
        ClientboundLevelParticlesPacket.STREAM_CODEC.encode(MigrateContext.registryBuf(buf), packet);
    }
}
