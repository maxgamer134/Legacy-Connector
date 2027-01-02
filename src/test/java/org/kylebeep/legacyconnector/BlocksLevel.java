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
        Allocated.set(level, net.minecraft.world.level.Level.class, "capturedBlockSnapshots", new java.util.ArrayList<>());
        level.added = level.entities;
        level.told = new java.util.ArrayList<>();
        level.listeners = new java.util.ArrayList<>();
        Allocated.set(level, ServerLevel.class, "pathTypesByPosCache", new net.minecraft.world.level.pathfinder.PathTypeCache());
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.OVERWORLD);
        return level;
    }

    /** Whether the chunks here are loaded without ticking their entities. A level of the game answers from its entity manager, which this one has not. */
    public boolean stillEntities;

    @Override
    public boolean isPositionEntityTicking(BlockPos pos) {
        return !stillEntities;
    }

    /** Puts a block into the level, without telling anything about it. */
    /** Where the world spawn was last put; the game's own method also tells the players and moves a chunk ticket. */
    public BlockPos spawn;

    @Override
    public void setDefaultSpawnPos(BlockPos pos, float angle) {
        spawn = pos;
    }

    public void put(BlockPos pos, BlockState state) {
        blocks.put(pos.immutable(), state);
    }

    private net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome;

    /** Its chunks have this biome everywhere, and no light at all. After {@link #withServer}. */
    public BlocksLevel dark(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) throws ReflectiveOperationException {
        this.biome = biome;
        Allocated.set(this, net.minecraft.world.level.Level.class, "biomeManager", new net.minecraft.world.level.biome.BiomeManager(this, 0L));
        Allocated.set(chunks, net.minecraft.server.level.ServerChunkCache.class, "lightEngine", Allocated.of(net.minecraft.server.level.ThreadedLevelLightEngine.class));
        return this;
    }

    private boolean writable;
    /** Told of each block that {@link #writable} takes, before it stands there. */
    public java.util.function.BiConsumer<BlockPos, BlockState> whenSet;

    /** Every block it was asked to set, once a test puts a list here. */
    public java.util.List<String> asked;

    /** Told of each block that {@link #writable} took, once it stands there. */
    public java.util.function.BiConsumer<BlockPos, BlockState> afterSet;

    /** Also takes the blocks that code puts into it, telling nothing about them. */
    public BlocksLevel writable() {
        writable = true;
        return this;
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
        if (asked != null) asked.add(pos.toShortString() + " flags " + (flags & 0xffff));
        if (writes) return writeAsAChunk(pos, state);
        if (!writable) return super.setBlock(pos, state, flags, limit);
        boolean changed = getBlockState(pos) != state;
        // as the game does while an item's use is recorded
        if (changed && captureBlockSnapshots) capturedBlockSnapshots.add(net.neoforged.neoforge.common.util.BlockSnapshot.create(dimension(), this, pos, flags));
        if (changed && whenSet != null) whenSet.accept(pos, state);
        if (changed) org.kylebeep.legacyconnector.core.TakenAway.before(this, pos, getBlockState(pos), state); // as its chunk does
        put(pos, state);
        if (changed && afterSet != null) afterSet.accept(pos, state);
        return changed;
    }

    /** What was destroyed and whether it was to drop its items, once {@link #notingBreaks} was asked for. */
    public Map<BlockPos, Boolean> broken;

    /** Notes a destroyed block and takes it away, without its items: their event asks the running client for its registries, and a unit test has none. */
    public BlocksLevel notingBreaks() {
        broken = new HashMap<>();
        return this;
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean drop, net.minecraft.world.entity.Entity by, int limit) {
        if (broken == null) return super.destroyBlock(pos, drop, by, limit);
        var state = getBlockState(pos);
        if (state.isAir()) return false;
        broken.put(pos.immutable(), drop);
        return setBlock(pos, state.getFluidState().createLegacyBlock(), 3, limit);
    }

    @Override
    public boolean isLoaded(BlockPos pos) {
        return true;
    }

    /** The particles sent from it, by their text. */
    public java.util.List<String> particles;

    @Override
    public <T extends net.minecraft.core.particles.ParticleOptions> int sendParticles(T type, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        if (particles == null) particles = new java.util.ArrayList<>();
        particles.add((type instanceof net.minecraft.core.particles.ItemParticleOption item ? item.getItem().toString() : type.toString()) + " x" + count + " " + speed);
        return 0;
    }

    /** Time stands still. */
    @Override
    public long getGameTime() {
        return 0L;
    }

    private net.minecraft.server.MinecraftServer server;
    private net.minecraft.server.level.ServerChunkCache chunks;
    /** The chunks are loaded but nothing in them runs, as at the edge of what a player sees. */
    public boolean still;

    @Override
    public boolean shouldTickBlocksAt(long chunkPos) {
        return !still;
    }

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
        Allocated.set(source.chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", new java.util.HashMap<>());
        Allocated.set(source.chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "pendingBlockEntities", new java.util.HashMap<>());
        // tells no neighbour anything
        Allocated.set(this, net.minecraft.world.level.Level.class, "neighborUpdater", java.lang.reflect.Proxy.newProxyInstance(BlocksLevel.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.redstone.NeighborUpdater.class}, (p, m, a) -> null));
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

    /** The generator the level's chunks come from. */
    public net.minecraft.world.level.chunk.ChunkGenerator generator;

    private static final class Chunks extends net.minecraft.server.level.ServerChunkCache {
        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public boolean hasChunk(int x, int z) {
            return true;
        }

        private OfBlocks chunk;
        private java.util.List<BlockPos> changed;
        private java.util.Set<net.minecraft.world.level.ChunkPos> notReady;

        private boolean ready(int x, int z) {
            return notReady == null || !notReady.contains(new net.minecraft.world.level.ChunkPos(x, z));
        }

        private void needed(int x, int z) {
            if (!ready(x, z)) throw new AssertionError("the server thread would wait for chunk " + x + "," + z);
        }

        @Override
        public void blockChanged(BlockPos pos) {
            if (changed != null) changed.add(pos.immutable());
            if (chunk != null) chunk.in.told.add(pos.immutable());
        }

        /** None unless the test gives one: the land is what the test put there. */
        @Override
        public net.minecraft.world.level.chunk.ChunkGenerator getGenerator() {
            return chunk == null ? null : chunk.in.generator;
        }

        @Override
        public net.minecraft.server.level.ChunkHolder getVisibleChunkIfPresent(long pos) {
            return chunk.in.holder;
        }

        /** Nobody watches. */
        @Override
        public void broadcast(net.minecraft.world.entity.Entity entity, net.minecraft.network.protocol.Packet<?> packet) {}

        @Override
        public net.minecraft.world.level.chunk.LevelChunk getChunkNow(int x, int z) {
            if (!ready(x, z)) return null;
            return chunk;
        }

        @Override
        public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean load) {
            if (!load && !ready(x, z)) return null;
            needed(x, z);
            return chunk;
        }
    }

    /** A chunk that knows its place, for a test's own chunk store: a height asked of it is that of its own land. */
    public net.minecraft.world.level.chunk.LevelChunk chunkAt(int x, int z) {
        try {
            var chunk = Allocated.of(OfBlocks.class);
            chunk.in = this;
            chunk.at = new net.minecraft.world.level.ChunkPos(x, z);
            Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities", new java.util.HashMap<>());
            Allocated.set(chunk, net.minecraft.world.level.chunk.ChunkAccess.class, "pendingBlockEntities", new java.util.HashMap<>());
            return chunk;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Every chunk of the level: it reads the level's blocks. */
    private static final class OfBlocks extends net.minecraft.world.level.chunk.LevelChunk {
        private BlocksLevel in;
        /** Set for a chunk of one place ({@link #chunkAt}). */
        private net.minecraft.world.level.ChunkPos at;

        private OfBlocks() {
            super(null, null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return in.getBlockState(pos);
        }

        /** One chunk stands for all, the first one, unless it was made for a place. */
        @Override
        public net.minecraft.world.level.ChunkPos getPos() {
            return at != null ? at : net.minecraft.world.level.ChunkPos.ZERO;
        }

        @Override
        public net.minecraft.world.level.Level getLevel() {
            return in;
        }

        /** No height maps are kept: the column is read, as the game does to fill one. */
        @Override
        public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) {
            BlockPos.MutableBlockPos column = at == null ? new BlockPos.MutableBlockPos(x, 0, z)
                    : new BlockPos.MutableBlockPos(at.getMinBlockX() + (x & 15), 0, at.getMinBlockZ() + (z & 15));
            for (int y = in.getMaxBuildHeight() - 1; y >= in.getMinBuildHeight(); y--) {
                if (type.isOpaque().test(getBlockState(column.setY(y)))) return y;
            }
            return in.getMinBuildHeight() - 1;
        }

        @Override
        public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getNoiseBiome(int x, int y, int z) {
            return in.biome != null ? in.biome : super.getNoiseBiome(x, y, z);
        }

        @Override
        public long getInhabitedTime() {
            return 0L;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos, EntityCreationType type) {
            return in.madeTiles != null ? in.getBlockEntity(pos) : in.writes ? null : super.getBlockEntity(pos, type);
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

    /** The positions the clients are told of from now on (see {@link #withServer}). */
    public java.util.List<BlockPos> changes() {
        return ((Chunks) chunks).changed = new java.util.ArrayList<>();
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

    /** The names of the sounds played at a place; null: not kept. */
    public java.util.List<String> heard;

    /** Nobody hears it: there is no server to send it. */
    @Override
    public void playSeededSound(net.minecraft.world.entity.player.Player except, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch, long seed) {
        if (heard != null) heard.add(sound.value().getLocation().toString());
    }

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

    /** See {@link #asking}. A test with a chunk store of its own sets it, and the level's "thread"; the store says what is not ready. */
    public boolean asksItsChunks;

    /**
     * From here on a block or a block entity is asked of its chunk, as in the game, and these chunks are not ready: the game says that they are there
     * ({@code hasChunk}) and would load them and wait, so such a question fails the test. Without this the level answers for every place.
     */
    public BlocksLevel asking(net.minecraft.world.level.ChunkPos... notReady) throws ReflectiveOperationException {
        Allocated.set(this, net.minecraft.world.level.Level.class, "thread", Thread.currentThread());
        ((Chunks) chunks).notReady = java.util.Set.of(notReady);
        asksItsChunks = true;
        return this;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (asksItsChunks && !(chunks instanceof Chunks)) return super.getBlockState(pos);
        if (asksItsChunks) ((Chunks) chunks).needed(pos.getX() >> 4, pos.getZ() >> 4);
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
    public Iterable<net.minecraft.world.entity.Entity> getAllEntities() {
        return entities.stream().filter(e -> !e.isRemoved()).toList();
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
            net.minecraft.sounds.SoundSource source, float volume, float pitch) {
        if (heard != null) heard.add(sound.value().getLocation().toString());
    }

    /** Whether {@link #setBlock} writes, and asks the old and the new block in the order {@code LevelChunk.setBlockState} does; the only block entities are {@link #tiles} then. */
    public boolean writes;

    /** The places whose block entity was taken away, once a test sets the list. */
    public java.util.List<BlockPos> removedTiles;

    @Override
    public void removeBlockEntity(BlockPos pos) {
        if (removedTiles != null) removedTiles.add(pos.immutable());
        else super.removeBlockEntity(pos);
    }

    /** The block entities a test puts into a level that writes. */
    public Map<BlockPos, net.minecraft.world.level.block.entity.BlockEntity> tiles;

    private boolean writeAsAChunk(BlockPos pos, BlockState state) {
        BlockState old = getBlockState(pos);
        if (old == state) return false;
        org.kylebeep.legacyconnector.core.TakenAway.before(this, pos, old, state);
        org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.beforeWrite(this, pos, old, state, false);
        put(pos, state);
        old.onRemove(this, pos, state, false);
        org.kylebeep.legacyconnector.core.worldgen.FelledTrees.gone(this, pos, old, state);
        if (!getBlockState(pos).is(state.getBlock())) return false;
        if (!captureBlockSnapshots) state.onPlace(this, pos, old, false);
        return true;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
        if (asksItsChunks && !(chunks instanceof Chunks)) return super.getBlockEntity(pos);
        if (asksItsChunks) ((Chunks) chunks).needed(pos.getX() >> 4, pos.getZ() >> 4);
        if (madeTiles != null) {
            BlockState state = getBlockState(pos);
            var tile = madeTiles.computeIfAbsent(pos.immutable(), p -> org.kylebeep.legacyconnector.core.SwappedTiles.make(p, state));
            if (tile != null && tile.getLevel() == null) tile.setLevel(this); // as a loaded chunk does
            return tile;
        }
        return writes ? tiles == null ? null : tiles.get(pos) : super.getBlockEntity(pos);
    }

    /** One that code puts there stands where the test's level looks for it. */
    @Override
    public void setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (madeTiles == null) {
            super.setBlockEntity(be);
            return;
        }
        be.setLevel(this); // as LevelChunk.setBlockEntity
        be.clearRemoved();
        var before = madeTiles.put(be.getBlockPos().immutable(), be);
        if (before != null && before != be) before.setRemoved();
    }

    /** A level that makes a new block entity for another block, or, as a chunk that is generated, keeps the old one's. */
    public static BlocksLevel withTiles(Map<BlockPos, BlockState> blocks, boolean keeps) throws ReflectiveOperationException {
        var level = of(blocks).writable().withServer();
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true); // one that stops makes no tile entities
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        level.madeTiles = new java.util.HashMap<>() {
            @Override
            public net.minecraft.world.level.block.entity.BlockEntity computeIfAbsent(BlockPos pos,
                    java.util.function.Function<? super BlockPos, ? extends net.minecraft.world.level.block.entity.BlockEntity> make) {
                var now = level.getBlockState(pos);
                var old = get(pos);
                if (!(now.getBlock() instanceof net.minecraft.world.level.block.EntityBlock)) return null;
                if (old == null || !keeps && !old.getBlockState().is(now.getBlock())) put(pos, make.apply(pos));
                return get(pos);
            }
        };
        return level;
    }

    /** The game's step with the layer's hook on it, which the tests' own classes do not have ({@code LevelChangedTileMixin}). */
    @Override
    public void blockEntityChanged(BlockPos pos) {
        if (!asksItsChunks) super.blockEntityChanged(pos);
        else if (org.kylebeep.legacyconnector.core.ChunkSaveMarks.there(this, pos, hasChunkAt(pos))) getChunkAt(pos).setUnsaved(true);
    }

    /** {@link #updateNeighbourForOutputSignal} has the layer's hook also where {@link #asksItsChunks} is not set. */
    public boolean hookedSignals;

    /** The same ({@code OutputSignalEdgeMixin}): only what it reads. */
    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, net.minecraft.world.level.block.Block block) {
        if (!asksItsChunks && !hookedSignals) super.updateNeighbourForOutputSignal(pos, block);
        else for (var side : net.minecraft.core.Direction.values()) {
            var at = pos.relative(side);
            if (!org.kylebeep.legacyconnector.core.LateWrites.waits(this, at, pos, block.defaultBlockState())
                    && !org.kylebeep.legacyconnector.core.NeighbourUpdates.putOff(this, at, block.defaultBlockState())) getBlockState(at);
        }
    }

    /** Every chunk is there: an item frame tells the comparators beside it when it is turned. */
    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    /** The light everywhere, where a test says it; null: what the light engine has. */
    public Integer light;
    /** Whether the sky is seen; null: nothing keeps the light out. */
    public Boolean sky;

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return sky == null || sky;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darker) {
        return light != null ? Math.max(0, light - darker) : super.getRawBrightness(pos, darker);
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
