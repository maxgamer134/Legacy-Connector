package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Legacy views of modern levels (server levels are {@code WorldServer}s) and 1.12's numeric dimension ids. */
public final class WorldBridge1122 {
    private static final Map<Level, World> WORLDS = new WeakHashMap<>();
    /**
     * Views of levels other mods build as copies (Create's contraption render worlds, Ponder scenes; see VirtualLevels), held weakly:
     * in {@link #WORLDS} the view keeps its level, so every contraption ever assembled stayed in memory.
     */
    private static final Map<Level, java.lang.ref.WeakReference<World>> VIRTUAL_WORLDS = new WeakHashMap<>();

    private WorldBridge1122() {}

    public static synchronized World wrap(Level level) {
        if (level == null) return null;
        if (org.kylebeep.legacyconnector.core.VirtualLevels.isVirtual(level)) {
            var ref = VIRTUAL_WORLDS.get(level);
            World view = ref == null ? null : ref.get();
            if (view == null) {
                view = level.isClientSide() ? new legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient(level) : new WorldView(level);
                VIRTUAL_WORLDS.put(level, new java.lang.ref.WeakReference<>(view));
            }
            return view;
        }
        return org.kylebeep.legacyconnector.core.LevelReleases.view(WORLDS, level, l -> l instanceof net.minecraft.server.level.ServerLevel ? new WorldServer(l)
                // the client's level is a WorldClient (Minecraft.world)
                : l.isClientSide() ? new legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient(l) : new WorldView(l));
    }

