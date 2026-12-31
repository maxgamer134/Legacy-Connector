package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Up to Minecraft 1.2.5 single player had one world. A mod kept it ({@code ModLoader.getMinecraftInstance().theWorld}) and its in-game tick hook, a key or a GUI changed
 * it; here that object is the client's copy, which the server overwrites. So the client's world, used on the integrated server's thread, is the server's world of
 * that dimension, and what such client code does to the world (blocks, entities, explosions, time, weather, spawn point) and to the entities in it is done there.
 */
public final class OneWorld125 {
    private OneWorld125() {}

    /** How deep the client thread is in a hook of such a mod in single player ({@link SharedStacks125#during}). */
    private static final ThreadLocal<int[]> HOOK = ThreadLocal.withInitial(() -> new int[1]);
    /** Whether an in-game hook ran at all: the mods take their world and player from there, and what they do before that finds none. */
    private static volatile boolean ran;

    static void enter() {
        HOOK.get()[0]++;
        ran = true;
    }

    static void exit() {
        HOOK.get()[0]--;
    }

    private static MinecraftServer server() {
        MinecraftServer server = Mc125Host.hasMods() ? ServerLifecycleHooks.getCurrentServer() : null;
        return server == null || server.isDedicatedServer() ? null : server;
    }

    /** The level a view of the client's {@code level} stands for on this thread: the server's on the integrated server's thread, else {@code level}. */
    public static Level here(Level level) {
        MinecraftServer server = server();
        if (server == null || !server.isSameThread()) return level;
        Level own = server.getLevel(level.dimension());
        return own == null ? level : own;
    }

    /** The server's level when client code of such a mod is running, else null. */
    private static ServerLevel shared(World client) {
        return ran && client.mcc$level() instanceof Level level ? shared(level) : null;
    }

    private static ServerLevel shared(Level level) {
        if (!ran || level == null || !level.isClientSide || HOOK.get()[0] == 0) return null;
        MinecraftServer server = server();
        return server == null || server.isSameThread() ? null : server.getLevel(level.dimension());
    }

    /**
     * The level object of a view of the client's {@code level}, for what is made for or kept with a world: an entity such code makes and the world's info are the
     * server's.
     */
    public static Level object(Level level) {
        Level server = shared(level);
        return server == null ? level : server;
    }

    /** Does {@code change} to the server's world on its thread when client code of such a mod is running; false when it is not and the caller goes on. */
    public static boolean change(World client, Consumer<World> change) {
        ServerLevel level = shared(client);
        if (level == null) return false;
        level.getServer().execute(() -> change.accept(World.mcc$wrap(level)));
        return true;
    }

    /** Does {@code change} to the server's entity of the same number, as {@link #change(World, Consumer)}. */
    public static boolean change(Entity client, Consumer<Entity> change) {
        if (!ran || client.mcc$entity == null) return false;
        ServerLevel level = shared(client.mcc$entity.level());
        if (level == null) return false;
        int id = client.mcc$entity.getId();
        level.getServer().execute(() -> {
            var own = level.getEntity(id);
            if (own != null) change.accept(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(own));
        });
        return true;
    }

    /** Spawns {@code entity} in the server's world, as {@link #change(World, Consumer)}: who shot, threw or owns it is the server's entity there. */
    public static boolean spawn(World client, Entity entity, Consumer<World> spawn) {
        return change(client, w -> {
            if (w.mcc$level() instanceof ServerLevel level) {
                own(entity, Entity.class, level);
                if (entity.mcc$entity instanceof net.minecraft.world.entity.projectile.Projectile shot) {
                    var owner = shot.getOwner();
                    var there = owner == null || !owner.level().isClientSide ? null : level.getEntity(owner.getId());
                    if (there != null) {
                        var arrow = shot instanceof net.minecraft.world.entity.projectile.AbstractArrow a ? a : null;
                        var pickup = arrow == null ? null : arrow.pickup; // a new owner changes who may pick it up
                        org.kylebeep.legacyconnector.core.entity.ProjectileOwner.set(shot, there);
                        if (arrow != null) arrow.pickup = pickup;
                    }
                }
            }
            spawn.accept(w);
        });
    }

    /** Hurts the server's entity, as {@link #change(Entity, Consumer)}: who hits is the server's entity there, so it is the one that is thanked and attacked. */
    public static boolean hurt(Entity client, legacyconnector.v1_7_10.net.minecraft.util.DamageSource source, Consumer<Entity> hurt) {
        return change(client, e -> {
            if (e.mcc$entity.level() instanceof ServerLevel level) own(source, Object.class, level);
            hurt.accept(e);
        });
    }

    /** Puts the server's entities where {@code thing}, below the class {@code end}, holds the client's: a mod's class has fields of its own for its owner. */
    private static void own(Object thing, Class<?> end, ServerLevel level) {
        for (Class<?> c = thing.getClass(); c != null && c != end; c = c.getSuperclass()) {
            for (var field : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !Entity.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    if (!(field.get(thing) instanceof Entity held) || held.mcc$entity == null || !held.mcc$entity.level().isClientSide) continue;
                    var there = level.getEntity(held.mcc$entity.getId());
                    if (there != null && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(there) instanceof Entity own && field.getType().isInstance(own)) field.set(thing, own);
                } catch (RuntimeException | IllegalAccessException e) {
                    // a field that cannot be reached keeps what it holds
                }
            }
        }
    }

    /** Whether {@code level} is the server's and such client code writes to it: its world data belongs to the server's thread. */
    public static boolean late(ServerLevel level, Runnable change) {
        if (!ran || HOOK.get()[0] == 0 || level.getServer() == null || level.getServer().isSameThread()) return false;
        level.getServer().execute(change);
        return true;
    }

    /** {@code setBlock} on the client's world; {@code flags} as they count there (after {@code editingBlocks}). */
    public static void wrote(World client, int x, int y, int z, Block block, int meta, int flags) {
        ServerLevel level = shared(client);
        if (level != null) level.getServer().execute(() -> World.mcc$wrap(level).setBlock(x, y, z, block, meta, flags));
    }

    /** {@code setBlockMetadataWithNotify} on the client's world: only while the server has the block the client had. */
    public static void wroteMeta(World client, int x, int y, int z, int meta, int flags) {
        ServerLevel level = shared(client);
        if (level == null) return;
        Block block = client.getBlock(x, y, z);
        level.getServer().execute(() -> {
            World world = World.mcc$wrap(level);
            if (world.getBlock(x, y, z) == block) world.setBlockMetadataWithNotify(x, y, z, meta, flags);
        });
    }

    /** Whether {@code level} is the world these mods know: the one the owner of this single-player game is in, once their hooks have seen it. */
    static boolean known(Level level) {
        if (!ran || !(level instanceof ServerLevel here)) return false;
        MinecraftServer server = server();
        if (server == null || here.getServer() != server || !server.isSameThread()) return false;
        for (var player : server.getPlayerList().getPlayers()) if (server.isSingleplayerOwner(player.getGameProfile())) return player.serverLevel() == level;
        return false;
    }
}
