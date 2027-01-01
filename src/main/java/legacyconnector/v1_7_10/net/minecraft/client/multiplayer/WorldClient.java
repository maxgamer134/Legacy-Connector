package legacyconnector.v1_7_10.net.minecraft.client.multiplayer;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;

/** Client world view; {@code World.mcc$wrap} returns this for client levels. */
public class WorldClient extends World {
    /** The view of the client level's chunks (mods read the field by reflection or an access transformer). */
    private ChunkProviderClient clientChunkProvider = new ChunkProviderClient(this);

    public WorldClient(LevelAccessor level) {
        super(level);
    }

    /** A client world a mod builds itself (FunkyLocomotion's and RFTools' fake worlds for block rendering): no level behind it, every query sees empty space. */
    public WorldClient(legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient handler,
            legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings, int dimension,
            legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty difficulty, legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
        super((LevelAccessor) null);
        finishSetup();
    }

    private ChunkProviderClient mcc$clientProvider;

    /** The client's own chunks, as 1.7.10's client world answered; the server's provider knows none of them. */
    @Override
    public synchronized legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider getChunkProvider() {
        if (mcc$clientProvider == null) mcc$clientProvider = new ChunkProviderClient(this);
        return mcc$clientProvider;
    }

    /**
     * The modern sky colour where the dimension's provider keeps the default (1.7.10's client asked the provider first:
     * Galacticraft's planets colour their own sky; this override had skipped them and Mars had the overworld's blue).
     */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getSkyColorBody(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, float partial) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(0.5D, 0.7D, 1.0D);
        var color = level.getSkyColor(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), partial);
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(color.x, color.y, color.z);
    }

    /** How bright the stars are where the provider keeps the default: full at night, none by day. */
    @Override
    public float getStarBrightnessBody(float partialTicks) {
        float angle = getCelestialAngle(partialTicks);
        float brightness = 1.0F - (net.minecraft.util.Mth.cos(angle * (float) Math.PI * 2.0F) * 2.0F + 0.25F);
        brightness = Math.max(0.0F, Math.min(1.0F, brightness));
        return brightness * brightness * 0.5F;
    }

    private net.minecraft.client.multiplayer.ClientLevel mcc$client() {
        return mcc$fullLevel() instanceof net.minecraft.client.multiplayer.ClientLevel c ? c : null;
    }

    /** Phantom: 1.7.10's private {@code entityList}, every entity of the client world (health-bar mods walk it by reflection); see {@link #mcc$get$entityList}. */
    @Deprecated
    private java.util.Set entityList;

    /** The client world's entities as a set, the same as {@code loadedEntityList} of this tick. */
    public static java.util.Set mcc$get$entityList(WorldClient world) {
        return new java.util.LinkedHashSet<Object>(mcc$get$loadedEntityList(world));
    }

    /** Puts an entity into the client world under the given network id (client-only entities, entities a mod spawns itself). */
    public void addEntityToWorld(int id, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        var level = mcc$client();
        if (level == null || entity == null || entity.mcc$entity() == null) return;
        var modern = entity.mcc$entity();
        var old = level.getEntity(id);
        if (old != null && old != modern) level.removeEntity(id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        entity.setEntityId(id); // the mod's override, as the old game called it
        modern.setId(id);
        level.addEntity(modern);
    }

    /** Takes the entity with the network id out of the client world; returns it (null when there was none). */
    public legacyconnector.v1_7_10.net.minecraft.entity.Entity removeEntityFromWorld(int id) {
        var level = mcc$client();
        if (level == null) return null;
        var modern = level.getEntity(id);
        if (modern == null) return null;
        var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modern);
        level.removeEntity(id, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        return legacy;
    }

    /** The random ambient effects around a point (void fog, blocks' display ticks), as the client runs them each tick. */
    public void doVoidFogParticles(int x, int y, int z) {
        var level = mcc$client();
        if (level != null) level.animateTick(x, y, z);
    }

    /** Closes the connection to the server (leaving the world follows with {@code Minecraft.loadWorld(null)}). */
    public void sendQuittingDisconnectingPacket() {
        var level = mcc$client();
        if (level != null) level.disconnect();
    }

    /** Sets how hard it rains on the client (0 clear, 1 full). */
    public void setRainStrength(float strength) {
        var level = mcc$fullLevel();
        if (level != null) level.setRainLevel(strength);
    }

    /**
     * 1.2.5 {@code WorldClient.removeEntities}: took the entities waiting to be unloaded and the dead ones out of the world and ended rides on them. The modern
     * level drops a removed entity from its lists, its section and its listeners at once, so only a ride on one that is gone is left to end.
     */
    public void mcc125$removeEntities() {
        var level = mcc$client();
        if (level == null) return;
        var riders = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (var e : level.entitiesForRendering()) if (e.getVehicle() != null && e.getVehicle().isRemoved()) riders.add(e);
        for (var e : riders) e.stopRiding();
    }

    /** Phantom: the connection to the server. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient sendQueue;

    public static legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient mcc$get$sendQueue(WorldClient e) {
        return legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE;
    }

    /** The chunks {@link #func_147456_g} has been to since it last had been to all of them. */
    private final java.util.Set previousActiveChunkSet = new java.util.HashSet();

    /**
     * 1.7.10's walk over the chunks near the player, at most ten a tick: each is handed to {@link #func_147467_a}, which a mod's client world may
     * override. The game's own light and cave sounds do not need it.
     */
    @Override
    protected void func_147456_g() {
        super.func_147456_g();
        java.util.Set active = World.mcc$get$activeChunkSet(this);
        previousActiveChunkSet.retainAll(active);
        if (previousActiveChunkSet.size() == active.size()) previousActiveChunkSet.clear();
        int done = 0;
        for (Object o : active) {
            var at = (legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair) o;
            if (previousActiveChunkSet.contains(at)) continue;
            func_147467_a(at.chunkXPos * 16, at.chunkZPos * 16, getChunkFromChunkCoords(at.chunkXPos, at.chunkZPos));
            previousActiveChunkSet.add(at);
            if (++done >= 10) return;
        }
    }

    /** Entities 1.7.10 could not spawn yet because their chunk had not arrived; the modern level takes them at once, so none wait here. */
    private java.util.Set entitySpawnQueue = new java.util.HashSet();

    /** Takes over a block the server sent: with neighbour updates and a redraw (flag 3). */
    public boolean func_147492_c(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta) {
        return super.setBlock(x, y, z, block, meta, 3);
    }
}
