package org.kylebeep.legacyconnector.v1_16_5.world;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

/**
 * 1.16's {@code net.minecraft.data.worldgen.biome.Biomes} (class row in {@code forward/1.16.5/mc-classes.tsv}): the vanilla biomes by their 1.16
 * numeric ids ({@code TO_NAME}, {@code byId}) and the two biome objects it held ({@code PLAINS}, {@code THE_VOID}). 1.18 renamed some biomes and
 * folded the hills and "modified" variants into their base biomes; an id answers the 1.21.1 biome that took its place.
 */
public final class DataBiomes1165 {
    private DataBiomes1165() {}

    /** 1.16 numeric id to 1.16 biome name. */
    private static final String[] NAMES_1165 = new String[256];

    static {
        String[] low = {"ocean", "plains", "desert", "mountains", "forest", "taiga", "swamp", "river", "nether_wastes", "the_end", "frozen_ocean",
                "frozen_river", "snowy_tundra", "snowy_mountains", "mushroom_fields", "mushroom_field_shore", "beach", "desert_hills", "wooded_hills",
                "taiga_hills", "mountain_edge", "jungle", "jungle_hills", "jungle_edge", "deep_ocean", "stone_shore", "snowy_beach", "birch_forest",
                "birch_forest_hills", "dark_forest", "snowy_taiga", "snowy_taiga_hills", "giant_tree_taiga", "giant_tree_taiga_hills", "wooded_mountains",
                "savanna", "savanna_plateau", "badlands", "wooded_badlands_plateau", "badlands_plateau", "small_end_islands", "end_midlands",
                "end_highlands", "end_barrens", "warm_ocean", "lukewarm_ocean", "cold_ocean", "deep_warm_ocean", "deep_lukewarm_ocean", "deep_cold_ocean",
                "deep_frozen_ocean"};
        for (int i = 0; i < low.length; i++) NAMES_1165[i] = low[i];
        Object[][] high = {{127, "the_void"}, {129, "sunflower_plains"}, {130, "desert_lakes"}, {131, "gravelly_mountains"}, {132, "flower_forest"},
                {133, "taiga_mountains"}, {134, "swamp_hills"}, {140, "ice_spikes"}, {149, "modified_jungle"}, {151, "modified_jungle_edge"},
                {155, "tall_birch_forest"}, {156, "tall_birch_hills"}, {157, "dark_forest_hills"}, {158, "snowy_taiga_mountains"},
                {160, "giant_spruce_taiga"}, {161, "giant_spruce_taiga_hills"}, {162, "modified_gravelly_mountains"}, {163, "shattered_savanna"},
                {164, "shattered_savanna_plateau"}, {165, "eroded_badlands"}, {166, "modified_wooded_badlands_plateau"}, {167, "modified_badlands_plateau"},
                {168, "bamboo_jungle"}, {169, "bamboo_jungle_hills"}, {170, "soul_sand_valley"}, {171, "crimson_forest"}, {172, "warped_forest"},
                {173, "basalt_deltas"}};
        for (Object[] e : high) NAMES_1165[(Integer) e[0]] = (String) e[1];
    }

