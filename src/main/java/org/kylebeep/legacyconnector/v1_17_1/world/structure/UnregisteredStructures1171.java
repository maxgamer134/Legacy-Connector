package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_16_5.world.StructureFeatures1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Configured structures of 1.16 and 1.17 mods that are in no registry. A biome of those versions held its structures as objects, so a mod that made one
 * ({@code feature.configured(config)}) and only put it into biomes while they loaded had a structure in its world. Since 1.18 a structure is an entry of the
 * world's data, which is read before biomes load: what was made and not registered until then is written under its feature's name.
 */
public final class UnregisteredStructures1171 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.17.1");

    /** Made by mods before the first biome loaded, in order; one made while biomes load comes too late for a name. Guarded by {@link WorldgenData1192}'s lock. */
    private static final List<ConfiguredStructureFeature1171<?>> MADE = new ArrayList<>();
    private static boolean closed;
    /** The structures named here whose feature has several of them: the biomes of each are kept apart. */
    private static final Map<ResourceLocation, ConfiguredStructureFeature1171<?>> SEVERAL = new ConcurrentHashMap<>();
    private static final Map<Object, Set<ResourceLocation>> BIOMES = java.util.Collections.synchronizedMap(new IdentityHashMap<>());

    private UnregisteredStructures1171() {}

    static void made(ConfiguredStructureFeature1171<?> structure) {
        synchronized (WorldgenData1192.class) {
            if (closed) return;
            MADE.add(structure);
            WorldgenData1192.contributes();   // before the pack asks its contributors: that is too late to become one
        }
    }

    /** Names what no mod registered, when the layer's data pack is written: a world is opened, all mods are set up. */
    public static void name() {
        synchronized (WorldgenData1192.class) {
            nameAll();
        }
    }

    private static void nameAll() {
        Set<Object> registered = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object o : WorldgenData1192.recorded(Registries.STRUCTURE).values()) if (o instanceof ConfiguredStructureFeature1171<?> c) registered.add(c.feature);
        Map<StructureFeature1171<?>, List<ConfiguredStructureFeature1171<?>>> left = new LinkedHashMap<>();
        for (ConfiguredStructureFeature1171<?> c : MADE) {
            // a feature with a registered structure has its place in the world; one without a grid was never placed
            if (registered.contains(c.feature) || StructureFeatures1165.structureOf(c) != null || Structures1171.grid(c.feature) == null) continue;
            if (c.feature instanceof VanillaStructureFeature1171 view && view.isVanillaView()) continue;
            left.computeIfAbsent(c.feature, k -> new ArrayList<>()).add(c);
        }
        left.forEach((feature, structures) -> {
            ResourceLocation id = BuiltInRegistries.STRUCTURE_TYPE.getKey(feature);
            if (id == null) return;   // without a registered feature its file has no type
            for (ConfiguredStructureFeature1171<?> c : structures) {
                ResourceLocation free = id;
                for (int n = 2; WorldgenData1192.recordedValue(Registries.STRUCTURE, free) != null; n++) free = id.withSuffix("_" + n);
                WorldgenData1192.other(Registries.STRUCTURE, free, c);
                if (structures.size() > 1) SEVERAL.put(free, c);
                LOG.info("Legacy Connector: the structure {} ({}) was not registered by its mod; it gets its feature's name", free, feature.getClass().getName());
            }
        });
    }

    /** A mod put the structure into a loading biome, or took it out. */
    static void inBiome(Object structure, ResourceLocation biome, boolean in) {
        if (!SEVERAL.containsValue(structure)) return;
        Set<ResourceLocation> biomes = BIOMES.computeIfAbsent(structure, k -> ConcurrentHashMap.newKeySet());
        if (in) biomes.add(biome);
        else biomes.remove(biome);
    }

    static void loadsAgain(ResourceLocation biome) {
        synchronized (WorldgenData1192.class) {
            closed = true;
        }
        synchronized (BIOMES) {
            for (Set<ResourceLocation> biomes : BIOMES.values()) biomes.remove(biome);
        }
    }

    /** The biomes mods put the structure {@code id} into, or {@code ofFeature} when its feature has no second one. */
    static Set<ResourceLocation> biomes(ResourceLocation id, Set<ResourceLocation> ofFeature) {
        ConfiguredStructureFeature1171<?> c = id == null ? null : SEVERAL.get(id);
        return c == null ? ofFeature : BIOMES.get(c);
    }

    static void openForTest() {
        synchronized (WorldgenData1192.class) {
            closed = false;
        }
    }
}
