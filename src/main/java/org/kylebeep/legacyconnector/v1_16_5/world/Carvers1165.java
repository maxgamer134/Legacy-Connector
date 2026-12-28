package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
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
 * </ul>
 */
public final class Carvers1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    /** The replaceable blocks of the game's carvers as 1.16 code sees and sets them. */
    private static final Map<WorldCarver<?>, Set<Block>> GAME_SETS = new ConcurrentHashMap<>();
    /** Blocks added to the game's carvers, by tag (overworld or nether carver replaceables). */
    private static final Map<Identifier, Set<Block>> ADDED = new ConcurrentHashMap<>();
    private static volatile boolean contributing;
    private static volatile boolean warnedNether;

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
        Identifier tag = (nether ? BlockTags.NETHER_CARVER_REPLACEABLES : BlockTags.OVERWORLD_CARVER_REPLACEABLES).location();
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
        for (Map.Entry<Identifier, Set<Block>> e : ADDED.entrySet()) {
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

    /** 1.16's carver for one of the game's carvers, or null (the nether cave, and carvers 1.16 did not have). */
    private static WorldCarver1165 legacy(WorldCarver<?> carver) {
        if (carver instanceof WorldCarver1165 own) return own;
        return LEGACY.computeIfAbsent(carver, c -> {
            WorldCarver1165 made;
            if (c == WorldCarver.CAVE) made = new CaveWorldCarver1165(null, 256);
            else if (c == WorldCarver.CANYON) made = new CanyonWorldCarver1165(null);
            else return NONE;
            // the replaceable blocks 1.16 code gave the game carver
            Set<Block> set = GAME_SETS.get(c);
            if (set != null) made.replaceableBlocks = set;
            return made;
        }) instanceof WorldCarver1165 w && w != NONE ? w : null;
    }

    private static final WorldCarver1165 NONE = new WorldCarver1165(null);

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
            if (!warnedNether) {
                warnedNether = true;
                LOG.warn("A 1.16 world generator carves with {}, which the layer has no 1.16 carving for: it carves nothing there",
                        BuiltInRegistries.CARVER.getKey(configured.worldCarver()));
            }
            return false;
        }
        return carver.carveStep(chunk, biomes, random, seaLevel, chunkX, chunkZ, originChunkX, originChunkZ, carvingMask, configured.config());
    }
}
