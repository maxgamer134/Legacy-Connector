package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;

/**
 * Forge 1.20.1's spawn message handed to {@code EntityType.Builder.setCustomClientFactory}. NeoForge 1.21.1 spawns entities with the vanilla packet and the
 * entity type's own factory, so the builder call is ignored ({@code ForgeApi1201}). A mod that registers this message on its own channel (Forge's
 * {@code encode}/{@code decode}/{@code handle} as method references) gets a message that carries the same fields; nothing sends it, since spawning is
 * vanilla's, and {@code handle} only marks it handled.
 */
public class PlayMessages$SpawnEntity {
    private final Entity entity;
    private final int typeId;
    private final int entityId;
    private final UUID uuid;
    private final double posX, posY, posZ;
    private final byte pitch, yaw, headYaw;
    private final int velX, velY, velZ;
    private final FriendlyByteBuf additionalData;

    public PlayMessages$SpawnEntity(Entity entity) {
        this.entity = entity;
        this.typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getId(entity.getType());
        this.entityId = entity.getId();
        this.uuid = entity.getUUID();
        this.posX = entity.getX();
        this.posY = entity.getY();
        this.posZ = entity.getZ();
        this.pitch = (byte) net.minecraft.util.Mth.floor(entity.getXRot() * 256.0F / 360.0F);
        this.yaw = (byte) net.minecraft.util.Mth.floor(entity.getYRot() * 256.0F / 360.0F);
        this.headYaw = (byte) (entity.getYHeadRot() * 256.0F / 360.0F);
        this.velX = velocity(entity.getDeltaMovement().x);
        this.velY = velocity(entity.getDeltaMovement().y);
        this.velZ = velocity(entity.getDeltaMovement().z);
        this.additionalData = null;
    }

    private PlayMessages$SpawnEntity(int typeId, int entityId, UUID uuid, double posX, double posY, double posZ, byte pitch, byte yaw, byte headYaw,
            int velX, int velY, int velZ, FriendlyByteBuf additionalData) {
        this.entity = null;
        this.typeId = typeId;
        this.entityId = entityId;
        this.uuid = uuid;
        this.posX = posX;
        this.posY = posY;
        this.posZ = posZ;
        this.pitch = pitch;
        this.yaw = yaw;
        this.headYaw = headYaw;
        this.velX = velX;
        this.velY = velY;
        this.velZ = velZ;
        this.additionalData = additionalData;
    }

    private static int velocity(double v) {
        return (int) (net.minecraft.util.Mth.clamp(v, -3.9, 3.9) * 8000.0);
    }

    /** Forge's wire layout: type, id, UUID, position, angles, velocity. */
    public static void encode(PlayMessages$SpawnEntity msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.typeId);
        buf.writeInt(msg.entityId);
        buf.writeLong(msg.uuid.getMostSignificantBits());
        buf.writeLong(msg.uuid.getLeastSignificantBits());
        buf.writeDouble(msg.posX);
        buf.writeDouble(msg.posY);
        buf.writeDouble(msg.posZ);
        buf.writeByte(msg.pitch);
        buf.writeByte(msg.yaw);
        buf.writeByte(msg.headYaw);
        buf.writeShort(msg.velX);
        buf.writeShort(msg.velY);
        buf.writeShort(msg.velZ);
    }

    public static PlayMessages$SpawnEntity decode(FriendlyByteBuf buf) {
        int typeId = buf.readVarInt();
        int entityId = buf.readInt();
        UUID uuid = new UUID(buf.readLong(), buf.readLong());
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        byte pitch = buf.readByte(), yaw = buf.readByte(), headYaw = buf.readByte();
        int vx = buf.readShort(), vy = buf.readShort(), vz = buf.readShort();
        FriendlyByteBuf rest = new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(buf.readBytes(buf.readableBytes())));
        return new PlayMessages$SpawnEntity(typeId, entityId, uuid, x, y, z, pitch, yaw, headYaw, vx, vy, vz, rest);
    }

    public static void handle(PlayMessages$SpawnEntity msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().setPacketHandled(true);
    }

    public Entity getEntity() {
        return entity;
    }

    public int getTypeId() {
        return typeId;
    }

    public int getEntityId() {
        return entityId;
    }

    public UUID getUuid() {
        return uuid;
    }

    public double getPosX() {
        return posX;
    }

    public double getPosY() {
        return posY;
    }

    public double getPosZ() {
        return posZ;
    }

    public byte getPitch() {
        return pitch;
    }

    public byte getYaw() {
        return yaw;
    }

    public byte getHeadYaw() {
        return headYaw;
    }

    public int getVelX() {
        return velX;
    }

    public int getVelY() {
        return velY;
    }

    public int getVelZ() {
        return velZ;
    }

    public FriendlyByteBuf getAdditionalData() {
        return additionalData;
    }

}
