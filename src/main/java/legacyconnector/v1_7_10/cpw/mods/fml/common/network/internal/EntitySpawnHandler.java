package legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal;

import com.google.common.base.Throwables;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.client.FMLClientHandler;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLLog;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntityAdjustMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntityMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntitySpawnMessage;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.EntityRegistration;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.IThrowableEntity;
import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.apache.logging.log4j.Level;

/**
 * The client's side of FML's entity messages. The game's own spawns do not pass here: a mod that carries a spawn message in a packet of its own hands it to
 * this, and the entity takes the place of the one with its number ({@link WorldClient#addEntityToWorld}).
 */
public class EntitySpawnHandler extends SimpleChannelInboundHandler<EntityMessage> {
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, EntityMessage msg) throws Exception {
        if (msg.getClass().equals(EntitySpawnMessage.class)) spawnEntity((EntitySpawnMessage) msg);
        else if (msg.getClass().equals(EntityAdjustMessage.class)) adjustEntity((EntityAdjustMessage) msg);
    }

    private void adjustEntity(EntityAdjustMessage msg) {
        Entity ent = FMLClientHandler.instance().getWorldClient().getEntityByID(msg.entityId);
        if (ent != null) mcc$place(ent, msg.serverX, msg.serverY, msg.serverZ);
        else FMLLog.fine("Attempted to adjust the position of entity %d which is not present on the client", msg.entityId);
    }

    private static void mcc$place(Entity entity, int x, int y, int z) {
        Entity.mcc$set$serverPosX(entity, x);
        Entity.mcc$set$serverPosY(entity, y);
        Entity.mcc$set$serverPosZ(entity, z);
    }

    private void spawnEntity(EntitySpawnMessage msg) {
        ModContainer mc = Loader.instance().getIndexedModList().get(msg.modId);
        EntityRegistration er = EntityRegistry.instance().lookupModSpawn(mc, msg.modEntityTypeId);
        if (er == null) {
            throw new RuntimeException("Could not spawn mod entity ModID: " + msg.modId + " EntityID: " + msg.modEntityTypeId + " at ( " + msg.scaledX + ","
                    + msg.scaledY + "," + msg.scaledZ + ") Please contact mod author or server admin.");
        }
        WorldClient wc = FMLClientHandler.instance().getWorldClient();
        try {
            Entity entity;
            if (er.hasCustomSpawning()) {
                entity = er.doCustomSpawning(msg);
            } else {
                entity = (Entity) er.getEntityClass().getConstructor(World.class).newInstance(wc);
                int offset = msg.entityId - entity.getEntityId();
                entity.setEntityId(msg.entityId);
                entity.setLocationAndAngles(msg.scaledX, msg.scaledY, msg.scaledZ, msg.scaledYaw, msg.scaledPitch);
                if (entity instanceof EntityLiving living) EntityLivingBase.mcc$set$rotationYawHead(living, msg.scaledHeadYaw);
                Entity[] parts = entity.getParts();
                if (parts != null) for (Entity part : parts) part.setEntityId(part.getEntityId() + offset);
            }
            mcc$place(entity, msg.rawX, msg.rawY, msg.rawZ);
            var player = FMLClientHandler.instance().getClientPlayerEntity();
            if (entity instanceof IThrowableEntity throwable) {
                throwable.setThrower(player.getEntityId() == msg.throwerId ? player : wc.getEntityByID(msg.throwerId));
            }
            if (msg.dataWatcherList != null) entity.getDataWatcher().updateWatchedObjectsFromList(msg.dataWatcherList);
            if (msg.throwerId > 0) entity.setVelocity(msg.speedScaledX, msg.speedScaledY, msg.speedScaledZ);
            if (entity instanceof IEntityAdditionalSpawnData more) more.readSpawnData(msg.dataStream);
            wc.addEntityToWorld(msg.entityId, entity);
        } catch (Exception e) {
            FMLLog.log(Level.ERROR, e, "A severe problem occurred during the spawning of an entity at ( " + msg.scaledX + "," + msg.scaledY + "," + msg.scaledZ + ")");
            throw Throwables.propagate(e);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        FMLLog.log(Level.ERROR, cause, "EntitySpawnHandler exception");
        super.exceptionCaught(ctx, cause);
    }
}
