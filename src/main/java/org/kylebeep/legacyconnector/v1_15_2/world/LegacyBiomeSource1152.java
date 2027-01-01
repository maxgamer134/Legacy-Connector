package org.kylebeep.legacyconnector.v1_15_2.world;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FeatureSorter;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;
import org.slf4j.LoggerFactory;

/**
 * The super class of a biome source a 1.15 or 1.14 mod makes ({@code extends BiomeProvider}, {@code super(Set<Biome>)} or 1.14's {@code super()};
 * {@code SuperStandIn1165Pass} puts it between): the mod answers biomes, the game asks for their registered holders. 1.15 asked
 * {@code getNoiseBiome(x, y, z)} of a cell of 4x4x4 blocks; 1.14.4 asked {@code getNoiseBiome(x, z)} of such a cell and {@code getBiome(x, z)} of a block
 * column. Each form here answers with the next older one, so whichever the mod wrote is asked.
 */
public abstract class LegacyBiomeSource1152 extends BiomeSource {
    protected final Set<Biome> possibleBiomes;
    private final boolean told;
    /** A 1.13 source: it answers squares of cells ({@link #func_201535_a}) and block columns ({@link #func_180300_a}), which 1.14 renamed and reshaped. */
    private final boolean squares = writes("func_201535_a", int.class, int.class, int.class, int.class);
    private final boolean columns = writes("func_180300_a", BlockPos.class, Biome.class);

