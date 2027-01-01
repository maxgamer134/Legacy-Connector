package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/**
 * A leash between two entities (the holder null to detach). In 1.8 the packet also told who rides whom: {@code leash} 0, the holder is the vehicle then (since
 * 1.9 a packet of its own, SPacketSetPassengers).
 */
public class SPacketEntityAttach implements Packet<INetHandlerPlayClient> {
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity entity;
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity vehicle;
    private int entityId;
    private int vehicleEntityId;
    private int leash = 1;

    public SPacketEntityAttach() {
    }

    public SPacketEntityAttach(legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, legacyconnector.v1_12_2.net.minecraft.entity.Entity vehicleIn) {
        this.entity = entityIn;
        this.vehicle = vehicleIn;
        this.entityId = entityIn.getEntityId();
        this.vehicleEntityId = vehicleIn != null ? vehicleIn.getEntityId() : -1;
    }

    /** 1.8: 1 for a leash, 0 for riding. */
    public SPacketEntityAttach(int leashIn, legacyconnector.v1_12_2.net.minecraft.entity.Entity entityIn, legacyconnector.v1_12_2.net.minecraft.entity.Entity vehicleIn) {
        this(entityIn, vehicleIn);
        this.leash = leashIn;
    }

    /** 1.8: 1 for a leash, 0 for riding. */
    public int getLeash() {
        return leash;
    }

    public int getEntityId() {
        return entityId;
    }

    public int getVehicleEntityId() {
        return vehicleEntityId;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readInt();
        vehicleEntityId = buf.readInt();
        if (buf.readableBytes() > 0) leash = buf.readUnsignedByte(); // 1.8's third value, see below
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeInt(entityId);
        buf.writeInt(vehicleEntityId);
        if (leash != 1) buf.writeByte(leash);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleEntityAttach(this);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (entity == null || entity.mcc$modern() == null) return null;
        if (leash != 1) return riding(entity.mcc$modern(), vehicle == null ? null : vehicle.mcc$modern());
        return new net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket(entity.mcc$modern(), vehicle == null ? null : vehicle.mcc$modern());
    }

    /**
     * The modern packet names every passenger of the vehicle: those it has, with or without this one. Getting off without a vehicle is told for the one the
     * entity sits on; when it sits on none any more the server's own tracking has told the clients.
     */
    private static net.minecraft.network.protocol.Packet<?> riding(net.minecraft.world.entity.Entity rider, net.minecraft.world.entity.Entity on) {
        var vehicle = on != null ? on : rider.getVehicle();
        if (vehicle == null) return null;
        var ids = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (var p : vehicle.getPassengers()) if (p != rider) ids.add(p.getId());
        if (on != null) ids.add(rider.getId());
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        buf.writeVarInt(vehicle.getId());
        buf.writeVarIntArray(ids.toIntArray());
        return net.minecraft.network.protocol.game.ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf);
    }
}
