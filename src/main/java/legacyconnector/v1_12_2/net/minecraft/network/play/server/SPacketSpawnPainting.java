package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;

/** A painting appears on the client. */
public class SPacketSpawnPainting implements Packet<INetHandlerPlayClient> {
    private int entityID;
    private UUID uniqueId;
    private BlockPos position;
    private EnumFacing facing;
    private String title;
    private net.minecraft.world.entity.Entity mcc$painting;

    public SPacketSpawnPainting() {
    }

    public SPacketSpawnPainting(EntityPainting painting) {
        this.entityID = painting.getEntityId();
        this.uniqueId = painting.getUniqueID();
        this.position = painting.getHangingPosition();
        this.facing = EntityPainting.mcc$get$facingDirection(painting);
        this.title = EntityPainting.mcc$get$art(painting).title;
        this.mcc$painting = painting.mcc$modern();
    }

    public int getEntityID() {
        return entityID;
    }

    public UUID getUniqueId() {
        return uniqueId;
    }

    public BlockPos getPosition() {
        return position;
    }

    public EnumFacing getFacing() {
        return facing;
    }

    public String getTitle() {
        return title;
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
        handler.handleSpawnPainting(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        var e = mcc$painting;
        if (e == null) return null;
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(e.getId(), e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getXRot(), e.getYRot(),
                e.getType(), e.getDirection().get3DDataValue(), net.minecraft.world.phys.Vec3.ZERO, e.getYHeadRot());
    }
}