    static {
        // perf.releaseUnloadedLevels: a view holds its level, so every level ever wrapped stayed in memory
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level instanceof Level l) release(l);
        });
    }

    private static synchronized void release(Level level) {
        org.kylebeep.legacyconnector.core.LevelReleases.release(WORLDS, level);
    }

    /**
     * The view of a generation region, per thread. Regions live for one generation step; kept in {@link #WORLDS} they would never
     * be released (the view holds its region and all its proto chunks).
     */
    private static final org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<World> REGION_VIEW = new org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<>();

    /**
     * A generation step of old code in a region. 1.12.2 handed every generator and population event the one World of its dimension, and mods compare it with
     * the one they saw last to notice that another world was opened: a view per region made them drop what they keep for the world, or read its saved data
     * again, at every chunk. The step has the dimension's own World; until it is closed this thread reads and writes the region through it.
     */
    public static Generation generation(net.minecraft.world.level.WorldGenLevel level) {
        if (level instanceof Level || level.getLevel() == null) return new Generation(wrap(level), null, false);
        var previous = World.mcc$enterRegion(level);
        try {
            return new Generation(wrap(level), previous, true);
        } catch (RuntimeException | Error e) {
            World.mcc$leaveRegion(previous);
            throw e;
        }
    }

    /** See {@link #generation}. Closed on the thread that opened it. */
    public record Generation(World world, net.minecraft.world.level.WorldGenLevel previous, boolean entered) implements AutoCloseable {
        @Override
        public void close() {
            if (entered) World.mcc$leaveRegion(previous);
            mcc$releaseRegion();
        }
    }

    /** The world of the region this thread was in last: asked for at each block a generator touches, and {@link #wrap(Level)} takes a lock. */
    private static final ThreadLocal<java.lang.ref.WeakReference<World>> ENTERED = new ThreadLocal<>();

    private static World worldOf(Level level) {
        var ref = ENTERED.get();
        World world = ref == null ? null : ref.get();
        if (world == null || world.mcc$levelObject() != level) {
            world = wrap(level);
            ENTERED.set(new java.lang.ref.WeakReference<>(world));
        }
        return world;
    }

    /** A level, or a generation region: the dimension's World in a step of that region ({@link #generation}), else a view of its own. */
    public static World wrap(LevelAccessor access) {
        if (access == null) return null;
        if (access instanceof Level level) return wrap(level);
        if (World.mcc$inRegion(access) && access instanceof net.minecraft.world.level.WorldGenLevel region && region.getLevel() != null) return worldOf(region.getLevel());
        return REGION_VIEW.view(access, WorldServer::new);
    }

    /** The region this thread's view stands for, or null. */
    public static LevelAccessor mcc$currentRegion() {
        return REGION_VIEW.region();
    }

    /** The region this thread generates {@code level} with right now, or null: a worker that is done with its step may still hold the last one. */
    public static net.minecraft.world.level.WorldGenLevel mcc$generating(Level level) {
        if (level == null || level.isClientSide()) return null;
        var entered = World.mcc$enteredRegion();
        if (entered != null && entered.getLevel() == level) return entered;
        // the server thread generates too, and its last region counts only while it does
        if (!org.kylebeep.legacyconnector.core.ServerWork.serverSide()) return null;
        return REGION_VIEW.region() instanceof net.minecraft.world.level.WorldGenLevel held && !(held instanceof Level) && held.getLevel() == level ? held : null;
    }

    /** Drops this thread's region view (called when a generation step is done). */
    public static void mcc$releaseRegion() {
        REGION_VIEW.remove();
        legacyconnector.v1_12_2.net.minecraft.world.gen.ChunkProviderServer.mcc$releaseStep();
    }

    /** A block view of a modern block getter for legacy code: the world when it is a level or region, else a read-only view. */
    public static legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess access(net.minecraft.world.level.BlockGetter getter) {
        if (getter instanceof LevelAccessor a) return wrap(a);
        return new BlockGetterView(getter);
    }

    /**
     * The tile entity 1.12.2's chunk made on the spot when a block that should have one was asked for it and had none; it is the caller's alone, never added
     * to the world. Null for a block that has none or cannot make it.
     */
    static legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity detached(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        try {
            if (state == null || !state.getBlock().hasTileEntity(state)) return null;
            var tile = state.getBlock().createTileEntity(world, state);
            if (tile == null) return null;
            if (world != null) tile.setWorld(world);
            tile.setPos(pos.toImmutable());
            return tile;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The modern block getter behind a read-only view made by {@link #access}, or null for other block views. */
    public static net.minecraft.world.level.BlockGetter viewGetter(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess access) {
        return access instanceof BlockGetterView view ? view.getter : null;
    }

    /** Stable native identity for recursion guards, including short-lived read-only views. */
    static Object accessIdentity(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess access) {
        if (access instanceof BlockGetterView view) return view.getter;
        if (access instanceof World world && world.mcc$access() != null) return world.mcc$access();
        return access;
    }

    /**
     * The modern entity that hosts a legacy entity with none yet. The entity bridge (area E) creates hosts for mod entities; until
     * one exists for an entity class, it is not spawned.
     */
    public static net.minecraft.world.entity.Entity hostEntity(World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        return entity.mcc$modern();
    }

    /** The modern structure tag of a 1.12 structure name ({@code World.findNearestStructure}), or null. */
    public static net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.structure.Structure> structureTag(String name) {
        if (name == null) return null;
        return switch (name) {
            case "Stronghold" -> net.minecraft.tags.StructureTags.EYE_OF_ENDER_LOCATED;
            case "Village" -> net.minecraft.tags.StructureTags.VILLAGE;
            case "Mansion" -> net.minecraft.tags.StructureTags.ON_WOODLAND_EXPLORER_MAPS;
            case "Monument" -> net.minecraft.tags.StructureTags.ON_OCEAN_EXPLORER_MAPS;
            case "Mineshaft" -> net.minecraft.tags.StructureTags.MINESHAFT;
            case "Temple" -> net.minecraft.tags.StructureTags.ON_TREASURE_MAPS;
            default -> null;
        };
    }

    /** The 1.12 dimension id of a level: the number {@code DimensionManager} knows it by, a 1.12.2 mod's own or a modern dimension's. */
    public static int dimensionId(Level level) {
        return dimensionId(level.dimension());
    }

    /** {@link #dimensionId(Level)} by the level's key, also before the server has the level (a config read at startup). */
    public static int dimensionId(net.minecraft.resources.ResourceKey<Level> key) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.mcc$idOf(key);
    }

    /** The server level of a 1.12 dimension id, or null. */
    public static net.minecraft.server.level.ServerLevel levelOf(net.minecraft.server.MinecraftServer server, int id) {
        if (server == null) return null;
        if (id == 0) return server.overworld();
        if (id == -1) return server.getLevel(Level.NETHER);
        if (id == 1) return server.getLevel(Level.END);
        for (var level : server.getAllLevels()) if (dimensionId(level) == id) return level;
        // a dimension registered while the server runs (Galacticraft's planets) gets its level on first use
        var made = org.kylebeep.legacyconnector.v1_12_2.dimension.RuntimeDimensions1122.getOrCreate(server, id);
        if (made != null) return made;
        // a number a mod saved while events still named modern dimensions by a hash
        for (var level : server.getAllLevels()) if (formerId(level.dimension()) == id) return level;
        return null;
    }

    /** The number events and {@code MinecraftServer.getWorld} gave a modern dimension before {@code DimensionManager}'s counted there too. */
    public static int formerId(net.minecraft.resources.ResourceKey<Level> key) {
        return 1000 + Math.floorMod(key.location().toString().hashCode(), 1_000_000);
    }

    private static final class WorldView extends World {
        WorldView(Level level) {
            super(level);
        }
    }

    /** Read access to a modern block getter that is not a level (a chunk section cache, a render region). */
    /** The modern state at a loaded position of a world or view made here, with what a legacy state leaves out (a stair's corner); null when there is none to read. */
    static net.minecraft.world.level.block.state.BlockState stateAt(Object world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (pos == null) return null;
        if (world instanceof BlockGetterView v) return v.getter.getBlockState(BlockGetterView.modern(pos));
        if (!(world instanceof legacyconnector.v1_12_2.net.minecraft.world.World w) || w.mcc$access() == null || !w.isBlockLoaded(pos)) return null;
        return w.mcc$state(new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()));
    }

    private static final class BlockGetterView implements legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess {
        private final net.minecraft.world.level.BlockGetter getter;

        BlockGetterView(net.minecraft.world.level.BlockGetter getter) {
            this.getter = getter;
        }

        private static net.minecraft.core.BlockPos modern(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos p) {
            return new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ());
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity getTileEntity(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            var at = modern(pos);
            var be = getter.getBlockEntity(at);
            if (be != null) return be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l ? l.legacy() : null;
            // a chunk asks for the light of a block before its tile entity is there
            var level = org.kylebeep.legacyconnector.core.LightViews.ownLevel(getter);
            var state = level == null ? null : getter.getBlockState(at);
            return state == null || !state.hasBlockEntity() ? null : detached(StatesBridge1122.toLegacy(state), wrap(level), pos);
        }

        @Override
        public int getCombinedLight(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, int lightValue) {
            if (getter instanceof net.minecraft.world.level.BlockAndTintGetter t) {
                var p = modern(pos);
                int sky = t.getBrightness(net.minecraft.world.level.LightLayer.SKY, p);
                int block = Math.max(lightValue, t.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p));
                return sky << 20 | block << 4;
            }
            return 15 << 20 | lightValue << 4;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            var s = StatesBridge1122.toLegacy(getter.getBlockState(modern(pos)));
            return s != null ? s : Vanilla1122.airState();
        }

        @Override
        public boolean isAirBlock(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            var there = getter.getBlockState(modern(pos));
            if (!(there.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block)) return there.isAir();
            var state = getBlockState(pos);
            return state.getBlock().isAir(state, this, pos);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.biome.Biome getBiome(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS;
        }

        @Override
        public int getStrongPower(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
            var p = modern(pos);
            return getter.getBlockState(p).getDirectSignal(getter, p, direction.mcc$modern());
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.WorldType getWorldType() {
            return legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side,
                boolean _default) {
            Boolean game = BlockFaces1122.gameSideSolid(getBlockState(pos), this, pos, side);
            if (game != null) return game;
            var p = modern(pos);
            return org.kylebeep.legacyconnector.core.SolidFaces.isSideSolid(getter.getBlockState(p), getter, p, side.mcc$modern());
        }
    }
}
