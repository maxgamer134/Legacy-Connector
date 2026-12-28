package org.kylebeep.legacyconnector.v1_16_5.world;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.Structure;

import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.slf4j.Logger;

/**
 * Forward stages A1/A2: 1.16/1.17's {@code StructureFeatures}, the game's configured structures as constants ({@code VILLAGE_PLAINS},
 * {@code RUINED_PORTAL_DESERT}, ...; {@code forward/1.17.1/mc-fields.tsv}). Since 1.18 they are data: each constant is the 1.17 configured structure of
 * the vanilla feature view ({@link StructureFeature1171#VILLAGE}, ...) that stands for the one 1.21.1 structure the constant became.
 *
 * <p>Mods add these to their biomes ({@code generation.addStructureStart(StructureFeatures.VILLAGE_PLAINS)}): since 1.18 a structure names its
 * biomes through a biome tag, so the biome joins the tag of that structure in the generated data pack, as a 1.21.1 mod adds a biome to
 * {@code #minecraft:has_structure/village_plains}. The tag is the one the game's own structure reads (from the game's worldgen bootstrap). A biome
 * added after the data pack was built (while biomes load, Forge's {@code BiomeLoadingEvent}) is not in it (logged once).
 *
 * <p>The constants carry no 1.16 configuration of their own (the village's start pool, the portal's setup): the 1.21.1 structure places with its own.
 */
public final class StructureFeatures1165 {
    private static final Logger LOG = LogUtils.getLogger();

    /** 1.16 field name -> (1.17 vanilla feature view, 1.21.1 structure id). */
    private static final Map<String, Object[]> NAMES = new LinkedHashMap<>();

    static {
        put("PILLAGER_OUTPOST", StructureFeature1171.PILLAGER_OUTPOST, "pillager_outpost");
        put("MINESHAFT", StructureFeature1171.MINESHAFT, "mineshaft");
        put("MINESHAFT_MESA", StructureFeature1171.MINESHAFT, "mineshaft_mesa");
        put("WOODLAND_MANSION", StructureFeature1171.WOODLAND_MANSION, "mansion");
        put("JUNGLE_TEMPLE", StructureFeature1171.JUNGLE_TEMPLE, "jungle_pyramid");
        put("DESERT_PYRAMID", StructureFeature1171.DESERT_PYRAMID, "desert_pyramid");
        put("IGLOO", StructureFeature1171.IGLOO, "igloo");
        put("SHIPWRECK", StructureFeature1171.SHIPWRECK, "shipwreck");
        put("SHIPWRECH_BEACHED", StructureFeature1171.SHIPWRECK, "shipwreck_beached");
        put("SWAMP_HUT", StructureFeature1171.SWAMP_HUT, "swamp_hut");
        put("STRONGHOLD", StructureFeature1171.STRONGHOLD, "stronghold");
        put("OCEAN_MONUMENT", StructureFeature1171.OCEAN_MONUMENT, "monument");
        put("OCEAN_RUIN_COLD", StructureFeature1171.OCEAN_RUIN, "ocean_ruin_cold");
        put("OCEAN_RUIN_WARM", StructureFeature1171.OCEAN_RUIN, "ocean_ruin_warm");
        put("NETHER_BRIDGE", StructureFeature1171.NETHER_BRIDGE, "fortress");
        put("NETHER_FOSSIL", StructureFeature1171.NETHER_FOSSIL, "nether_fossil");
        put("END_CITY", StructureFeature1171.END_CITY, "end_city");
        put("BURIED_TREASURE", StructureFeature1171.BURIED_TREASURE, "buried_treasure");
        put("BASTION_REMNANT", StructureFeature1171.BASTION_REMNANT, "bastion_remnant");
        put("VILLAGE_SNOVY", StructureFeature1171.VILLAGE, "village_snowy"); // 1.16.1 spelled it so
        for (String v : new String[] {"PLAINS", "DESERT", "SAVANNA", "SNOWY", "TAIGA"}) {
            put("VILLAGE_" + v, StructureFeature1171.VILLAGE, "village_" + v.toLowerCase(java.util.Locale.ROOT));
        }
        put("RUINED_PORTAL_STANDARD", StructureFeature1171.RUINED_PORTAL, "ruined_portal");
        for (String v : new String[] {"DESERT", "JUNGLE", "SWAMP", "MOUNTAIN", "OCEAN", "NETHER"}) {
            put("RUINED_PORTAL_" + v, StructureFeature1171.RUINED_PORTAL, "ruined_portal_" + v.toLowerCase(java.util.Locale.ROOT));
        }
    }

    /**
     * 1.16/1.17 {@code StructureFeatures.register(name, configuredStructure)} (private; mods reach it through a static {@code @Invoker}): what its body did,
     * {@code BuiltinRegistries.register(BuiltinRegistries.CONFIGURED_STRUCTURE_FEATURE, name, structure)}, through the layer's path for that registry (the
     * configured structure is a 1.21.1 structure); answers the structure.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredStructureFeature1171<?> register(String name, ConfiguredStructureFeature1171<?> structure) {
        return (ConfiguredStructureFeature1171<?>) org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(
                (net.minecraft.core.Registry) org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("STRUCTURES"), name, structure);
    }

    private static final Map<String, ConfiguredStructureFeature1171<?>> CACHE = new ConcurrentHashMap<>();
    private static final Map<Object, Identifier> STRUCTURE_OF = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    /** 1.21.1 structure id -> biomes mods added it to. */
    private static final Map<Identifier, Set<Identifier>> BIOMES = new LinkedHashMap<>();
    /** The same for biomes that get their id later. */
    private static final java.util.List<Map.Entry<Identifier, Supplier<Identifier>>> UNNAMED = new java.util.ArrayList<>();
    private static volatile boolean packBuilt;
    private static volatile boolean lateNoted;
    private static boolean contributing;

