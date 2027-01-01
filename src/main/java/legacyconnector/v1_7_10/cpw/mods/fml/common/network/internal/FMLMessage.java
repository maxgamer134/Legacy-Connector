package legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal;

import com.google.common.base.Throwables;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLLog;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.ByteBufUtils;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.EntityRegistration;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import legacyconnector.v1_7_10.net.minecraft.entity.DataWatcher;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import org.apache.logging.log4j.Level;

/** The messages of FML's own channel, with FML 7.10's bytes. The game spawns and moves entities itself; mods build these to send a spawn of their own. */
public abstract class FMLMessage {
    abstract void toBytes(ByteBuf buf);

    abstract void fromBytes(ByteBuf buf);

    /** The other side is done with the handshake. */
    public static class CompleteHandshake extends FMLMessage {
        Side target;

        public CompleteHandshake() {
        }

        public CompleteHandshake(Side target) {
            this.target = target;
        }

        @Override
        void fromBytes(ByteBuf buf) {
            this.target = Side.values()[buf.readByte()];
        }

        @Override
        void toBytes(ByteBuf buf) {
            buf.writeByte(target.ordinal());
        }
    }

    /** Opens a mod's GUI on the client. */
    public static class OpenGui extends FMLMessage {
        int windowId;
        String modId;
        int modGuiId;
        int x;
        int y;
        int z;

        public OpenGui() {
        }

        OpenGui(int windowId, String modId, int modGuiId, int x, int y, int z) {
            this.windowId = windowId;
            this.modId = modId;
            this.modGuiId = modGuiId;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        void toBytes(ByteBuf buf) {
            buf.writeInt(windowId);
            ByteBufUtils.writeUTF8String(buf, modId);
            buf.writeInt(modGuiId);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
        }

        @Override
        void fromBytes(ByteBuf buf) {
            windowId = buf.readInt();
            modId = ByteBufUtils.readUTF8String(buf);
            modGuiId = buf.readInt();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
        }
    }

    /** A message about one entity, by its number. */
    public abstract static class EntityMessage extends FMLMessage {
        Entity entity;
        int entityId;

        public EntityMessage() {
        }

        EntityMessage(Entity entity) {
            this.entity = entity;
        }

        @Override
        void toBytes(ByteBuf buf) {
            buf.writeInt(entity.getEntityId());
        }

        @Override
        void fromBytes(ByteBuf buf) {
            entityId = buf.readInt();
        }
    }

    /** Spawns a mod's entity: what it is, where, which way it looks, its watched data, who threw it, and what the mod adds. */
    public static class EntitySpawnMessage extends EntityMessage {
        String modId;
        int modEntityTypeId;
        int rawX;
        int rawY;
        int rawZ;
        double scaledX;
        double scaledY;
        double scaledZ;
        float scaledYaw;
        float scaledPitch;
        float scaledHeadYaw;
        int throwerId;
        double speedScaledX;
        double speedScaledY;
        double speedScaledZ;
        List<DataWatcher.WatchableObject> dataWatcherList;
        ByteBuf dataStream;

        public EntitySpawnMessage() {
        }

        public EntitySpawnMessage(EntityRegistration er, Entity entity, ModContainer modContainer) {
            super(entity);
            modId = modContainer.getModId();
            modEntityTypeId = er.getModEntityId();
        }

        private static double speed(double v) {
            return v < -3.9D ? -3.9D : v > 3.9D ? 3.9D : v;
        }

        @Override
        void toBytes(ByteBuf buf) {
            super.toBytes(buf);
            ByteBufUtils.writeUTF8String(buf, modId);
            buf.writeInt(modEntityTypeId);
            buf.writeInt(MathHelper.floor_double(Entity.mcc$get$posX(entity) * 32D));
            buf.writeInt(MathHelper.floor_double(Entity.mcc$get$posY(entity) * 32D));
            buf.writeInt(MathHelper.floor_double(Entity.mcc$get$posZ(entity) * 32D));
            buf.writeByte((byte) (Entity.mcc$get$rotationYaw(entity) * 256.0F / 360.0F));
            buf.writeByte((byte) (Entity.mcc$get$rotationPitch(entity) * 256.0F / 360.0F));
            buf.writeByte(entity instanceof EntityLivingBase living ? (byte) (EntityLivingBase.mcc$get$rotationYawHead(living) * 256.0F / 360.0F) : 0);
            ByteBuf watched = Unpooled.buffer();
            try {
                entity.getDataWatcher().func_151509_a(new PacketBuffer(watched));
            } catch (IOException e) {
                FMLLog.log(Level.FATAL, e, "Encountered fatal exception trying to send entity spawn data watchers");
                throw Throwables.propagate(e);
            }
            buf.writeBytes(watched);
            if (entity instanceof IThrowableEntity throwable) {
                Entity owner = throwable.getThrower();
                buf.writeInt(owner == null ? entity.getEntityId() : owner.getEntityId());
                buf.writeInt((int) (speed(Entity.mcc$get$motionX(entity)) * 8000D));
                buf.writeInt((int) (speed(Entity.mcc$get$motionY(entity)) * 8000D));
                buf.writeInt((int) (speed(Entity.mcc$get$motionZ(entity)) * 8000D));
            } else {
                buf.writeInt(0);
            }
            if (entity instanceof IEntityAdditionalSpawnData more) {
                ByteBuf added = Unpooled.buffer();
                more.writeSpawnData(added);
                buf.writeBytes(added);
            }
        }

        @Override
        void fromBytes(ByteBuf dat) {
            super.fromBytes(dat);
            modId = ByteBufUtils.readUTF8String(dat);
            modEntityTypeId = dat.readInt();
            rawX = dat.readInt();
            rawY = dat.readInt();
            rawZ = dat.readInt();
            scaledX = rawX / 32D;
            scaledY = rawY / 32D;
            scaledZ = rawZ / 32D;
            scaledYaw = dat.readByte() * 360F / 256F;
            scaledPitch = dat.readByte() * 360F / 256F;
            scaledHeadYaw = dat.readByte() * 360F / 256F;
            try {
                dataWatcherList = DataWatcher.readWatchedListFromPacketBuffer(new PacketBuffer(dat));
            } catch (IOException e) {
                FMLLog.log(Level.FATAL, e, "There was a critical error decoding the datawatcher stream for a mod entity.");
                throw Throwables.propagate(e);
            }
            throwerId = dat.readInt();
            if (throwerId != 0) {
                speedScaledX = dat.readInt() / 8000D;
                speedScaledY = dat.readInt() / 8000D;
                speedScaledZ = dat.readInt() / 8000D;
            }
            this.dataStream = dat;
        }
    }

    /** The place the server counts an entity's moves from. */
    public static class EntityAdjustMessage extends EntityMessage {
        int serverX;
        int serverY;
        int serverZ;

        public EntityAdjustMessage() {
        }

        public EntityAdjustMessage(Entity entity, int serverX, int serverY, int serverZ) {
            super(entity);
            this.serverX = serverX;
            this.serverY = serverY;
            this.serverZ = serverZ;
        }

        @Override
        void toBytes(ByteBuf buf) {
            super.toBytes(buf);
            buf.writeInt(serverX);
            buf.writeInt(serverY);
            buf.writeInt(serverZ);
        }

        @Override
        void fromBytes(ByteBuf buf) {
            super.fromBytes(buf);
            serverX = buf.readInt();
            serverY = buf.readInt();
            serverZ = buf.readInt();
        }
    }
}
