package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.EntityJoinWorldEvent;
import org.kylebeep.legacyconnector.core.LevelMoves;

/**
 * The entities of a world a mod makes itself. No level of the game holds them, so 1.12.2's own lists, loop and searches run here: an entity is in the
 * world's list and in a list of the chunk the mod's provider gives.
 */
public final class OwnWorldEntities1122 {
    private OwnWorldEntities1122() {}

    private static boolean there(World world, int chunkX, int chunkZ, boolean allowEmpty) {
        return world.mcc$chunkThere(chunkX, chunkZ, allowEmpty);
    }

    private static int cell(double at) {
        return MathHelper.floor(at / 16.0D);
    }

    private static int cellX(Entity entity) {
        return cell(Entity.mcc$get$posX(entity));
    }

    private static int cellY(Entity entity) {
        return cell(Entity.mcc$get$posY(entity));
    }

    private static int cellZ(Entity entity) {
        return cell(Entity.mcc$get$posZ(entity));
    }

    private static int section(int y) {
        return Math.max(0, Math.min(15, y));
    }

    /** {@code spawnEntity}: refused where the provider has no chunk, and by a mod that cancels the event. */
    public static boolean spawn(World world, Entity entity) {
        int x = cellX(entity), z = cellZ(entity);
        boolean player = entity instanceof EntityPlayer, forced = entity.forceSpawn || player;
        if (!forced && !there(world, x, z, false)) return false;
        if (player) World.mcc$get$playerEntities(world).add((EntityPlayer) entity);
        if (MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(entity, world)) && !forced) return false;
        var chunk = world.getChunk(x, z);
        if (chunk == null) return false;
        if (!player) LevelMoves.visit(entity.mcc$modern()); // a mod moved it here out of a level by hand
        chunk.addEntity(entity);
        World.mcc$get$loadedEntityList(world).add(entity);
        world.onEntityAdded(entity);
        return true;
    }

    /** {@code Chunk.addEntity}. */
    public static void enter(Chunk chunk, ClassInheritanceMultiMap<Entity>[] sections, Entity entity) {
        if (cellX(entity) != chunk.x || cellZ(entity) != chunk.z) entity.setDead();
        int y = section(cellY(entity));
        MinecraftForge.EVENT_BUS.post(new EntityEvent.EnteringChunk(entity, chunk.x, chunk.z, Entity.mcc$get$chunkCoordX(entity), Entity.mcc$get$chunkCoordZ(entity)));
        entity.mcc$ownPlace(new int[] {chunk.x, y, chunk.z});
        Entity.mcc$set$addedToChunk(entity, true);
        sections[y].add(entity);
    }

    private static void leave(World world, Entity entity) {
        int x = Entity.mcc$get$chunkCoordX(entity), z = Entity.mcc$get$chunkCoordZ(entity);
        if (Entity.mcc$get$addedToChunk(entity) && there(world, x, z, true)) world.getChunk(x, z).removeEntity(entity);
    }

    private static void gone(World world, Entity entity) {
        world.onEntityRemoved(entity);
        entity.mcc$ownPlace(null);
    }

    /** The part of {@code updateEntities} that is about entities. */
    public static void tick(World world, List<Entity> unloaded) {
        List<Entity> listed = World.mcc$get$loadedEntityList(world);
        listed.removeAll(unloaded);
        for (Entity entity : unloaded) leave(world, entity);
        for (int i = 0; i < unloaded.size(); i++) gone(world, unloaded.get(i));
        unloaded.clear();
        for (int i = 0; i < listed.size(); i++) {
            var entity = listed.get(i);
            var vehicle = entity.getRidingEntity();
            if (vehicle != null) {
                if (!Entity.mcc$get$isDead(vehicle) && vehicle.isPassenger(entity)) continue;
                entity.dismountRidingEntity();
            }
            // the connection of a server's player updates it, as in 1.12.2
            if (!Entity.mcc$get$isDead(entity) && !(entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP)) world.updateEntity(entity);
            if (!Entity.mcc$get$isDead(entity)) continue;
            leave(world, entity);
            if (i < listed.size() && listed.get(i) == entity) listed.remove(i--);
            else listed.remove(entity);
            gone(world, entity);
        }
    }

    /** {@code updateEntityWithOptionalForce}: an entity whose surroundings are not there stands still, unless a mod says otherwise. */
    public static void update(World world, Entity entity, boolean force) {
        if (!(entity instanceof EntityPlayer) && force) {
            int x = MathHelper.floor(Entity.mcc$get$posX(entity)), z = MathHelper.floor(Entity.mcc$get$posZ(entity));
            if (!world.isAreaLoaded(new BlockPos(x - 32, 0, z - 32), new BlockPos(x + 32, 0, z + 32), true) && !ForgeEventFactory.canEntityUpdate(entity)) return;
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
            if (entity.isRiding()) entity.updateRidden();
            else if (!Entity.mcc$get$updateBlocked(entity)) entity.onUpdate();
        }
        if (!Double.isFinite(Entity.mcc$get$posX(entity))) Entity.mcc$set$posX(entity, px);
        if (!Double.isFinite(Entity.mcc$get$posY(entity))) Entity.mcc$set$posY(entity, py);
        if (!Double.isFinite(Entity.mcc$get$posZ(entity))) Entity.mcc$set$posZ(entity, pz);
        if (!Float.isFinite(Entity.mcc$get$rotationPitch(entity))) Entity.mcc$set$rotationPitch(entity, pitch);
        if (!Float.isFinite(Entity.mcc$get$rotationYaw(entity))) Entity.mcc$set$rotationYaw(entity, yaw);
        int x = cellX(entity), z = cellZ(entity);
        boolean added = Entity.mcc$get$addedToChunk(entity);
        // the height is compared as it is: one above or below the chunk's sections is put into its list again each tick, as 1.12.2 did
        if (!added || Entity.mcc$get$chunkCoordX(entity) != x || Entity.mcc$get$chunkCoordY(entity) != cellY(entity) || Entity.mcc$get$chunkCoordZ(entity) != z) {
            leave(world, entity);
            if (there(world, x, z, true)) world.getChunk(x, z).addEntity(entity);
            else Entity.mcc$set$addedToChunk(entity, false);
        }
        if (!force || !Entity.mcc$get$addedToChunk(entity)) return;
        for (Entity rider : entity.getPassengers()) {
            if (!Entity.mcc$get$isDead(rider) && rider.getRidingEntity() == entity) world.updateEntity(rider);
            else rider.dismountRidingEntity();
        }
    }

    /** {@code removeEntity}: it is dead and leaves the lists with the world's next tick, a player at once. */
    public static void remove(World world, Entity entity) {
        if (entity.isBeingRidden()) entity.removePassengers();
        if (entity.isRiding()) entity.dismountRidingEntity();
        entity.setDead();
        if (!(entity instanceof EntityPlayer)) return;
        World.mcc$get$playerEntities(world).remove(entity);
        world.onEntityRemoved(entity);
    }

    /** {@code removeEntityDangerously}: out of the lists at once. */
    public static void removeNow(World world, Entity entity) {
        entity.setDropItemsWhenDead(false);
        entity.setDead();
        if (entity instanceof EntityPlayer) World.mcc$get$playerEntities(world).remove(entity);
        leave(world, entity);
        World.mcc$get$loadedEntityList(world).remove(entity);
        gone(world, entity);
    }

    /** {@code loadEntities}: a chunk's entities, which its lists hold already. */
    public static void load(World world, Iterable<Entity> entities) {
        for (Entity entity : entities) {
            if (MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(entity, world))) continue;
            World.mcc$get$loadedEntityList(world).add(entity);
            world.onEntityAdded(entity);
        }
    }

    public static List<Object> excluding(World world, Entity except, AxisAlignedBB box, com.google.common.base.Predicate<Object> filter) {
        double more = World.MAX_ENTITY_RADIUS;
        List<Object> out = new ArrayList<>();
        for (int x = cell(box.minX - more), x2 = cell(box.maxX + more); x <= x2; x++) {
            for (int z = cell(box.minZ - more), z2 = cell(box.maxZ + more); z <= z2; z++) {
                if (there(world, x, z, true)) world.getChunk(x, z).getEntitiesWithinAABBForEntity(except, box, out, filter);
            }
        }
        return out;
    }

    public static List<Object> ofType(World world, Class<?> type, AxisAlignedBB box, com.google.common.base.Predicate<Object> filter) {
        double more = World.MAX_ENTITY_RADIUS;
        List<Object> out = new ArrayList<>();
        for (int x = cell(box.minX - more), x2 = MathHelper.ceil((box.maxX + more) / 16.0D); x < x2; x++) {
            for (int z = cell(box.minZ - more), z2 = MathHelper.ceil((box.maxZ + more) / 16.0D); z < z2; z++) {
                if (there(world, x, z, true)) world.getChunk(x, z).getEntitiesOfTypeWithinAABB(type, box, out, filter);
            }
        }
        return out;
    }

    /** One chunk's entities that touch the box, with the parts of those that have some ({@code type} null), or those of a class. */
    public static void inChunk(ClassInheritanceMultiMap<Entity>[] sections, Class<?> type, Entity except, AxisAlignedBB box, List<Object> out,
            com.google.common.base.Predicate<Object> filter) {
        double more = World.MAX_ENTITY_RADIUS;
        int to = section(cell(box.maxY + more));
        for (int y = section(cell(box.minY - more)); y <= to; y++) {
            for (Entity entity : sections[y]) {
                if (type != null) {
                    if (type.isInstance(entity) && touches(entity, box) && (filter == null || filter.apply(entity))) out.add(entity);
                    continue;
                }
                if (entity == except || !touches(entity, box)) continue;
                if (filter == null || filter.apply(entity)) out.add(entity);
                Entity[] parts = entity.getParts();
                if (parts != null) for (Entity part : parts) if (part != except && touches(part, box) && (filter == null || filter.apply(part))) out.add(part);
            }
        }
    }

    private static boolean touches(Entity entity, AxisAlignedBB box) {
        return entity.getEntityBoundingBox().intersects(box);
    }
}
