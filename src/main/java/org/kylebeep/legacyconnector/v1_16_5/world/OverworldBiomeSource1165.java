package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;

/**
 * Forward stage A1: 1.16's {@code OverworldBiomeSource}, the overworld's biome source (1.16's biome layers). 1.18 replaced it with the multi-noise
 * source and its overworld preset, so this stand-in is that source, built over the biomes it is given: a mod's world type that makes one
 * ({@code new OverworldBiomeSource(seed, legacyBiomeInitLayer, largeBiomes, biomes)}, Botania's and SkyblockBuilder's sky worlds, Quark's realistic
 * type) gets the game's overworld biomes, and a mod's subclass (Lost Cities) is one too. 1.16's fields are kept for the mods that read them. Large
 * biomes were a layer setting in 1.16 and are a noise setting since 1.18, so they change nothing here. {@link #POSSIBLE_BIOMES} starts as the
 * preset's biomes; a mod that puts a list with its own biome back (Werewolves) adds that biome to the source's possible biomes, as 1.16 did, without
 * placing it. Saved under the layer's {@code legacyconnector:overworld_1165} (1.16's fields), so the world loads with the same source.
 * <p>
 * With 1.16's terrain ({@link NoiseGenerator1165}, a world type's new world) the source answers 1.16's biome layers instead
 * ({@code Layers.getDefaultLayer(seed, legacyBiomeInitLayer, large ? 6 : 4, 4)}, 1.16.5's stack): {@link #useLayers}. A source saved that way says so
 * ({@code layers_1165}); one saved without it (every world made before) keeps the multi-noise biomes, which its 1.21 terrain was made for.
 */
