package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** An experience orb appears on the client. */
public class SPacketSpawnExperienceOrb implements Packet<INetHandlerPlayClient> {
    private int entityID;
    private double posX;
    private double posY;
    private double posZ;
    private int xpValue;
    private net.minecraft.world.entity.ExperienceOrb mcc$orb;

    public SPacketSpawnExperienceOrb() {
    }

    public SPacketSpawnExperienceOrb(EntityXPOrb orb) {
        this.entityID = orb.getEntityId();
        this.xpValue = EntityXPOrb.mcc$get$xpValue(orb);
        if (orb.mcc$modern() instanceof net.minecraft.world.entity.ExperienceOrb modern) {
            this.mcc$orb = modern;
            this.posX = modern.getX();
            this.posY = modern.getY();
            this.posZ = modern.getZ();
        }
    }

    public int getEntityID() {
        return entityID;
    }

    public double getX() {
        return posX;
    }

    public double getY() {
        return posY;
    }

    public double getZ() {
        return posZ;
    }

    public int getXPValue() {
        return xpValue;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        // read by the modern client from the modern packet
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        // written as the modern packet
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleSpawnExperienceOrb(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        return mcc$orb == null || !(mcc$orb.level() instanceof net.minecraft.server.level.ServerLevel) ? null : new net.minecraft.network.protocol.game.ClientboundAddExperienceOrbPacket(mcc$orb,
                new net.minecraft.server.level.ServerEntity((net.minecraft.server.level.ServerLevel) mcc$orb.level(), mcc$orb, 0, false, packet -> { }));
    }
}
