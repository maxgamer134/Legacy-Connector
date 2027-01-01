package legacyconnector.v1_12_2.net.minecraft.network.play.server;

import java.io.IOException;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt;
import legacyconnector.v1_12_2.net.minecraft.network.Packet;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayClient;

/** Lightning, shown to clients wherever they are. */
public class SPacketSpawnGlobalEntity implements Packet<INetHandlerPlayClient> {
    private int entityId;
    private double x;
    private double y;
    private double z;
    private int type;

    public SPacketSpawnGlobalEntity() {
    }

    public SPacketSpawnGlobalEntity(Entity entityIn) {
        this.entityId = entityIn.getEntityId();
        this.x = Entity.mcc$get$posX(entityIn);
        this.y = Entity.mcc$get$posY(entityIn);
        this.z = Entity.mcc$get$posZ(entityIn);
        if (entityIn instanceof EntityLightningBolt) this.type = 1;
    }

    public int getEntityId() {
        return entityId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    /** 1.8: x in 1/32 of a block. */
    public int func_149051_d() {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(x * 32.0D);
    }

    /** 1.8: y in 1/32 of a block. */
    public int func_149050_e() {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(y * 32.0D);
    }

    /** 1.8: z in 1/32 of a block. */
    public int func_149049_f() {
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(z * 32.0D);
    }

    /** 1 for lightning, the only kind there was. */
    public int getType() {
        return type;
    }

    @Override
    public void readPacketData(PacketBuffer buf) throws IOException {
        entityId = buf.readVarInt();
        type = buf.readByte();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
    }

    @Override
    public void writePacketData(PacketBuffer buf) throws IOException {
        buf.writeVarInt(entityId);
        buf.writeByte(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
    }

    @Override
    public net.minecraft.network.protocol.Packet<?> mcc$modern() {
        if (type != 1) return null; // the client made nothing of any other kind
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(entityId, java.util.UUID.randomUUID(), x, y, z, 0.0F, 0.0F,
                net.minecraft.world.entity.EntityType.LIGHTNING_BOLT, 0, net.minecraft.world.phys.Vec3.ZERO, 0.0D);
    }

    @Override
    public void processPacket(INetHandlerPlayClient handler) {
        handler.handleSpawnGlobalEntity(this);
    }
}
