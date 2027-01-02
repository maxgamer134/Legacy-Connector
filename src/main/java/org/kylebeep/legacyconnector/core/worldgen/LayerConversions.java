package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Up to 1.12 a mod could change the game's own biomes by wrapping the biome layers (Forge's {@code InitBiomeGens}): every cell's biome went through
 * the mod's layer, which turned some into others (a colder or hotter world). The modern overworld has no such layers, so each place's biome is handed
 * through the mod's layer on its own, as the number the old game had for it, and becomes what comes out. Mods' own biomes are the old biome map's
 * ({@link OldBiomeMap}), which already goes through these layers; a layer that does not read its parent changes nothing here.
 */
public final class LayerConversions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");

    /** One old version's biome numbers and layers. */
    public interface Era {
        /** The mods' layers as they are for this world, or null when no mod wraps them. */
        Layer open(long seed);

        /** The old game's number of the biome a modern one is read as, or -1 for none. */
        int oldId(Holder<Biome> biome);

        /** The modern biome of one of the game's own old biomes, or null (a mod's biome: the old biome map places those). */
        ResourceKey<Biome> modern(int oldId);
    }

    /** The mods' layers over one cell of 4x4 blocks. */
    @FunctionalInterface
    public interface Layer {
        int convert(int oldId, int x, int z);
    }

    private static final class World {
        final Era era;
        private Layer layer;
        private boolean opened, failed;
        private final Map<Cell, Integer> known = new ConcurrentHashMap<>();

        World(Era era) {
            this.era = era;
        }

        synchronized void close() {
            opened = failed = false;
            layer = null;
            known.clear();
        }

        /** The layers keep their random numbers in fields: one thread at a time. */
        synchronized int convert(long seed, int id, int x, int z) {
            if (!opened) {
                opened = true;
                layer = era.open(seed);
            }
            return layer == null || failed ? id : layer.convert(id, x, z);
        }

        int of(long seed, int id, int x, int z) {
            var cell = new Cell(id, x, z);
            Integer out = known.get(cell);
            if (out != null) return out;
            try {
                out = convert(seed, id, x, z);
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                LOG.error("A mod's biome layer failed at {} {}: the game's biomes stay as they are", x * 4, z * 4, e);
                return id;
            }
            if (known.size() >= 1 << 16) known.clear();
            known.put(cell, out);
            return out;
        }
    }

    private record Cell(int id, int x, int z) {}

    private static final List<World> WORLDS = new CopyOnWriteArrayList<>();
    private static volatile BiomeSource overworld;
    private static volatile boolean listening;

    private LayerConversions() {}

    public static synchronized void add(Era era) {
        WORLDS.add(new World(era));
        if (listening) return;
        listening = true;
        // after the mods heard of the world and read what they saved about it (what their layers go by)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LevelEvent.Load e) -> reset());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> reset());
    }

    private static void reset() {
        overworld = null;
        for (World w : WORLDS) w.close();
    }

    /** The biome at a quart position of {@code source}: {@code own}, unless it is the overworld's and a mod's layer makes another of it. */
    public static Holder<Biome> replace(BiomeSource source, Holder<Biome> own, int x, int z) {
        if (WORLDS.isEmpty() || !own.is(BiomeTags.IS_OVERWORLD)) return own;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return own;
        var world = overworld;
        if (world == null) {
            var stem = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).get(LevelStem.OVERWORLD);
            if (stem == null) return own;
            overworld = world = stem.generator().getBiomeSource();
        }
        if (!CopiedBiomeSource.same(world, source)) return own;
        long seed = server.getWorldData().worldGenOptions().seed();
        var biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> at = own;
        for (World w : WORLDS) {
            int id = w.era.oldId(at);
            if (id < 0) continue;
            int out = w.of(seed, id, x, z);
            if (out == id) continue;
            ResourceKey<Biome> key = w.era.modern(out);
            var holder = key == null ? null : biomes.getHolder(key).orElse(null);
            if (holder != null) at = holder;
        }
        return at;
    }
}