public class OverworldBiomeSource1165 extends MultiNoiseBiomeSource {
    public static final MapCodec<OverworldBiomeSource1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.LONG.fieldOf("seed").stable().forGetter(s -> s.seed),
            Codec.BOOL.optionalFieldOf("legacy_biome_init_layer", false).forGetter(s -> s.legacyBiomeInitLayer),
            Codec.BOOL.optionalFieldOf("large_biomes", false).forGetter(s -> s.largeBiomes),
            Codec.BOOL.optionalFieldOf("layers_1165", false).forGetter(OverworldBiomeSource1165::layered),
            RegistryOps.retrieveGetter(Registries.BIOME)).apply(i, i.stable((seed, legacy, large, layers, getter) -> {
                OverworldBiomeSource1165 source = new OverworldBiomeSource1165(seed, legacy, large, getter, null);
                if (layers) source.useLayers();
                return source;
            })));

    /** 1.16's {@code POSSIBLE_BIOMES}: the biomes the overworld could make. Mods replace the list with a copy that has their biome. */
    public static List<ResourceKey<Biome>> POSSIBLE_BIOMES = MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD.usedBiomes().toList();

    protected final long seed;
    protected final boolean legacyBiomeInitLayer;
    protected final boolean largeBiomes;
    /** 1.16's {@code biomes}: the registry the source was made with (null for a source read back from a saved world). */
    protected final Registry<Biome> biomes;
    private final HolderGetter<Biome> getter;
    /** 1.16's layer stack, once {@link #useLayers} turned it on (null: the multi-noise biomes answer). */
    private volatile org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.Layer layer;
    private final it.unimi.dsi.fastutil.ints.Int2ObjectMap<Holder<Biome>> byNumber =
            it.unimi.dsi.fastutil.ints.Int2ObjectMaps.synchronize(new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>());
    private static final Set<Integer> UNKNOWN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5");

    /** 1.16's {@code OverworldBiomeSource(seed, legacyBiomeInitLayer, largeBiomes, biomes)}. */
    public OverworldBiomeSource1165(long seed, boolean legacyBiomeInitLayer, boolean largeBiomes, Registry<Biome> biomes) {
        this(seed, legacyBiomeInitLayer, largeBiomes, biomes, biomes);
    }

    private OverworldBiomeSource1165(long seed, boolean legacyBiomeInitLayer, boolean largeBiomes, HolderGetter<Biome> getter, Registry<Biome> biomes) {
        super(Either.left(new MultiNoiseBiomeSourceParameterList(MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD, getter).parameters()));
        this.seed = seed;
        this.legacyBiomeInitLayer = legacyBiomeInitLayer;
        this.largeBiomes = largeBiomes;
        this.getter = getter;
        this.biomes = biomes;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    /**
     * The preset's biomes, and those a mod added to {@link #POSSIBLE_BIOMES} (when they exist). With 1.16's layers also every biome they can make: the
     * game's 1.16 biomes (as the 1.21.1 biomes that took their place) and the biomes mods added to Forge 36's lists.
     */
    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        Set<Holder<Biome>> all = new LinkedHashSet<>();
        super.collectPossibleBiomes().forEach(all::add);
        List<ResourceKey<Biome>> extra = new ArrayList<>(POSSIBLE_BIOMES);
        if (layer != null) {
            for (int n = 0; n < 256; n++) {
                if (NoiseTerrain1165.vanilla(n) == NoiseTerrain1165.NONE || n == 8 || n == 9 || n == 127 || (n >= 40 && n <= 43) || n >= 170) continue;
                ResourceKey<Biome> key = org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165.key(n);
                if (key != null) extra.add(key);
            }
            for (org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.BiomeType type
                    : org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.BiomeType.values()) {
                for (org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.BiomeEntry entry
                        : org.kylebeep.legacyconnector.v1_16_5.migrate.BiomeManager1165.getBiomes(type)) extra.add(entry.getKey());
            }
        }
        for (ResourceKey<Biome> key : extra) {
            if (key != null) getter.get(key).ifPresent(all::add);
        }
        return all.stream();
    }

    private volatile Set<Holder<Biome>> layeredPossible;

    /**
     * With 1.16's layers, the biomes they can make (see {@link #collectPossibleBiomes}), worked out once the layers are on: the game's own answer is
     * kept from the first call, which may come before (features per step are built from it).
     */
    @Override
    public Set<Holder<Biome>> possibleBiomes() {
        if (layer == null) return super.possibleBiomes();
        Set<Holder<Biome>> s = layeredPossible;
        if (s == null) {
            Set<Holder<Biome>> all = new LinkedHashSet<>();
            collectPossibleBiomes().forEach(all::add);
            layeredPossible = s = java.util.Collections.unmodifiableSet(all);
        }
        return s;
    }

    /** Turns on 1.16's biome layers for this source (1.16's terrain uses them; see the class comment). Before anything asked for its biomes. */
    public void useLayers() {
        if (layer == null) {
            layer = org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.Layers.getDefaultLayer(seed, legacyBiomeInitLayer, largeBiomes ? 6 : 4, 4);
        }
    }

    /** Whether 1.16's layers answer (see {@link #useLayers}). */
    public boolean layered() {
        return layer != null;
    }

    /** The 1.16 biome number the layers give at quart {@code x, z} (only when {@link #layered}). */
    public int legacyNumber(int x, int z) {
        return layer.area.get(x, z);
    }

    /** The biome of a 1.16 number (its 1.21.1 biome; an unknown number is the ocean, logged once, where 1.16 threw). */
    public Holder<Biome> biomeOf(int number) {
        Holder<Biome> h = byNumber.get(number);
        if (h != null) return h;
        ResourceKey<Biome> key = org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165.key(number);
        java.util.Optional<? extends Holder<Biome>> found = key == null ? java.util.Optional.empty() : getter.get(key);
        if (found.isEmpty()) {
            if (UNKNOWN.add(number)) LOG.error("Unknown biome id {} from 1.16's overworld layers (key {}); the ocean takes its place", number, key);
            found = getter.get(net.minecraft.world.level.biome.Biomes.OCEAN);
        }
        h = found.orElseThrow();
        byNumber.put(number, h);
        return h;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, net.minecraft.world.level.biome.Climate.Sampler sampler) {
        if (layer == null) return super.getNoiseBiome(x, y, z, sampler);
        return biomeOf(legacyNumber(x, z));
    }
}