    private boolean writes(String name, Class<?>... parameters) {
        for (Class<?> c = getClass(); c != null && c != LegacyBiomeSource1152.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, parameters)) return true;
        }
        return false;
    }

    /** 1.13's {@code getBiomes(x, z, width, depth)}: the biomes of a square of cells of 4x4 blocks, row by row. */
    public Biome[] func_201535_a(int x, int z, int width, int depth) {
        Biome[] out = new Biome[width * depth];
        for (int dz = 0; dz < depth; dz++) for (int dx = 0; dx < width; dx++) out[dz * width + dx] = getNoiseBiome(x + dx, z + dz);
        return out;
    }

    /** 1.13's {@code getBiome(pos, otherwise)}: the biome of a block column. */
    public Biome func_180300_a(BlockPos pos, Biome otherwise) {
        Biome biome = getBiome(pos.getX(), pos.getZ());
        return biome == null ? otherwise : biome;
    }

    protected LegacyBiomeSource1152(Set<Biome> biomes) {
        this.possibleBiomes = new HashSet<>(biomes);
        this.told = true;
    }

    /** 1.14.4's constructor: the source did not say which biomes it has ({@link #withEveryBiome}). */
    protected LegacyBiomeSource1152() {
        this.possibleBiomes = new HashSet<>();
        this.told = false;
    }

    /** 1.15's question: the biome of a cell of 4x4x4 blocks. */
    public Biome getNoiseBiome(int x, int y, int z) {
        return getNoiseBiome(x, z);
    }

    /** 1.14.4's question for a cell of 4x4 blocks. */
    public Biome getNoiseBiome(int x, int z) {
        return squares ? func_201535_a(x, z, 1, 1)[0] : getBiome(x << 2, z << 2);
    }

    /** 1.14.4's question for a block column. (A source writes one of the three questions: a 1.15 one is asked by cell here.) */
    public Biome getBiome(int x, int z) {
        return columns ? func_180300_a(new BlockPos(x, 0, z), null) : getNoiseBiome(x >> 2, 16, z >> 2);
    }

    public Biome getBiome(BlockPos pos) {
        return getBiome(pos.getX(), pos.getZ());
    }

    // ------------------------------------------------------------------ 1.14.4's other questions (a mod's source writes them all, as they were abstract)

    public Biome[] getBiomeBlock(int x, int z, int width, int depth) {
        return getBiomeBlock(x, z, width, depth, true);
    }

    public Biome[] getBiomeBlock(int x, int z, int width, int depth, boolean cached) {
        Biome[] out = new Biome[width * depth];
        for (int dz = 0; dz < depth; dz++) for (int dx = 0; dx < width; dx++) out[dz * width + dx] = getBiome(x + dx, z + dz);
        return out;
    }

    public Set<Biome> getBiomesWithin(int x, int z, int radius) {
        Set<Biome> out = new LinkedHashSet<>();
        for (int cz = z - radius >> 2; cz <= z + radius >> 2; cz++) for (int cx = x - radius >> 2; cx <= x + radius >> 2; cx++) out.add(getNoiseBiome(cx, 16, cz));
        return out;
    }

    public boolean containsOnly(int x, int z, int radius, List<Biome> allowed) {
        return allowed.containsAll(getBiomesWithin(x, z, radius));
    }

    /** One of the cells in the square that has a wanted biome, each as likely, or null. */
    public BlockPos findBiome(int x, int z, int radius, List<Biome> wanted, Random random) {
        BlockPos found = null;
        int seen = 0;
        for (int cz = z - radius >> 2; cz <= z + radius >> 2; cz++) {
            for (int cx = x - radius >> 2; cx <= x + radius >> 2; cx++) {
                if (wanted.contains(getNoiseBiome(cx, 16, cz)) && random.nextInt(++seen) == 0) found = new BlockPos(cx << 2, 0, cz << 2);
            }
        }
        return found;
    }

    /** The height the end's terrain takes from its biome source (0 elsewhere). */
    public float getHeightValue(int x, int z) {
        return 0.0F;
    }

    // ------------------------------------------------------------------ 1.21.1

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return Biomes1165.holder(getNoiseBiome(x, y, z));
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        // the mod's set is in another order at every start (a biome hashes by identity)
        Set<Holder<Biome>> named = org.kylebeep.legacyconnector.core.worldgen.PossibleBiomes.with(List.of(),
                possibleBiomes.stream().filter(Objects::nonNull).map(Biomes1165::holder).toList());
        return told && !moreThanTold() ? named.stream() : withEveryBiome(named).stream();
    }

    /** Whether the set given to the constructor may lack biomes the source answers (a mod's subclass of a game source, which fixes its own set). */
    protected boolean moreThanTold() {
        return false;
    }

    /**
     * The biomes of a source that never named them, or named fewer than it answers. 1.21.1 decorates a chunk and starts structures only for the biomes a
     * source names, where 1.14 and 1.15 decorated whatever biome a chunk had. Only the mod's code knows what it answers, and a rare biome is missed by asking
     * for some cells, so every biome there is gets named. That adds nothing to the land: the game looks at the biomes a chunk really has.
     */
    static Set<Holder<Biome>> withEveryBiome(Collection<Holder<Biome>> named) {
        return together(named, Biomes1152.registry().holders().map(h -> (Holder<Biome>) h).toList());
    }

    /**
     * {@code named}, then the others. The game puts the features of all biomes a source names in one order and stops when two biomes contradict each other, so
     * another biome that contradicts those before it is left out, and the log names it.
     */
    static Set<Holder<Biome>> together(Collection<Holder<Biome>> named, List<Holder<Biome>> others) {
        Set<Holder<Biome>> all = new LinkedHashSet<>(named);
        Set<Biome> values = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Holder<Biome> h : named) values.add(h.value());
        List<Holder<Biome>> more = new ArrayList<>();
        for (Holder<Biome> h : others) if (values.add(h.value())) more.add(h);
        all.addAll(more);
        if (inOneOrder(all)) return all;
        all = new LinkedHashSet<>(named);
        List<String> left = new ArrayList<>();
        for (Holder<Biome> h : more) {
            all.add(h);
            if (inOneOrder(all)) continue;
            all.remove(h);
            left.add(h.unwrapKey().map(k -> k.location().toString()).orElse("a biome without a name"));
        }
        LoggerFactory.getLogger("LegacyConnector/1.15.2").warn("The features of {} biome(s) contradict the order of the others; where a 1.14 or 1.15 mod's world has them, "
                + "they get no trees, plants or ores: {}", left.size(), left);
        return all;
    }

    private static boolean inOneOrder(Set<Holder<Biome>> biomes) {
        try {
            FeatureSorter.buildFeaturesPerStep(List.copyOf(biomes), h -> h.value().getGenerationSettings().features(), true);
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** Never written: the dimension's file names the mod's dimension ({@code CodeDimensionGenerator}), not its source. */
    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return MapCodec.unit(this);
    }
}
