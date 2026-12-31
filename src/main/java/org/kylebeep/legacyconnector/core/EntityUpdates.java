package org.kylebeep.legacyconnector.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Legacy {@code World.updateEntity} / {@code updateEntityWithOptionalForce}, as 1.7.10 and 1.12.2 ran it:
 * <ul>
 * <li>With {@code force}, a non-player needs the area 32 blocks around it loaded (only its own chunk when that chunk is force-loaded);
 * otherwise nothing happens.</li>
 * <li>The old position and rotation are kept (what renderers interpolate from).</li>
 * <li>Only with {@code force} and only for an entity in its level (the legacy {@code addedToChunk}): one tick ({@code updateRidden} for a
 * passenger, {@code onUpdate} otherwise), then each passenger still riding it gets the same update in turn.</li>
 * </ul>
 * An entity that no level holds (a preview or menu entity that was never spawned) only has its old position kept, as in the legacy game:
 * mods that animate such an entity call its own update method. Only on its level's own thread: elsewhere it does nothing.
 */
public final class EntityUpdates {
    private EntityUpdates() {
    }

    public static void tick(Entity entity, boolean force) {
        tick(entity, force, false);
    }

    /** @param blocked the entity itself does nothing (Forge's {@code updateBlocked}); one that rides is still moved along */
    public static void tick(Entity entity, boolean force, boolean blocked) {
        if (entity == null || entity.isRemoved()) return;
        Level level = entity.level();
        if (level == null || !onOwnThread(level)) return;
        if (force && !(entity instanceof Player) && !areaLoaded(level, entity)) return;
        entity.setOldPosAndRot();
        if (!force || level.getEntity(entity.getId()) != entity) return;
        if (blocked && !entity.isPassenger()) entity.tickCount++;
        else level.guardEntityTick(EntityUpdates::tickOnce, entity);
        for (Entity passenger : java.util.List.copyOf(entity.getPassengers())) {
            if (!passenger.isRemoved() && passenger.getVehicle() == entity) tick(passenger, true);
            else passenger.stopRiding();
        }
    }

    /** One tick of the entity alone (as the level ticks one): its passengers get theirs from {@link #tick}, one by one. */
    private static void tickOnce(Entity entity) {
        entity.tickCount++;
        if (entity.isPassenger()) entity.rideTick();
        else entity.tick();
    }

    private static boolean areaLoaded(Level level, Entity entity) {
        int x = Mth.floor(entity.getX()), z = Mth.floor(entity.getZ());
        int r = level instanceof ServerLevel server && server.getForcedChunks().contains(ChunkPos.asLong(x >> 4, z >> 4)) ? 0 : 32;
        return level.hasChunksAt(x - r, z - r, x + r, z + r);
    }

    /** Whether this is the thread that ticks the level: the server's, or the render thread for a client level. */
    public static boolean onOwnThread(Level level) {
        if (level instanceof ServerLevel server) return server.getServer().isSameThread();
        return level.isClientSide() && net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && Client.onRenderThread();
    }

    /** Client-only calls in their own class: a dedicated server never loads the client classes. */
    private static final class Client {
        static boolean onRenderThread() {
            return net.minecraft.client.Minecraft.getInstance().isSameThread();
        }
    }
}
