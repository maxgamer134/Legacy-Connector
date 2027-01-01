package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** Particles the client spawns around a point. */
public class SPacketParticles implements Packet<INetHandlerPlayClient> {
    private legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes particleType;
    private boolean longDistance;
    private float xCoord;
    private float yCoord;
    private float zCoord;
    private float xOffset;
    private float yOffset;
    private float zOffset;
    private float particleSpeed;
    private int particleCount;
    private int[] particleArguments;

    public SPacketParticles() {
    }

    public SPacketParticles(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes particleIn, boolean longDistanceIn, float xIn, float yIn, float zIn,
            float xOffsetIn, float yOffsetIn, float zOffsetIn, float speedIn, int countIn, int... argumentsIn) {
        this.particleType = particleIn;
        this.longDistance = longDistanceIn;
        this.xCoord = xIn;
        this.yCoord = yIn;
        this.zCoord = zIn;
        this.xOffset = xOffsetIn;
        this.yOffset = yOffsetIn;
        this.zOffset = zOffsetIn;
        this.particleSpeed = speedIn;
        this.particleCount = countIn;
        this.particleArguments = argumentsIn;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes getParticleType() {
        return particleType;
    }

    public boolean isLongDistance() {
        return longDistance;
    }

    public double getXCoordinate() {
        return xCoord;
    }

    public double getYCoordinate() {
        return yCoord;
    }

    public double getZCoordinate() {
        return zCoord;
    }

    public float getXOffset() {
        return xOffset;
    }

    public float getYOffset() {
        return yOffset;
    }

    public float getZOffset() {
        return zOffset;
    }

    public float getParticleSpeed() {
        return particleSpeed;
    }

    public int getParticleCount() {
        return particleCount;
    }

    public int[] getParticleArgs() {
        return particleArguments;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        particleType = legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.getParticleFromId(buf.readInt());
        if (particleType == null) particleType = legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BARRIER;
        longDistance = buf.readBoolean();
        xCoord = buf.readFloat();
        yCoord = buf.readFloat();
        zCoord = buf.readFloat();
        xOffset = buf.readFloat();
        yOffset = buf.readFloat();
        zOffset = buf.readFloat();
        particleSpeed = buf.readFloat();
        particleCount = buf.readInt();
        particleArguments = new int[particleType.getArgumentCount()];
        for (int i = 0; i < particleArguments.length; i++) particleArguments[i] = buf.readVarInt();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeInt(particleType.getParticleID());
        buf.writeBoolean(longDistance);
        buf.writeFloat(xCoord);
        buf.writeFloat(yCoord);
        buf.writeFloat(zCoord);
        buf.writeFloat(xOffset);
        buf.writeFloat(yOffset);
        buf.writeFloat(zOffset);
        buf.writeFloat(particleSpeed);
        buf.writeInt(particleCount);
        int count = particleType.getArgumentCount();
        for (int i = 0; i < count; i++) buf.writeVarInt(particleArguments[i]);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleParticles(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        // a count of 0 meant "one particle, the offsets are its speed" (and the colour for coloured kinds)
        var options = particleType == null ? null : particleType.mcc$modern(xOffset, yOffset, zOffset, particleArguments == null ? new int[0] : particleArguments);
        if (options == null) return null;
        return new net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket(options, longDistance, xCoord, yCoord, zCoord, xOffset, yOffset, zOffset,
                particleSpeed, particleCount);
    }
}