    /**
     * 1.16 biome names 1.18 renamed or folded into another biome, to the 1.21.1 biome: exactly the game's own world upgrade table (DataFixers'
     * {@code CavesAndCliffsRenames} and "Remove Deep Warm Ocean"), so a 1.16 id lands where an upgraded 1.16 world puts that biome. Every 1.16 vanilla
     * biome has a counterpart there; no name is guessed.
     */
    private static final Map<String, String> TO_121 = Map.ofEntries(
            Map.entry("mountains", "windswept_hills"), Map.entry("snowy_tundra", "snowy_plains"), Map.entry("snowy_mountains", "snowy_plains"),
            Map.entry("mushroom_field_shore", "mushroom_fields"), Map.entry("desert_hills", "desert"), Map.entry("wooded_hills", "forest"),
            Map.entry("taiga_hills", "taiga"), Map.entry("mountain_edge", "windswept_hills"), Map.entry("jungle_hills", "jungle"),
            Map.entry("jungle_edge", "sparse_jungle"), Map.entry("stone_shore", "stony_shore"), Map.entry("birch_forest_hills", "birch_forest"),
            Map.entry("snowy_taiga_hills", "snowy_taiga"), Map.entry("giant_tree_taiga", "old_growth_pine_taiga"),
            Map.entry("giant_tree_taiga_hills", "old_growth_pine_taiga"), Map.entry("wooded_mountains", "windswept_forest"),
            Map.entry("wooded_badlands_plateau", "wooded_badlands"), Map.entry("badlands_plateau", "badlands"), Map.entry("deep_warm_ocean", "warm_ocean"),
            Map.entry("desert_lakes", "desert"), Map.entry("gravelly_mountains", "windswept_gravelly_hills"), Map.entry("taiga_mountains", "taiga"),
            Map.entry("swamp_hills", "swamp"), Map.entry("modified_jungle", "jungle"), Map.entry("modified_jungle_edge", "sparse_jungle"),
            Map.entry("tall_birch_forest", "old_growth_birch_forest"), Map.entry("tall_birch_hills", "old_growth_birch_forest"),
            Map.entry("dark_forest_hills", "dark_forest"), Map.entry("snowy_taiga_mountains", "snowy_taiga"),
            Map.entry("giant_spruce_taiga", "old_growth_spruce_taiga"), Map.entry("giant_spruce_taiga_hills", "old_growth_spruce_taiga"),
            Map.entry("modified_gravelly_mountains", "windswept_gravelly_hills"), Map.entry("shattered_savanna", "windswept_savanna"),
            Map.entry("shattered_savanna_plateau", "windswept_savanna"), Map.entry("modified_wooded_badlands_plateau", "wooded_badlands"),
            Map.entry("modified_badlands_plateau", "badlands"), Map.entry("bamboo_jungle_hills", "bamboo_jungle"));

    /**
     * 1.16's {@code Biomes.TO_NAME}: numeric id to the 1.21.1 biome key that took that biome's place. A mod with biome layers adds its own biomes to it
     * (1.17.1's {@code Layer.get} read the biome of a number from it), so it can be changed.
     */
    public static final Int2ObjectMap<ResourceKey<Biome>> TO_NAME;

    static {
        Int2ObjectOpenHashMap<ResourceKey<Biome>> map = new Int2ObjectOpenHashMap<>();
        for (int i = 0; i < NAMES_1165.length; i++) {
            if (NAMES_1165[i] != null) map.put(i, key(NAMES_1165[i]));
        }
        TO_NAME = Int2ObjectMaps.synchronize(map);
    }

    /** A 1.16 vanilla biome name as the 1.21.1 biome key. */
    public static ResourceKey<Biome> key(String name1165) {
        return ResourceKey.create(Registries.BIOME, ResourceLocation.withDefaultNamespace(TO_121.getOrDefault(name1165, name1165)));
    }

    /** The game's own biome of a 1.16 number, whatever a mod has put in {@link #TO_NAME}; null for an unknown number. */
    public static ResourceKey<Biome> vanilla(int id) {
        return id < 0 || id >= NAMES_1165.length || NAMES_1165[id] == null ? null : key(NAMES_1165[id]);
    }

    /** 1.16's {@code Biomes.byId(id)}: the biome key of a 1.16 numeric id, null for an unknown id (as 1.16's map answered). */
    public static ResourceKey<Biome> byId(int id) {
        return TO_NAME.get(id);
    }

    /** 1.16's {@code Biomes.PLAINS}: the game's plains, built from its built-in registry set (null if that cannot be built). */
    public static final Biome PLAINS = biome("plains");
    /** 1.16's {@code Biomes.THE_VOID}. */
    public static final Biome THE_VOID = biome("the_void");

    /** The game's biome of a 1.16 name, built from its built-in registry set; null (with a log line) when the registry set cannot be built. */
    public static Biome biome(String name1165) {
        try {
            return WorldgenData1165.vanilla().lookupOrThrow(Registries.BIOME).getOrThrow(key(name1165)).value();
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("1.16 Biomes.{} cannot be read from the game's built-in biomes: {}", name1165, e.toString());
            return null;
        }
    }
}
