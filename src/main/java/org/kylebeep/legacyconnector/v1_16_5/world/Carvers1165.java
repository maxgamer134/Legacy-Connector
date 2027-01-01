package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.worldgen.Carvers;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forward stage A1: what 1.16 code asked of the game's carvers that 1.18 moved into data.
 *
 * <ul>
 * <li>{@code carver.replaceableBlocks} (1.16: a field of each carver, which mods widened with their stone): a mod's carver ({@link WorldCarver1165})
 * keeps its own; for the game's carvers 1.18 reads the blocks from the carver replaceables tags, so blocks a mod adds go into that tag (the overworld
 * one, the nether one for the nether cave) through the layer's generated data pack, the native way a 1.21.1 mod adds them.</li>
 * <li>{@code configuredCarver.isStartChunk(random, chunkX, chunkZ)} and {@code carve(chunk, biomes, random, seaLevel, chunkX, chunkZ, x, z, mask)}, asked by a
 * 1.16 mod's own chunk generator: a mod's carver answers with its 1.16 code; the game's carvers carve as 1.16's did (cave, canyon and the underwater
 * ones are 1.16's carvers on the layer's 1.16 carving, the probability is the configuration's). 1.18's own carving needs the noise generator's
 * context, which such a generator does not have.</li>
 * <li>In the land of a 1.16 generator (the layer's own carving loop, {@link GeneratorBridge1165#defaultCarvers}) the game's carvers a biome names are
 * 1.16's, with 1.16's chances ({@link #in1165}).</li>
 * </ul>
 */
public final class Carvers1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    /** The replaceable blocks of the game's carvers as 1.16 code sees and sets them. */
    private static final Map<WorldCarver<?>, Set<Block>> GAME_SETS = new ConcurrentHashMap<>();
    /** Blocks added to the game's carvers, by tag (overworld or nether carver replaceables). */
    private static final Map<ResourceLocation, Set<Block>> ADDED = new ConcurrentHashMap<>();
    private static volatile boolean contributing;
    private static volatile boolean warnedUnknown;

    private Carvers1165() {
    }

    // ---- replaceableBlocks ----------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code carver.replaceableBlocks}. */
    public static Set<Block> replaceableBlocks(WorldCarver<?> carver) {
        if (carver instanceof WorldCarver1165 own) return own.replaceableBlocks;
        return GAME_SETS.computeIfAbsent(carver, c -> new LinkedHashSet<>(defaults(c == WorldCarver.NETHER_CAVE)));
    }

    /** 1.16's {@code carver.replaceableBlocks = blocks}: blocks beyond 1.16's own for a game carver go into its replaceables tag. */
    public static void setReplaceableBlocks(WorldCarver<?> carver, Set<Block> blocks) {
        if (carver instanceof WorldCarver1165 own) {
            own.replaceableBlocks = blocks;
            return;
        }
        GAME_SETS.put(carver, blocks);
        boolean nether = carver == WorldCarver.NETHER_CAVE;
        Set<Block> base = defaults(nether);
        ResourceLocation tag = (nether ? BlockTags.NETHER_CARVER_REPLACEABLES : BlockTags.OVERWORLD_CARVER_REPLACEABLES).location();
        for (Block b : blocks) if (!base.contains(b)) ADDED.computeIfAbsent(tag, k -> ConcurrentHashMap.newKeySet()).add(b);
        contribute();
    }

    /** 1.16's replaceable blocks of its overworld carvers or its nether cave. */
    static Set<Block> defaults(boolean nether) {
        if (nether) {
            return Set.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.GRASS_BLOCK,
                    Blocks.NETHERRACK, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.NETHER_WART_BLOCK,
                    Blocks.WARPED_WART_BLOCK, Blocks.BASALT, Blocks.BLACKSTONE);
        }
        return Set.copyOf(new WorldCarver1165(null).replaceableBlocks);
    }

    private static void contribute() {
        if (contributing) return;
        synchronized (Carvers1165.class) {
            if (contributing) return;
            contributing = true;
            GeneratedPack.addContributor(Carvers1165::tags);
        }
    }

    private static void tags(PackType type, Map<String, java.util.function.Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        for (Map.Entry<ResourceLocation, Set<Block>> e : ADDED.entrySet()) {
            JsonArray values = new JsonArray();
            new java.util.TreeSet<>(e.getValue().stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).toString()).toList()).forEach(values::add);
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/tags/block/" + e.getKey().getPath() + ".json", () -> bytes);
        }
    }

    // ---- a 1.16 world generator's carving --------------------------------------------------------------------------------------------------------------

    private static final Map<WorldCarver<?>, WorldCarver1165> LEGACY = new ConcurrentHashMap<>();

    /** 1.16's carver for one of the game's carvers, or null (carvers 1.16 did not have). */
    private static WorldCarver1165 legacy(WorldCarver<?> carver) {
        if (carver instanceof WorldCarver1165 own) return own;
        return LEGACY.computeIfAbsent(carver, c -> {
            WorldCarver1165 made;
            if (c == WorldCarver.CAVE) made = new CaveWorldCarver1165(null, 256);
            else if (c == WorldCarver.CANYON) made = new CanyonWorldCarver1165(null);
            else if (c == WorldCarver.NETHER_CAVE) made = new NetherWorldCarver1165(null);
            else return NONE;
            // the replaceable blocks 1.16 code gave the game carver
            Set<Block> set = GAME_SETS.get(c);
            if (set != null) made.replaceableBlocks = set;
            return made;
        }) instanceof WorldCarver1165 w && w != NONE ? w : null;
    }

    private static final WorldCarver1165 NONE = new WorldCarver1165(null);

    /** One of the game's carvers with a chance. */
    private record Chance(WorldCarver<?> game, float probability) {}

    /** The game's carvers with a chance, on 1.16's code. */
    private static final Map<Chance, ConfiguredWorldCarver<?>> IN_1165 = new ConcurrentHashMap<>();

    /**
     * What a biome's carvers were in 1.16: for the game's cave, canyon and nether cave 1.16's code and chance (1.18 made them start more or less often,
     * at other heights, wider), in the order the biome lists them; the second overworld cave of 1.18 ({@code cave_extra_underground}, which 1.21.1's
     * biomes and the layer's defaults list between the two) was not there. A carver from a 1.16 jar's own file (also the ocean's cave the layer brings) is
     * the game's of that time with the file's chance. Any other carver stays as it is.
     */
    static List<ConfiguredWorldCarver<?>> in1165(Iterable<Holder<ConfiguredWorldCarver<?>>> carvers) {
        List<ConfiguredWorldCarver<?>> out = new ArrayList<>();
        for (Holder<ConfiguredWorldCarver<?>> holder : carvers) {
            ResourceKey<ConfiguredWorldCarver<?>> key = holder.unwrapKey().orElse(null);
            if (key == Carvers.CAVE_EXTRA_UNDERGROUND) continue;
            ConfiguredWorldCarver<?> value = holder.value();
            Chance chance = ofAFile(value) ? new Chance(value.worldCarver(), value.config().probability)
                    : key == Carvers.CAVE ? new Chance(WorldCarver.CAVE, 0.14285715F) : key == Carvers.CANYON ? new Chance(WorldCarver.CANYON, 0.02F)
                    : key == Carvers.NETHER_CAVE ? new Chance(WorldCarver.NETHER_CAVE, 0.2F) : null;
            out.add(chance == null ? value : IN_1165.computeIfAbsent(chance, c -> new ConfiguredWorldCarver<>(legacy(c.game()),
                    new CarverConfiguration(c.probability(), ConstantHeight.of(VerticalAnchor.absolute(0)), ConstantFloat.of(1.0F), VerticalAnchor.absolute(0),
                            CarverDebugSettings.DEFAULT, HolderSet.direct()))));
        }
        return out;
    }

    /**
     * Whether it is one of the game's carvers as a 1.16 file described it (such a file says the chance only): the loader marks what it converted
     * ({@code Worldgen1165.carver}). An underwater carver has no mark: it stays what the loader made of it.
     */
    private static boolean ofAFile(ConfiguredWorldCarver<?> carver) {
        WorldCarver<?> game = carver.worldCarver();
        return (game == WorldCarver.CAVE || game == WorldCarver.CANYON || game == WorldCarver.NETHER_CAVE)
                && carver.config().debugSettings.getBarrierState().is(Blocks.STRUCTURE_VOID);
    }

    /** 1.16's {@code configuredCarver.isStartChunk(random, chunkX, chunkZ)}. */
    public static boolean isStartChunk(ConfiguredWorldCarver<?> configured, Random random, int chunkX, int chunkZ) {
        if (configured.worldCarver() instanceof WorldCarver1165 own) return own.isStartChunk(random, chunkX, chunkZ, configured.config());
        // every carver of the game started with its probability in 1.16
        return random.nextFloat() <= configured.config().probability;
    }

    /** 1.14.4's {@code configuredCarver.carve(chunk, random, seaLevel, chunkX, chunkZ, x, z, carvingMask)}. */
    public static boolean carve(ConfiguredWorldCarver<?> configured, ChunkAccess chunk, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask) {
        return carve(configured, chunk, WorldCarver1165.biomesOf(chunk), random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask);
    }

    /** 1.16's {@code configuredCarver.carve(chunk, biomes, random, seaLevel, chunkX, chunkZ, x, z, carvingMask)}. */
    public static boolean carve(ConfiguredWorldCarver<?> configured, ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel,
            int chunkX, int chunkZ, int originChunkX, int originChunkZ, BitSet carvingMask) {
        WorldCarver1165 carver = legacy(configured.worldCarver());
        if (carver == null) {
            if (!warnedUnknown) {
                warnedUnknown = true;
                LOG.warn("A 1.16 world generator carves with {}, which the layer has no 1.16 carving for: it carves nothing there",
                        BuiltInRegistries.CARVER.getKey(configured.worldCarver()));
            }
            return false;
        }
        return carver.carveStep(chunk, biomes, random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask, configured.config());
    }
}
