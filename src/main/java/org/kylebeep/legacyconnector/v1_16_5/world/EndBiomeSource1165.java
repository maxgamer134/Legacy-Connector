package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.MapCodec;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/**
 * Forward stage A1: 1.16's {@code TheEndBiomeSource}, as mods' mixins of it saw it: made from the biome registry and the seed, with the five biomes as
 * plain {@code Biome} fields and {@code getNoiseBiome(x, y, z)} answering one. 1.18 reshaped the class, so such a mixin (Abnormals Core: end biomes of its
 * own noise layer in place of the outer islands' biomes) moves here as a whole (mixin-targets H row). The end is generated with this source only when a mixin
 * changed it and there are other end biomes than the game's ({@link DimensionTypes1165#defaultEndGenerator}). The islands are 1.21.1's: the biome at a
 * position before the mixin is the one the game's own source gives.
 */
public class EndBiomeSource1165 extends BiomeSource {
    /** Only registered so that a source can be written: the end is saved as the layer's code dimension, and one written this way reads as the game's end. */
    public static final MapCodec<BiomeSource> CODEC = TheEndBiomeSource.CODEC.xmap(s -> s, s -> s instanceof EndBiomeSource1165 own ? own.game : (TheEndBiomeSource) s);

    private final TheEndBiomeSource game;
    // 1.16's fields, read by mixins
    private final Registry<Biome> biomes;
    private final long seed;
    private final Biome end;
    private final Biome highlands;
    private final Biome midlands;
    private final Biome islands;
    private final Biome barrens;
    /** The climate of the chunk being filled, for the game's source below {@link #getNoiseBiome(int, int, int)}. */
    private final ThreadLocal<Climate.Sampler> sampler = new ThreadLocal<>();

    public EndBiomeSource1165(Registry<Biome> biomes, long seed) {
        this.game = TheEndBiomeSource.create(biomes);
        this.biomes = biomes;
        this.seed = seed;
        this.end = biomes.getValueOrThrow(Biomes.THE_END);
        this.highlands = biomes.getValueOrThrow(Biomes.END_HIGHLANDS);
        this.midlands = biomes.getValueOrThrow(Biomes.END_MIDLANDS);
        this.islands = biomes.getValueOrThrow(Biomes.SMALL_END_ISLANDS);
        this.barrens = biomes.getValueOrThrow(Biomes.END_BARRENS);
    }

    /** 1.16's {@code getNoiseBiome(x, y, z)}. */
    public Biome getNoiseBiome(int x, int y, int z) {
        Climate.Sampler climate = sampler.get();
        return game.getNoiseBiome(x, y, z, climate != null ? climate : Biomes1165.samplerFor(this)).value();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler climate) {
        Climate.Sampler before = sampler.get();
        sampler.set(climate);
        try {
            Biome biome = getNoiseBiome(x, y, z);
            // a mod's key of a biome that is not there answers null
            return biome != null ? biomes.wrapAsHolder(biome) : game.getNoiseBiome(x, y, z, climate);
        } finally {
            if (before == null) sampler.remove();
            else sampler.set(before);
        }
    }

    /** The game's end biomes and every other end biome of the registry: which of them a mixin places is not known here, and only listed ones get their features. */
    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        Set<Holder<Biome>> all = new LinkedHashSet<>(game.possibleBiomes());
        all.addAll(others(biomes));
        return all.stream();
    }

    /** End biomes that are not the game's: by the category a mod built them with, or the game's end tag (bound once a world has loaded its tags). */
    static Set<Holder<Biome>> others(Registry<Biome> biomes) {
        Set<Holder<Biome>> out = new LinkedHashSet<>();
        biomes.listElements().forEach(h -> {
            var id = h.key().identifier();
            if (!"minecraft".equals(id.getNamespace()) && (BiomeTerrain1165.categoryOf(id) == BiomeCategory1182.THEEND || h.is(BiomeTags.IS_END))) out.add(h);
        });
        return out;
    }

    /** Whether a mod's mixin changed this class. */
    static boolean changed() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201.any(EndBiomeSource1165.class);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }
}
