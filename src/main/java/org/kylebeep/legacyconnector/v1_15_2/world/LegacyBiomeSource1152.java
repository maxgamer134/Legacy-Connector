package org.kylebeep.legacyconnector.v1_15_2.world;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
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

    protected LegacyBiomeSource1152(Set<Biome> biomes) {
        this.possibleBiomes = new HashSet<>(biomes);
        this.told = true;
    }

    /** 1.14.4's constructor: the source did not say which biomes it has ({@link #sampled}). */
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
        return getBiome(x << 2, z << 2);
    }

    /** 1.14.4's question for a block column. (A source writes one of the three questions: a 1.15 one is asked by cell here.) */
    public Biome getBiome(int x, int z) {
        return getNoiseBiome(x >> 2, 16, z >> 2);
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
        Set<Biome> all = new LinkedHashSet<>(possibleBiomes);
        if (!told || moreThanTold()) all.addAll(sampled());
        return all.stream().filter(Objects::nonNull).map(Biomes1165::holder).distinct();
    }

    /** Whether the set given to the constructor may lack biomes the source answers (a mod's subclass of a game source, which fixes its own set). */
    protected boolean moreThanTold() {
        return false;
    }

    private static final int SAMPLES = 32;
    private static final int STEP = 32;

    /**
     * The biomes of a source that never named them (1.14.4 only asked whether a structure could start). 1.21.1 decorates a chunk and starts structures only
     * for the biomes a source names, so they are looked for: those of the cells of a grid of 128 blocks around the origin, and, as a rare biome can be missed
     * there, every biome of the mods those belong to.
     */
    private Collection<Biome> sampled() {
        Set<Biome> found = new LinkedHashSet<>();
        try {
            for (int i = -SAMPLES; i < SAMPLES; i++) {
                for (int k = -SAMPLES; k < SAMPLES; k++) {
                    Biome biome = getNoiseBiome(i * STEP, 16, k * STEP);
                    if (biome != null) found.add(Biomes1165.holder(biome).value());
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/1.14.4").error("The biome source {} failed when asked for its biomes", getClass().getName(), e);
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return found;
        Registry<Biome> registry = server.registryAccess().lookupOrThrow(Registries.BIOME);
        Set<String> mods = new HashSet<>();
        for (Biome biome : found) {
            var id = registry.getKey(biome);
            if (id != null && !id.getNamespace().equals("minecraft")) mods.add(id.getNamespace());
        }
        List<Biome> out = new ArrayList<>(found);
        for (var entry : registry.entrySet()) if (mods.contains(entry.getKey().identifier().getNamespace()) && !found.contains(entry.getValue())) out.add(entry.getValue());
        return out;
    }

    /** Never written: the dimension's file names the mod's dimension ({@code CodeDimensionGenerator}), not its source. */
    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return MapCodec.unit(this);
    }
}
