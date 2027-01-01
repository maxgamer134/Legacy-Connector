package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityJoinWorldEvent;

/**
 * The entities of a world a mod makes itself. No entity of the game stands behind them, so 1.7.10's own loop, lists and searches run here: an entity is in
 * the world's list and in a list of the chunk its provider gives.
 */
public final class OwnWorldEntities1710 {
    private OwnWorldEntities1710() {}

    private static boolean there(World world, int chunkX, int chunkZ) {
        var provider = world.getChunkProvider();
        return provider != null && provider.chunkExists(chunkX, chunkZ);
    }

    private static Chunk chunk(World world, int chunkX, int chunkZ) {
        return world.getChunkFromChunkCoords(chunkX, chunkZ);
    }

    private static int cell(double at) {
        return MathHelper.floor_double(at / 16.0D);
    }

    /** {@code spawnEntityInWorld}: refused where the provider has no chunk, and by a mod that cancels the event. */
    public static boolean spawn(World world, Entity entity, boolean event) {
        if (entity == null) return false;
        entity.mcc$toOwnWorld();
        int x = cell(Entity.mcc$get$posX(entity)), z = cell(Entity.mcc$get$posZ(entity));
        boolean player = entity instanceof EntityPlayer, forced = entity.forceSpawn || player;
        if (!forced && !there(world, x, z)) return false;
        if (player) World.mcc$get$playerEntities(world).add(entity);
        if (event && MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(entity, world)) && !forced) return false;
        var chunk = chunk(world, x, z);
        if (chunk == null && !forced) return false;
        if (chunk != null) enter(chunk, entity);
        World.mcc$get$loadedEntityList(world).add(entity);
        world.onEntityAdded(entity);
        return true;
    }

    private static void enter(Chunk chunk, Entity entity) {
        int[] from = entity.mcc$ownPlace();
        MinecraftForge.EVENT_BUS.post(new EntityEvent.EnteringChunk(entity, chunk.xPosition, chunk.zPosition, from == null ? 0 : from[0], from == null ? 0 : from[2]));
        entity.mcc$ownPlace(chunk.xPosition, MathHelper.clamp_int(cell(Entity.mcc$get$posY(entity)), 0, 15), chunk.zPosition);
        Entity.mcc$set$addedToChunk(entity, true);
        chunk.addEntity(entity);
    }

    private static void leave(World world, Entity entity) {
        int[] place = entity.mcc$ownPlace();
        if (place != null && Entity.mcc$get$addedToChunk(entity) && there(world, place[0], place[2])) chunk(world, place[0], place[2]).removeEntity(entity);
    }

    /** The part of {@code updateEntities} that is about entities. */
    public static void tick(World world) {
        List<Object> listed = list(world);
        for (int i = 0; i < listed.size(); i++) {
            var entity = (Entity) listed.get(i);
            if (!Entity.mcc$get$isDead(entity)) world.updateEntity(entity);
            if (!Entity.mcc$get$isDead(entity)) continue;
            leave(world, entity);
            if (i < listed.size() && listed.get(i) == entity) listed.remove(i--);
            else listed.remove(entity);
            world.onEntityRemoved(entity);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(World world) {
        return World.mcc$get$loadedEntityList(world);
    }

    /** {@code updateEntityWithOptionalForce}: an entity whose surroundings are not there stands still, unless a mod says otherwise. */
    public static void update(World world, Entity entity, boolean force) {
        int x = MathHelper.floor_double(Entity.mcc$get$posX(entity)), z = MathHelper.floor_double(Entity.mcc$get$posZ(entity));
        if (force && !world.checkChunksExist(x - 32, 0, z - 32, x + 32, 0, z + 32)) {
            var event = new EntityEvent.CanUpdate(entity);
            MinecraftForge.EVENT_BUS.post(event);
            if (!event.canUpdate) return;
        }
        double px = Entity.mcc$get$posX(entity), py = Entity.mcc$get$posY(entity), pz = Entity.mcc$get$posZ(entity);
        float yaw = Entity.mcc$get$rotationYaw(entity), pitch = Entity.mcc$get$rotationPitch(entity);
        Entity.mcc$set$lastTickPosX(entity, px);
        Entity.mcc$set$lastTickPosY(entity, py);
        Entity.mcc$set$lastTickPosZ(entity, pz);
        Entity.mcc$set$prevRotationYaw(entity, yaw);
        Entity.mcc$set$prevRotationPitch(entity, pitch);
        if (force && Entity.mcc$get$addedToChunk(entity)) {
            Entity.mcc$set$ticksExisted(entity, Entity.mcc$get$ticksExisted(entity) + 1);
            entity.onUpdate();
        }
        if (!Double.isFinite(Entity.mcc$get$posX(entity))) Entity.mcc$set$posX(entity, px);
        if (!Double.isFinite(Entity.mcc$get$posY(entity))) Entity.mcc$set$posY(entity, py);
        if (!Double.isFinite(Entity.mcc$get$posZ(entity))) Entity.mcc$set$posZ(entity, pz);
        if (!Float.isFinite(Entity.mcc$get$rotationPitch(entity))) Entity.mcc$set$rotationPitch(entity, pitch);
        if (!Float.isFinite(Entity.mcc$get$rotationYaw(entity))) Entity.mcc$set$rotationYaw(entity, yaw);
        int cx = cell(Entity.mcc$get$posX(entity)), cy = MathHelper.clamp_int(cell(Entity.mcc$get$posY(entity)), 0, 15), cz = cell(Entity.mcc$get$posZ(entity));
        int[] place = entity.mcc$ownPlace();
        if (Entity.mcc$get$addedToChunk(entity) && place != null && place[0] == cx && place[1] == cy && place[2] == cz) return;
        leave(world, entity);
        if (there(world, cx, cz)) enter(chunk(world, cx, cz), entity);
        else Entity.mcc$set$addedToChunk(entity, false);
    }

    /** {@code removePlayerEntityDangerously}: out of the lists at once. */
    public static void removeNow(World world, Entity entity) {
        if (!(entity.mcc$entity instanceof net.minecraft.world.entity.player.Player)) entity.setDead();
        if (entity instanceof EntityPlayer) World.mcc$get$playerEntities(world).remove(entity);
        leave(world, entity);
        list(world).remove(entity);
        world.onEntityRemoved(entity);
    }

    /** {@code removeEntity} of a player: out of the players at once, out of the entities with the next update. */
    public static void playerLeft(World world, Entity entity) {
        if (!(entity instanceof EntityPlayer)) return;
        World.mcc$get$playerEntities(world).remove(entity);
        world.onEntityRemoved(entity);
    }

    /** {@code unloadEntities}: they leave without dying. */
    public static void unload(World world, List<?> entities) {
        for (Object o : new ArrayList<>(entities)) {
            if (!(o instanceof Entity entity) || !list(world).remove(entity)) continue;
            leave(world, entity);
            world.onEntityRemoved(entity);
        }
    }

    /** {@code addLoadedEntities}: a chunk's entities, which its lists hold already. */
    public static void load(World world, List<?> entities) {
        for (Object o : new ArrayList<>(entities)) {
            if (!(o instanceof Entity entity) || MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(entity, world))) continue;
            list(world).add(entity);
            world.onEntityAdded(entity);
        }
    }

    private interface Search {
        void in(Chunk chunk);
    }

    private static void search(World world, AxisAlignedBB box, Search search) {
        double more = World.MAX_ENTITY_RADIUS;
        int x2 = cell(box.maxX + more), z2 = cell(box.maxZ + more);
        for (int x = cell(box.minX - more); x <= x2; x++) {
            for (int z = cell(box.minZ - more); z <= z2; z++) if (there(world, x, z)) search.in(chunk(world, x, z));
        }
    }

    public static List<Object> excluding(World world, Entity except, AxisAlignedBB box, IEntitySelector selector) {
        List<Object> out = new ArrayList<>();
        search(world, box, chunk -> chunk.getEntitiesWithinAABBForEntity(except, box, out, selector));
        return out;
    }

    public static List<Object> ofType(World world, Class<?> type, AxisAlignedBB box, IEntitySelector selector) {
        List<Object> out = new ArrayList<>();
        search(world, box, chunk -> chunk.getEntitiesOfTypeWithinAAAB(type, box, out, selector));
        return out;
    }

    /** One chunk's entities that touch the box, with the parts of those that have some ({@code type} null), or those of a class. */
    public static void inChunk(List<Object>[] sections, Class<?> type, Entity except, AxisAlignedBB box, List<Object> out, IEntitySelector selector) {
        double more = World.MAX_ENTITY_RADIUS;
        int to = MathHelper.clamp_int(cell(box.maxY + more), 0, sections.length - 1);
        for (int section = MathHelper.clamp_int(cell(box.minY - more), 0, sections.length - 1); section <= to; section++) {
            for (Object o : sections[section].toArray()) {
                var entity = (Entity) o;
                if (type != null && !type.isInstance(entity) || !takes(entity, except, box, selector)) continue;
                out.add(entity);
                Entity[] parts = type == null ? entity.getParts() : null;
                if (parts != null) for (Entity part : parts) if (takes(part, except, box, selector)) out.add(part);
            }
        }
    }

    private static boolean takes(Entity entity, Entity except, AxisAlignedBB box, IEntitySelector selector) {
        return entity != except && Entity.mcc$get$boundingBox(entity).intersectsWith(box) && (selector == null || selector.isEntityApplicable(entity));
    }
}
