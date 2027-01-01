package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenCaves;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenCavesHell;
import legacyconnector.v1_7_10.net.minecraft.world.gen.MapGenRavine;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.InitMapGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.worldgen.GenerationFailures;

/**
 * What mods put in the place of the vanilla dimensions' cave and ravine generators ({@code InitMapGenEvent}): 1.7.10's {@code provideChunk} ran it over the
 * block array after the surface was made. A generator that wraps the game's and adds its own (Nuclear Tech Mod's oil) runs here. The caves themselves are the
 * modern game's: they stand for the old cave classes and for every class made from them, so none is dug twice.
 */
public final class MapGens1710 {
    private MapGens1710() {}

    private record Held(WeakReference<ServerLevel> level, List<MapGenBase> generators) {}

    /** The generators of each running dimension; the old game asked for them once per world. */
    private static final Map<ResourceKey<Level>, Held> HELD = new ConcurrentHashMap<>();

    static {
        // the generators hold the world they last dug in
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> HELD.values().removeIf(held -> held.level.get() == level));
    }

    /** The blocks these generators put into the rock. They came after the caves, which the modern game digs later: it digs through them as well. */
    private static final Set<net.minecraft.world.level.block.Block> PLACED = ConcurrentHashMap.newKeySet();

    /** The metadata array of the chunk whose surface this thread is making: the event and the generators after it had the same one. */
    static final ThreadLocal<byte[]> META = new ThreadLocal<>();

    private static boolean listening;

    public static boolean placed(net.minecraft.world.level.block.Block block) {
        return !PLACED.isEmpty() && PLACED.contains(block);
    }

    /** Makes a chunk's surface, and what the mods' generators make after it. */
    public static void surface(WorldGenRegion region, ChunkAccess chunk, Runnable modern) {
        // land of the old game: they ran there, and would dig through what was built since
        var generators = chunk.isUpgrading() ? List.<MapGenBase>of() : of(region.getLevel());
        if (generators.isEmpty()) {
            modern.run();
            return;
        }
        int height = region.getLevel().dimension() == Level.OVERWORLD ? 256 : 128, cx = chunk.getPos().x, cz = chunk.getPos().z;
        // one chunk at a time from the event to the generators: a mod keeps the event's arrays for them
        try (var turn = TerrainEvents1710.turn(region, cx, cz)) {
            var meta = new byte[256 * height];
            META.set(meta);
            try {
                modern.run();
            } finally {
                META.remove();
            }
            var world = World.mcc$wrap(region);
            world.mcc$reading(() -> run(generators, GeneratorProviders1710.forLevel(region, world.getChunkProvider()), world, chunk, cx, cz, height, meta));
        }
    }

    static void run(List<MapGenBase> generators, IChunkProvider provider, World world, ChunkAccess chunk, int cx, int cz, int height, byte[] meta) {
        var blocks = new Block[256 * height];
        java.util.Arrays.fill(meta, (byte) 0);
        TerrainEvents1710.read(chunk, blocks, meta, height);
        var oldBlocks = blocks.clone();
        var oldMeta = meta.clone();
        for (var generator : generators) {
            try {
                LegacyModLocks.generation(LegacyModLocks.of(generator), () -> generator.generate(provider, world, cx, cz, blocks));
            } catch (RuntimeException | LinkageError e) {
                GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "1.7.10 map generator " + generator.getClass().getName(), null,
                        "chunk " + cx + "," + cz, e);
            }
        }
        TerrainEvents1710.write(chunk, blocks, meta, oldBlocks, oldMeta, height, state -> {
            // never bedrock: a generator that writes it would open the world's floor to the caves
            if (!state.isAir() && state.getBlock().defaultDestroyTime() >= 0.0F) PLACED.add(state.getBlock());
        });
    }

    private static List<MapGenBase> of(ServerLevel level) {
        if (!MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(InitMapGenEvent.class)) return List.of();
        var held = HELD.get(level.dimension());
        if (held != null && held.level.get() == level) return held.generators;
        synchronized (HELD) {
            held = HELD.get(level.dimension());
            if (held != null && held.level.get() == level) return held.generators;
            if (!listening) {
                listening = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> {
                    HELD.clear();
                    PLACED.clear();
                });
            }
            held = new Held(new WeakReference<>(level), ask(level.dimension()));
            HELD.put(level.dimension(), held);
            return held.generators;
        }
    }

    /** Asks the mods as the constructors of 1.7.10's generators did, and keeps what is not the game's own kind of cave. */
    static List<MapGenBase> ask(ResourceKey<Level> dimension) {
        var out = new ArrayList<MapGenBase>();
        try {
            if (dimension == Level.OVERWORLD) {
                keep(out, TerrainGen.getModdedMapGen((MapGenBase) new Caves(), InitMapGenEvent.EventType.CAVE));
                keep(out, TerrainGen.getModdedMapGen((MapGenBase) new Ravines(), InitMapGenEvent.EventType.RAVINE));
            } else if (dimension == Level.NETHER) {
                keep(out, TerrainGen.getModdedMapGen((MapGenBase) new CavesHell(), InitMapGenEvent.EventType.NETHER_CAVE));
            }
        } catch (RuntimeException | LinkageError e) {
            GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "1.7.10 InitMapGenEvent handler", null, dimension.location().toString(), e);
        }
        return List.copyOf(out);
    }

    private static void keep(List<MapGenBase> out, MapGenBase generator) {
        if (generator != null && !(generator instanceof MapGenCaves || generator instanceof MapGenRavine || generator instanceof MapGenCavesHell)) out.add(generator);
    }

    // The game's own generators as a mod's wrapper holds them: the modern game digs these.

    private static final class Caves extends MapGenCaves {
        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, Block[] blocks) {}

        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, byte[] ids) {}
    }

    private static final class Ravines extends MapGenRavine {
        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, Block[] blocks) {}

        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, byte[] ids) {}
    }

    private static final class CavesHell extends MapGenCavesHell {
        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, Block[] blocks) {}

        @Override
        public void generate(IChunkProvider provider, World world, int chunkX, int chunkZ, byte[] ids) {}
    }
}
