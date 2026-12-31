package org.kylebeep.legacyconnector;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A server level that is nothing but the blocks put into it; made without its constructor. */
public final class BlocksLevel extends ServerLevel implements org.kylebeep.legacyconnector.core.perf.LegacySlot,
        org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListeners1132.OfLevel {
    /** The mixin that gives levels and entities their view slot is not applied in a unit test. */
    private Object view;
    private Map<BlockPos, BlockState> blocks;
    /** The entities the level holds: what a search finds. */
    public java.util.List<net.minecraft.world.entity.Entity> entities;
    private net.minecraft.server.ServerScoreboard teams;
    /** What was put into the world, in order: the same list. */
    public java.util.List<net.minecraft.world.entity.Entity> added;
    /** The positions the level's chunk cache was told to send to clients again. */
    public java.util.List<BlockPos> told;
    /** The holder the chunk cache answers for every chunk; null: none. */
    public net.minecraft.server.level.ChunkHolder holder;
    /** The level's 1.13.2 world listeners. */
    private java.util.List<org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListener1132> listeners;

    private BlocksLevel() {
        super(null, null, null, null, null, null, null, false, 0, null, false, null);
    }

    public static BlocksLevel of(Map<BlockPos, BlockState> blocks) throws ReflectiveOperationException {
        var level = Allocated.of(BlocksLevel.class);
        level.blocks = new HashMap<>(blocks);
        level.entities = new java.util.ArrayList<>();
        level.tiles = new HashMap<>(); // no constructor ran
        level.teams = new net.minecraft.server.ServerScoreboard(null);
        Allocated.set(level, net.minecraft.world.level.Level.class, "random", net.minecraft.util.RandomSource.create(0));
        Allocated.set(level, net.minecraft.world.level.Level.class, "worldBorder", new net.minecraft.world.level.border.WorldBorder());
        Allocated.set(level, net.minecraft.world.level.Level.class, "threadSafeRandom", net.minecraft.util.RandomSource.createThreadSafe());
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimensionTypeRegistration", net.minecraft.core.Holder.direct(
                new net.minecraft.world.level.dimension.DimensionType(java.util.OptionalLong.empty(), true, false, false, true, 1.0, true, false, -64, 384, 384,
                        net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD, net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0.0F,
                        new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, true, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        Allocated.set(level, net.minecraft.world.level.Level.class, "profiler",
                (java.util.function.Supplier<net.minecraft.util.profiling.ProfilerFiller>) () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        level.added = level.entities;
        level.told = new java.util.ArrayList<>();
        level.listeners = new java.util.ArrayList<>();
        Allocated.set(level, ServerLevel.class, "pathTypesByPosCache", new net.minecraft.world.level.pathfinder.PathTypeCache());
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.OVERWORLD);
        return level;
    }

    /** Puts a block into the level, without telling anything about it. */
    public void put(BlockPos pos, BlockState state) {
        blocks.put(pos.immutable(), state);
    }

    private boolean writable;

    /** Also takes the blocks that code puts into it, telling nothing about them. */
    public BlocksLevel writable() {
        writable = true;
        return this;
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
        if (writes) return writeAsAChunk(pos, state);
        if (!writable) return super.setBlock(pos, state, flags, limit);
        boolean changed = getBlockState(pos) != state;
        put(pos, state);
        return changed;
    }

    @Override
    public boolean isLoaded(BlockPos pos) {
        return true;
    }

    /** Time stands still. */
    @Override
    public long getGameTime() {
        return 0L;
    }

    private net.minecraft.server.MinecraftServer server;
    private net.minecraft.server.level.ServerChunkCache chunks;

    /** Also has a server, whose thread the test's is, and chunks that are all there. */
    public BlocksLevel withServer() throws ReflectiveOperationException {
        server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", Thread.currentThread());
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "potionBrewing", net.minecraft.world.item.alchemy.PotionBrewing.EMPTY);
        Allocated.set(server, net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", new java.util.concurrent.ConcurrentLinkedQueue<Runnable>());
        Allocated.set(this, ServerLevel.class, "server", server);
        var source = Allocated.of(Chunks.class);
        source.chunk = Allocated.of(OfBlocks.class);
        source.chunk.in = this;
        Allocated.set(source, net.minecraft.server.level.ServerChunkCache.class, "level", this);
        chunks = source;
        return this;
    }

    /** Also has a server (see {@link #withServer}) whose data packs hold one loot table: {@code block} drops one {@code drop}. */
    public BlocksLevel withDrops(net.minecraft.world.level.block.Block block, net.minecraft.world.item.Item drop) throws ReflectiveOperationException {
        withServer();
        var tables = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.LOOT_TABLE, com.mojang.serialization.Lifecycle.stable());
        tables.register(block.getLootTable(), net.minecraft.world.level.storage.loot.LootTable.lootTable().withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(drop))).build(), net.minecraft.core.RegistrationInfo.BUILT_IN);
        var data = Allocated.of(net.minecraft.server.ReloadableServerResources.class);
        Allocated.set(data, net.minecraft.server.ReloadableServerResources.class, "fullRegistryHolder", new net.minecraft.server.ReloadableServerRegistries.Holder(
                new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(tables.freeze())).freeze()));
        var packs = Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources")
                .getDeclaredConstructor(net.minecraft.server.packs.resources.CloseableResourceManager.class, net.minecraft.server.ReloadableServerResources.class);
        packs.setAccessible(true);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "resources", packs.newInstance(null, data));
        var modifiers = Class.forName("net.neoforged.neoforge.common.NeoForgeEventHandler").getDeclaredField("INSTANCE");
        modifiers.setAccessible(true);
        if (modifiers.get(null) == null) modifiers.set(null, new net.neoforged.neoforge.common.loot.LootModifierManager());
        return this;
    }

    private static final class Chunks extends net.minecraft.server.level.ServerChunkCache {
        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public boolean hasChunk(int x, int z) {
            return true;
        }

        private OfBlocks chunk;

        @Override
        public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long pos) {
            return chunk.in.holder;
        }

        @Override
        public void blockChanged(BlockPos pos) {
            chunk.in.told.add(pos.immutable());
        }

        @Override
        public net.minecraft.world.level.chunk.LevelChunk getChunkNow(int x, int z) {
            return chunk;
        }

        @Override
        public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean load) {
            return chunk;
        }
    }

    /** Every chunk of the level: it reads the level's blocks. */
    private static final class OfBlocks extends net.minecraft.world.level.chunk.LevelChunk {
        private BlocksLevel in;

        private OfBlocks() {
            super(null, null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return in.getBlockState(pos);
        }

        @Override
        public net.minecraft.world.level.Level getLevel() {
            return in;
        }

        @Override
        public long getInhabitedTime() {
            return 0L;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos, EntityCreationType type) {
            return in.writes ? null : super.getBlockEntity(pos, type);
        }
    }

    @Override
    public net.minecraft.server.MinecraftServer getServer() {
        return server;
    }

    @Override
    public net.minecraft.server.level.ServerChunkCache getChunkSource() {
        return chunks != null ? chunks : super.getChunkSource(); // a test may set its own
    }

    /** The list of portals and the builder of new ones, for tests that need them. */
    public net.minecraft.world.entity.ai.village.poi.PoiManager places;
    public net.minecraft.world.level.portal.PortalForcer builder;

    @Override
    public net.minecraft.world.entity.ai.village.poi.PoiManager getPoiManager() {
        return places;
    }

    @Override
    public net.minecraft.world.level.portal.PortalForcer getPortalForcer() {
        return builder;
    }

    private net.minecraft.core.RegistryAccess registries;

    /** Also knows the game's kinds of damage. */
    public BlocksLevel withDamage() throws ReflectiveOperationException {
        var kinds = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.DAMAGE_TYPE, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).listElements()
                .forEach(t -> kinds.register(t.key(), t.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        Allocated.set(this, net.minecraft.world.level.Level.class, "damageSources", new net.minecraft.world.damagesource.DamageSources(
                new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(java.util.List.of(kinds.freeze()))));
        return this;
    }

    /** Also answers the time, the seed, the enabled features and the wolves' variants, which some of the game's mobs ask for when they are made. */
    public BlocksLevel withWorldData() throws ReflectiveOperationException {
        var data = (net.minecraft.world.level.storage.WritableLevelData) java.lang.reflect.Proxy.newProxyInstance(BlocksLevel.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.storage.ServerLevelData.class}, (p, m, a) -> m.getReturnType() == long.class ? (Object) 0L
                        : m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == float.class ? (Object) 0.0F : m.getReturnType() == boolean.class ? (Object) false
                        : m.getReturnType() == net.minecraft.world.level.GameRules.class ? new net.minecraft.world.level.GameRules()
                        : m.getReturnType() == net.minecraft.world.Difficulty.class ? net.minecraft.world.Difficulty.NORMAL : null);
        Allocated.set(this, net.minecraft.world.level.Level.class, "levelData", data);
        var wolves = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.WOLF_VARIANT, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(wolves, net.minecraft.world.entity.animal.WolfVariants.DEFAULT, new net.minecraft.world.entity.animal.WolfVariant(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("a"), net.minecraft.resources.ResourceLocation.withDefaultNamespace("b"),
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("c"), net.minecraft.core.HolderSet.empty()));
        var all = new java.util.ArrayList<net.minecraft.core.Registry<?>>();
        net.minecraft.core.registries.BuiltInRegistries.REGISTRY.forEach(all::add);
        all.add(wolves.freeze());
        registries = new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(all); // not frozen: that would close the game's registries for later tests
        return this;
    }

    @Override
    public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() {
        return net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS;
    }

    /** Nobody hears it: there is no server to send it. */
    @Override
    public void playSeededSound(net.minecraft.world.entity.player.Player except, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch, long seed) {}

    @Override
    public void playSeededSound(net.minecraft.world.entity.player.Player except, net.minecraft.world.entity.Entity at, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch, long seed) {}

    /** The players of the level; null: none. */
    public java.util.List<net.minecraft.server.level.ServerPlayer> here;

    @Override
    public java.util.List<net.minecraft.server.level.ServerPlayer> players() {
        return here == null ? java.util.List.of() : here;
    }

    @Override
    public long getSeed() {
        return 0;
    }

    @Override
    public java.util.List<org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListener1132> legacyconnector$listeners() {
        return listeners;
    }

    @Override
    public Object legacyconnector$slot1710() {
        return view;
    }

    @Override
    public void legacyconnector$setSlot1710(Object value) {
        view = value;
    }

    /** The block entities of the blocks in the level, made when they are asked for; null for the ones of its chunks. */
    public Map<BlockPos, net.minecraft.world.level.block.entity.BlockEntity> madeTiles;

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public boolean addFreshEntity(net.minecraft.world.entity.Entity entity) {
        return added.add(entity);
    }

    @Override
    public net.minecraft.core.RegistryAccess registryAccess() {
        return registries != null ? registries : net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasChunksAt(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        return true;
    }

    @Override
    public net.minecraft.world.entity.Entity getEntity(java.util.UUID id) {
        for (var e : entities) {
            if (e.getUUID().equals(id)) return e;
        }
        return null;
    }

    @Override
    public <T extends net.minecraft.world.entity.Entity> java.util.List<T> getEntities(net.minecraft.world.level.entity.EntityTypeTest<net.minecraft.world.entity.Entity, T> type,
            net.minecraft.world.phys.AABB box, java.util.function.Predicate<? super T> wanted) {
        var out = new java.util.ArrayList<T>();
        for (var e : entities) {
            T t = type.tryCast(e);
            if (t != null && box.intersects(e.getBoundingBox()) && wanted.test(t)) out.add(t);
        }
        return out;
    }

    @Override
    public java.util.List<net.minecraft.world.entity.Entity> getEntities(net.minecraft.world.entity.Entity except, net.minecraft.world.phys.AABB box,
            java.util.function.Predicate<? super net.minecraft.world.entity.Entity> wanted) {
        var out = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (var e : entities) {
            if (e != except && box.intersects(e.getBoundingBox()) && wanted.test(e)) out.add(e);
        }
        return out;
    }

    @Override
    public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public net.minecraft.server.ServerScoreboard getScoreboard() {
        return teams;
    }

    /** The recipes a test gives the level; none by default. */
    public net.minecraft.world.item.crafting.RecipeManager recipes;

    @Override
    public net.minecraft.world.item.crafting.RecipeManager getRecipeManager() {
        return recipes;
    }

    /** The strength of every explosion so far; none breaks or hurts anything. */
    public final java.util.List<Float> blasts() {
        if (blasts == null) blasts = new java.util.ArrayList<>();
        return blasts;
    }

    private java.util.List<Float> blasts;

    @Override
    public net.minecraft.world.level.Explosion explode(net.minecraft.world.entity.Entity source, net.minecraft.world.damagesource.DamageSource damage,
            net.minecraft.world.level.ExplosionDamageCalculator calculator, double x, double y, double z, float radius, boolean fire,
            net.minecraft.world.level.Level.ExplosionInteraction interaction, net.minecraft.core.particles.ParticleOptions small,
            net.minecraft.core.particles.ParticleOptions large, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound) {
        blasts().add(radius);
        return null;
    }

    @Override
    public void levelEvent(net.minecraft.world.entity.player.Player except, int type, BlockPos pos, int data) {}

    @Override
    public void globalLevelEvent(int type, BlockPos pos, int data) {}

    /** Nobody is there to see or hear it. */
    @Override
    public void broadcastEntityEvent(net.minecraft.world.entity.Entity entity, byte state) {}

    @Override
    public void playSound(net.minecraft.world.entity.player.Player except, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch) {}

    /** Whether {@link #setBlock} writes, and asks the old and the new block in the order {@code LevelChunk.setBlockState} does; the only block entities are {@link #tiles} then. */
    public boolean writes;

    /** The block entities a test puts into a level that writes. */
    public Map<BlockPos, net.minecraft.world.level.block.entity.BlockEntity> tiles;

    private boolean writeAsAChunk(BlockPos pos, BlockState state) {
        BlockState old = getBlockState(pos);
        if (old == state) return false;
        org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.beforeWrite(this, pos, old, state, false);
        put(pos, state);
        old.onRemove(this, pos, state, false);
        if (!getBlockState(pos).is(state.getBlock())) return false;
        if (!captureBlockSnapshots) state.onPlace(this, pos, old, false);
        return true;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
        if (madeTiles != null) {
            BlockState state = getBlockState(pos);
            return madeTiles.computeIfAbsent(pos.immutable(), p -> state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock b ? b.newBlockEntity(p, state) : null);
        }
        return writes ? tiles == null ? null : tiles.get(pos) : super.getBlockEntity(pos);
    }

    /** Every chunk is there: an item frame tells the comparators beside it when it is turned. */
    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    /** Nothing keeps the light out. */
    @Override
    public boolean canSeeSky(BlockPos pos) {
        return true;
    }

    /** Nobody listens. */
    @Override
    public void gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event, net.minecraft.world.phys.Vec3 at,
            net.minecraft.world.level.gameevent.GameEvent.Context context) {}

    @Override
    public net.minecraft.world.entity.Entity getEntity(int id) {
        if (entities != null) for (var entity : entities) if (entity.getId() == id) return entity;
        return null;
    }
}
