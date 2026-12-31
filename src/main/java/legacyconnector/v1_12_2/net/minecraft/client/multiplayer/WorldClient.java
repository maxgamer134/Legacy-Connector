package legacyconnector.v1_12_2.net.minecraft.client.multiplayer;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** The client's world ({@code Minecraft.world}): a view over the modern client level. */
public class WorldClient extends World {
    /** Phantom: 1.12.2's set of the client world's entities, a copy of {@link #loadedEntityList} (changes to it do not reach the level). */
    @Deprecated
    private java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityList;

    public static java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.Entity> mcc$get$entityList(WorldClient w) {
        return new java.util.LinkedHashSet<>(World.mcc$get$loadedEntityList(w));
    }

    public static void mcc$set$entityList(WorldClient w, java.util.Set<legacyconnector.v1_12_2.net.minecraft.entity.Entity> value) {
    }

    private ChunkProviderClient clientChunkProvider;

    /** The connection the world came over (field_73035_a). Null only for a world that came over none: another mod's copy of a world, or a mod's own world made without a handler. */
    public legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient connection;

    public WorldClient(net.minecraft.world.level.Level level) {
        super(level);
        // set here and not looked up: WorldEvent.Load handlers read it before the game has taken the new level, and it stays after a disconnect
        this.connection = level == null || org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level) ? null
                : legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.mcc$INSTANCE;
    }

    /**
     * A client world a mod builds itself (a schematic preview, a replay): no level behind it (queries see empty space unless the mod's
     * subclass answers them), with the settings' world info and the dimension's provider.
     */
    public WorldClient(legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient netHandler, legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings,
            int dimension, legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty difficulty, legacyconnector.v1_12_2.net.minecraft.profiler.Profiler profilerIn) {
        super(null, new legacyconnector.v1_12_2.net.minecraft.world.storage.WorldInfo(settings, "MpServer"),
                legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.createProviderFor(dimension), profilerIn, true);
        this.connection = netHandler;
        var provider = getProvider();
        if (provider != null) provider.setWorld(this);
        mcc$makeChunkProvider();
        // 1.12.2's client world sets these on its new info; setSpawnPoint here does nothing without a level
        var info = getWorldInfo();
        info.setDifficulty(difficulty);
        info.setSpawn(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 8));
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
        return getChunkProvider();
    }

    // ------------------------------------------------------------------ area R2b: the client world's own methods

    @Override
    public synchronized ChunkProviderClient getChunkProvider() {
        if (mcc$givenProvider() instanceof ChunkProviderClient own) return own; // of a world a mod made itself
        if (clientChunkProvider == null) clientChunkProvider = new ChunkProviderClient(this);
        return clientChunkProvider;
    }

    /** Whether the server sent the chunk. */
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        if (mcc$ownWorld()) return allowEmpty || !getChunk(x, z).isEmpty();
        return allowEmpty || mcc$level().hasChunk(x, z);
    }

    /** Heard when it is the client's own player, who does not get it from the server. 1.12.2 posted no event here and told no listener. */
    @Override
    public void playSound(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, double x, double y, double z,
            legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound, legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume, float pitch) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (player == null || mc == null || mc.player == null || player.mcc$modern() != mc.player) return;
        playSound(x, y, z, sound, category, volume, pitch, false);
    }

    /** Plays a sound at the block's centre on this client only (delayed by distance when asked, as thunder is). */
    public void playSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.SoundEvent sound,
            legacyconnector.v1_12_2.net.minecraft.util.SoundCategory category, float volume, float pitch, boolean distanceDelay) {
        playSound(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, sound, category, volume, pitch, distanceDelay);
    }

    /** Spawns a vanilla particle on this client. */
    public void spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, double x, double y, double z, double xSpeed, double ySpeed,
            double zSpeed, int... parameters) {
        spawnParticle(type, type.getShouldIgnoreRange(), x, y, z, xSpeed, ySpeed, zSpeed, parameters);
    }

    public void spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, boolean ignoreRange, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        if (type == null) return;
        var options = type.mcc$modern(xSpeed, ySpeed, zSpeed, parameters);
        if (options != null) mcc$level().addParticle(options, ignoreRange, x, y, z, xSpeed, ySpeed, zSpeed);
    }

    /** 1.8: gives a thousand random blocks within 16 of the place a chance to show their particles, and barriers theirs to who builds with them. */
    public void doVoidFogParticles(int posX, int posY, int posZ) {
        java.util.Random random = new java.util.Random();
        var modern = net.minecraft.client.Minecraft.getInstance();
        boolean showBarriers = modern.player != null && modern.gameMode != null
                && modern.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.CREATIVE
                && modern.player.getMainHandItem().is(net.minecraft.world.item.Items.BARRIER);
        for (int i = 0; i < 1000; i++) {
            int x = posX + rand.nextInt(16) - rand.nextInt(16);
            int y = posY + rand.nextInt(16) - rand.nextInt(16);
            int z = posZ + rand.nextInt(16) - rand.nextInt(16);
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, y, z);
            var state = getBlockState(pos);
            state.getBlock().randomDisplayTick(state, this, pos, random);
            if (showBarriers && state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.BARRIER) {
                spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BARRIER, x + 0.5F, y + 0.5F, z + 0.5F, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /** Sends a packet to the server over the game's connection. */
    @Override
    public void sendPacketToServer(legacyconnector.v1_12_2.net.minecraft.network.Packet<?> packet) {
        legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient.mcc$INSTANCE.sendPacket(packet);
    }

    /** Adds an entity to this client world under the network id (fake entities of client-side effects). */
    public void addEntityToWorld(int entityId, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.addEntity(this, entityId, entity);
    }

    /** Removes the entity with the network id from this client world; returns it (null when there is none). */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity removeEntityFromWorld(int entityId) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldClient1122.removeEntity(this, entityId);
    }

    /** Sets a block from a server packet (1.12 also dropped the region's pending updates; the modern client level has none to drop). */
    public boolean invalidateRegionAndSetBlock(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return setBlockState(pos, state, 3);
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the client this world belongs to. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_12_2.net.minecraft.client.Minecraft mcc$get$mc(WorldClient w) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }
}