    private StructureFeatures1165() {
    }

    private static void put(String name, StructureFeature1171<?> feature, String structure) {
        NAMES.put(name, new Object[] {feature, Identifier.withDefaultNamespace(structure)});
    }

    /** A read of {@code StructureFeatures.NAME}. */
    public static ConfiguredStructureFeature1171<?> field(String name) {
        return CACHE.computeIfAbsent(name, StructureFeatures1165::make);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ConfiguredStructureFeature1171<?> make(String name) {
        Object[] e = NAMES.getOrDefault(name, new Object[] {StructureFeature1171.PILLAGER_OUTPOST, Identifier.withDefaultNamespace("pillager_outpost")});
        ConfiguredStructureFeature1171<?> c = new ConfiguredStructureFeature1171((StructureFeature1171<FeatureConfiguration>) e[0], NoneFeatureConfiguration.INSTANCE);
        STRUCTURE_OF.put(c, (Identifier) e[1]);
        return c;
    }

    /** The 1.21.1 structure a 1.16 constant stands for, or null for any other configured structure. */
    public static Identifier structureOf(Object configured) {
        return configured == null ? null : STRUCTURE_OF.get(configured);
    }

    /** {@code configured} is the vanilla structure {@code structure}: a mod configured a vanilla feature with one of vanilla's own configurations. */
    public static void standsFor(ConfiguredStructureFeature1171<?> configured, Identifier structure) {
        STRUCTURE_OF.put(configured, structure);
    }

    /** The 1.16 constant that stands for a vanilla 1.21.1 structure (the first constant of that structure), or null. */
    public static ConfiguredStructureFeature1171<?> constantFor(Identifier structure) {
        for (Map.Entry<String, Object[]> e : NAMES.entrySet()) {
            if (e.getValue()[1].equals(structure)) return field(e.getKey());
        }
        return null;
    }

    /** A mod added a 1.16 constant's structure to {@code biome}. */
    public static synchronized void addBiome(Identifier structure, Identifier biome) {
        if (structure == null || biome == null) return;
        if (packBuilt && !lateNoted) {
            lateNoted = true;
            LOG.warn("A 1.16 mod added a vanilla structure ({}) to biome {} after the data pack was built; such late additions are not in the"
                    + " structure's biome tag", structure, biome);
        }
        BIOMES.computeIfAbsent(structure, k -> new LinkedHashSet<>()).add(biome);
        contribute();
    }

    /** As {@link #addBiome(Identifier, Identifier)} for a biome that has no id yet (1.15 filled a biome in its constructor): it is asked when the pack is built. */
    public static synchronized void addBiome(Identifier structure, Supplier<Identifier> biome) {
        UNNAMED.add(Map.entry(structure, biome));
        contribute();
    }

    private static void contribute() {
        if (!contributing) {
            contributing = true;
            GeneratedPack.addContributor((type, out) -> {
                if (type == PackType.SERVER_DATA) files(out);
            });
        }
    }

    private static synchronized void files(Map<String, Supplier<byte[]>> out) {
        for (Map.Entry<Identifier, Supplier<Identifier>> e : UNNAMED) {
            Identifier biome = e.getValue().get();
            if (biome != null) BIOMES.computeIfAbsent(e.getKey(), k -> new LinkedHashSet<>()).add(biome);
        }
        packBuilt = true;
        HolderLookup.RegistryLookup<Structure> structures;
        try {
            structures = VanillaRegistries.createLookup().lookupOrThrow(Registries.STRUCTURE);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The game's own structures could not be built; biomes 1.16 mods added vanilla structures to keep their tags", e);
            return;
        }
        for (Map.Entry<Identifier, Set<Identifier>> e : BIOMES.entrySet()) {
            var holder = structures.get(ResourceKey.create(Registries.STRUCTURE, e.getKey()));
            if (holder.isEmpty()) continue;
            HolderSet<?> biomes = holder.get().value().biomes();
            if (!(biomes instanceof HolderSet.Named<?> named)) continue;
            Identifier tag = named.key().location();
            JsonArray values = new JsonArray();
            for (Identifier b : e.getValue()) {
                JsonObject v = new JsonObject();
                v.addProperty("id", b.toString());
                v.addProperty("required", false);
                values.add(v);
            }
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.merge("data/" + tag.getNamespace() + "/tags/worldgen/biome/" + tag.getPath() + ".json", () -> bytes, (a, b) -> merged(a, b));
        }
    }

    /** Two contributions to the same tag file: their values together. */
    private static Supplier<byte[]> merged(Supplier<byte[]> a, Supplier<byte[]> b) {
        return () -> {
            JsonObject x = com.google.gson.JsonParser.parseString(new String(a.get(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject y = com.google.gson.JsonParser.parseString(new String(b.get(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray values = x.has("values") ? x.getAsJsonArray("values") : new JsonArray();
            if (y.has("values")) values.addAll(y.getAsJsonArray("values"));
            x.add("values", values);
            return x.toString().getBytes(StandardCharsets.UTF_8);
        };
    }
}
