package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy mod biomes as modern biomes. Each gets a generated biome definition: its own climate and colours, the
 * features of the closest vanilla biome (ores, caves, vegetation) and the {@code legacyconnector:legacy_biome} feature, which
 * applies the legacy surface blocks (topBlock/fillerBlock) and runs the biome's own legacy decorator.
 */
public final class LegacyBiomes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    /** Decoration step "vegetal_decoration". */
    private static final int VEGETAL_DECORATION = 9;
    private static volatile Map<ResourceLocation, BiomeGenBase> byId = Map.of();
    /** The mods' biomes in the place of vanilla ones, by the modern biome they generate as. */
    private static volatile Map<ResourceLocation, BiomeGenBase> replaced = Map.of();
    private static boolean hooked;
    /** Chunks the legacy biome decoration ran in (diagnostics). */
    public static final java.util.concurrent.atomic.AtomicInteger DECORATED = new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.concurrent.atomic.AtomicInteger SKIPPED_LOGGED = new java.util.concurrent.atomic.AtomicInteger();

    private LegacyBiomes() {}

    /** Mod biomes with a modern id, refreshed when data is generated. */
    public static synchronized List<BiomeGenBase> modBiomes() {
        return scan(new ArrayList<>());
    }

    /** {@link #modBiomes} and the mods' biomes outside the global list (those of a mod's own per dimension biome array). */
    public static synchronized List<BiomeGenBase> allModBiomes() {
        List<BiomeGenBase> unlisted = new ArrayList<>();
        List<BiomeGenBase> out = new ArrayList<>(scan(unlisted));
        out.addAll(unlisted);
        return out;
    }

    /** The mod biomes registered by now, in their data pack form (LateBiomes). */
    public static Map<ResourceLocation, Supplier<JsonObject>> registered() {
        Map<ResourceLocation, Supplier<JsonObject>> out = new java.util.LinkedHashMap<>();
        for (BiomeGenBase b : allModBiomes()) out.putIfAbsent(b.mcc$modernId(), () -> biomeJson(b));
        return out;
    }

    private static List<BiomeGenBase> scan(List<BiomeGenBase> unlisted) {
        List<BiomeGenBase> out = new ArrayList<>();
        Map<ResourceLocation, BiomeGenBase> map = new HashMap<>();
        for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
            if (b == null || !b.mcc$isModBiome()) continue;
            if (map.putIfAbsent(b.mcc$modernId(), b) == null) {
                out.add(b);
                // the name maps and JourneyMap show: Biome.getName() is the translation key biome.<namespace>.<path>
                var id = b.mcc$modernId();
                LegacyLang.biomeName(id.getNamespace(), id.getPath(), b.biomeName);
            }
        }
        for (BiomeGenBase b : BiomeGenBase.mcc$unlistedBiomes()) {
            var id = b.mcc$modernId();
            if (map.putIfAbsent(id, b) == null) {
                unlisted.add(b);
                LegacyLang.biomeName(id.getNamespace(), id.getPath(), b.biomeName);
            }
        }
        byId = map;
        replaced = findReplaced();
        if (!hooked) {
            hooked = true;
            LegacyBiomeFeature.addHook(LegacyBiomes::decorate);
            LegacyBiomeFeature.addVanillaHook(LegacyBiomes::decorateReplaced);
            org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.addSource(FLOWERS);
            WorldGenBridge.hook();
        }
        return out;
    }

    /** Whether the chunk is decorated as a legacy biome (by the biome at its centre, as {@link #decorate} picks it). */
    static boolean isLegacyChunk(WorldGenLevel level, int chunkX, int chunkZ) {
        if (byId.isEmpty() && replaced.isEmpty()) return false;
        BlockPos center = new BlockPos((chunkX << 4) + 8, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, (chunkX << 4) + 8, (chunkZ << 4) + 8), (chunkZ << 4) + 8);
        return level.getBiome(center).unwrapKey().map(k -> byModernId(k.location()) != null || replaced.containsKey(k.location())).orElse(false);
    }

    /**
     * The mods' biomes that took a vanilla biome's place, by its modern id. Where several legacy biomes generate as one modern biome (Forest and Forest
     * Hills), the main one decides. Not the Nether's: 1.7.10's chunk provider there never asked the biome to decorate.
     */
    static Map<ResourceLocation, BiomeGenBase> findReplaced() {
        Map<ResourceLocation, BiomeGenBase> out = new java.util.LinkedHashMap<>();
        for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
            if (b == null || b.biomeID == 8 || !b.mcc$replacesVanilla()) continue;
            ResourceLocation id = LegacyEntitySpawns.modernBiome(b);
            if (id != null && id.getNamespace().equals("minecraft") && LegacyEntitySpawns.legacyBiome(id) == b) out.put(id, b);
        }
        return out;
    }

    /**
     * A vanilla biome a mod replaced stays the modern biome and gets the mod's decorator as one more feature. A biome built around the game's own has the
     * game decorate first, which the modern biome does; one that is all the mod's grows its trees and grass itself, so the modern ones are taken out.
     */
    public static void contributeReplaced(Map<String, Supplier<byte[]>> out) {
        findReplaced().forEach((id, b) -> {
            String file = "data/legacyconnector/neoforge/biome_modifier/vanilla_biome/" + id.getPath();
            JsonObject add = new JsonObject();
            add.addProperty("type", "neoforge:add_features");
            add.addProperty("biomes", id.toString());
            add.addProperty("features", "legacyconnector:legacy_vanilla_biome");
            add.addProperty("step", "vegetal_decoration");
            byte[] bytes = GSON.toJson(add).getBytes(StandardCharsets.UTF_8);
            out.put(file + ".json", () -> bytes);
            JsonArray gone = new JsonArray();
            boolean around = b.mcc$gameBiomeWithin() != null;
            // the game's decorator made the trees of every biome but the roofed forest, whose biome class did: a mod's biome around it brings its own
            if (!around || b.biomeID == 29 && ownTrees(b)) {
                JsonArray steps = template(id.getPath()).getAsJsonArray("features");
                if (steps != null && steps.size() > VEGETAL_DECORATION) {
                    for (JsonElement f : steps.get(VEGETAL_DECORATION).getAsJsonArray()) {
                        String feature = f.isJsonPrimitive() ? f.getAsString() : "";
                        if (isTrees(feature) || !around && isGrass(feature)) gone.add(feature);
                    }
                }
            }
            if (!gone.isEmpty()) {
                JsonObject remove = new JsonObject();
                remove.addProperty("type", "neoforge:remove_features");
                remove.addProperty("biomes", id.toString());
                remove.add("features", gone);
                remove.addProperty("steps", "vegetal_decoration");
                byte[] removed = GSON.toJson(remove).getBytes(StandardCharsets.UTF_8);
                out.put(file + "_without_trees.json", () -> removed);
            }
            LOG.info("{} is decorated by {} of {} as well{}", id, b.getClass().getSimpleName(), b.mcc$owner, gone.isEmpty() ? "" : ", in place of " + gone);
        });
    }

    private static boolean isTrees(String feature) {
        return feature.contains("tree") || feature.endsWith(":dark_forest_vegetation") || feature.endsWith(":birch_tall");
    }

    /** Grass, ferns and what else of the ground cover the mod's biome makes itself; not the sea's grass, which 1.7.10 did not have. */
    static boolean isGrass(String feature) {
        return feature.contains("patch_grass") || feature.contains("patch_tall_grass") || feature.contains("fern") || feature.contains("bamboo")
                || feature.endsWith(":vines");
    }

    /** Whether the biome picks other trees than the game's biome it was built around. */
    private static boolean ownTrees(BiomeGenBase b) {
        BiomeGenBase game = b.mcc$gameBiomeWithin();
        try {
            for (int seed = 0; seed < 64; seed++) {
                var mine = b.getRandomWorldGenForTrees(new Random(seed));
                var its = game.getRandomWorldGenForTrees(new Random(seed));
                if ((mine == null ? null : mine.getClass()) != (its == null ? null : its.getClass())) return true;
            }
        } catch (RuntimeException | LinkageError e) {
            // cannot tell: the modern trees stay
        }
        return false;
    }

    public static BiomeGenBase byModernId(ResourceLocation id) {
        return byId.get(id);
    }

    // ------------------------------------------------------------------ data generation

    private static boolean biomeClassesInitialized;

    /**
     * A mod may create its biomes in the static initializer of a biome class that only the world's chunk manager touches (Tropicraft's
     * {@code BiomeGenTropicraft}): until a world is made they do not exist, so no modern biome would be generated for them and the dimension would fall
     * back to plains. Biome classes of the mods are initialized once, before the biome data is written.
     */
    private static synchronized void initializeModBiomeClasses() {
        if (biomeClassesInitialized) return;
        biomeClassesInitialized = true;
        initializeBiomeClasses(org.kylebeep.legacyconnector.core.LegacyMods.all());
    }

    /** Each class with the mod active whose jar it is of, wherever it was moved to: the modules of the mods' jars, of their main classes, and the shared library. */
    static void initializeBiomeClasses(Iterable<LegacyModRecord> mods) {
        java.util.Set<Module> modules = new java.util.LinkedHashSet<>();
        for (var record : mods) if (biomeMod(record)) modules.add(record.mainClass.getModule()); // first and in this order, as ever: the biomes' numbers depend on it
        for (var record : mods) if (biomeMod(record)) modules.add(record.module());
        for (Module module : List.copyOf(modules)) modules.addAll(org.kylebeep.legacyconnector.core.MovedClasses.modules(module.getLayer()));
        for (Module module : modules) {
            if (module.getLayer() == null) continue;
            try {
                for (String name : biomeClassNames(module)) initializeBiomeClass(module, name, mods);
            } catch (Exception | LinkageError e) {
                LOG.warn("Could not scan {} for biome classes: {}", module.getName(), e.toString());
            }
        }
    }

    private static boolean biomeMod(LegacyModRecord record) {
        return record.mainClass != null && org.kylebeep.legacyconnector.core.LegacyMods.family(record.version).equals("1.7.10");
    }

    private static List<String> biomeClassNames(Module module) throws java.io.IOException {
        var ref = module.getLayer().configuration().findModule(module.getName()).map(r -> r.reference()).orElse(null);
        if (ref == null || ref.location().isEmpty()) return List.of();
        // the module reference lists nothing for a union file system: the translated jar's own path is in the location ("union:/<path>.jar%23<n>!/")
        String loc = ref.location().get().toString();
        int end = loc.startsWith("file:/") && loc.endsWith(".jar") ? loc.length() - 4 : loc.startsWith("union:/") ? loc.indexOf(".jar%23") : -1;
        if (end < 0) return List.of();
        // a "union:" address has its drive letter after a slash on Windows, elsewhere the path itself begins with one: only a drive letter loses the leading slash (it was stripped on
        // every system, so on Linux and macOS the path was relative and no mod's biome classes were scanned)
        String path = java.net.URLDecoder.decode(loc.substring(loc.indexOf(':') + 1, end + 4), StandardCharsets.UTF_8);
        if (path.matches("^/[A-Za-z]:[/\\\\].*")) path = path.substring(1);
        List<String> out = new ArrayList<>();
        try (var zip = new java.util.zip.ZipFile(path)) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                String n = entries.nextElement().getName();
                if (n.endsWith(".class") && n.contains("Biome") && !n.contains("$")) out.add(n.substring(0, n.length() - 6).replace('/', '.'));
            }
        }
        return out;
    }

    private static void initializeBiomeClass(Module module, String name, Iterable<LegacyModRecord> mods) {
        try {
            Class<?> type = Class.forName(name, false, module.getClassLoader());
            if (!BiomeGenBase.class.isAssignableFrom(type) || type == BiomeGenBase.class) return;
            LegacyModRecord owner = null, former = null;
            for (var record : mods) {
                if (!biomeMod(record)) continue;
                if (owner == null && record.holds(type)) owner = record;
                if (former == null && record.mainClass.getModule() == type.getModule()) former = record;
            }
            if (owner == null) owner = former;
            if (owner == null) return;
            String before = former == null ? "legacyconnector" : former.modernId;
            // with the mod active, as during its own init, when it would have run these initializers itself
            org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.runAs(owner, () -> {
                try {
                    BiomeGenBase.mcc$initialize(type, before);
                } catch (Throwable t) {
                    LOG.debug("Biome class {} did not initialize: {}", name, t.toString());
                }
            });
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            LOG.debug("Biome class {} did not load: {}", name, e.toString());
        }
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        initializeModBiomeClasses();
        int n = 0;
        for (BiomeGenBase b : allModBiomes()) {
            if (org.kylebeep.legacyconnector.core.worldgen.LateBiomes.isLate(b.mcc$modernId())) continue; // its mod makes it again with its world
            try {
                JsonObject json = biomeJson(b);
                ResourceLocation id = b.mcc$modernId();
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/worldgen/biome/" + id.getPath() + ".json", () -> bytes);
                n++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not generate biome {}: {}", b, e.toString());
            }
        }
        if (n > 0) LOG.info("Generated {} legacy biome(s)", n);
        contributeTags(out);
    }

    /**
     * Vanilla structures, mob spawns and biome modifiers are keyed by biome tags ({@code #minecraft:has_structure/village_plains},
     * {@code #minecraft:is_overworld}, ...): a legacy biome joins every tag that contains the vanilla biome it is modelled on.
     */
    private static void contributeTags(Map<String, Supplier<byte[]>> out) {
        Map<String, String> templates = new java.util.LinkedHashMap<>();
        for (BiomeGenBase b : modBiomes()) {
            if (org.kylebeep.legacyconnector.core.worldgen.LateBiomes.isLate(b.mcc$modernId())) continue;
            // A biome in no BiomeManager list never generated in a default overworld (it belongs to a mod dimension, like one built on the
            // plains template for it): it joins no vanilla or common tag, or the overworld's mob spawns, ores and structures that key on
            // those tags would apply in the dimension too.
            if (inBiomeManagerList(b) || LegacyBiomeClimate.placedOtherwise(b)) templates.put(b.mcc$modernId().toString(), "minecraft:" + templateFor(b));
        }
        contributeTags(out, templates);
        java.util.Set<String> villages = new java.util.TreeSet<>();
        for (BiomeGenBase b : legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage.villageSpawnBiomes) {
            var id = LegacyEntitySpawns.modernBiome(b);
            if (id != null) villages.add(id.toString());
        }
        org.kylebeep.legacyconnector.core.worldgen.VillageBiomes.contribute(out, templates, villages, List.of("minecraft:plains", "minecraft:desert", "minecraft:savanna"));
    }

    /**
     * Biome tags for legacy biomes of any version: each modern biome id joins the tags of its vanilla template ({@code minecraft:plains}), except the ones
     * that say where villages are ({@code VillageBiomes}).
     */
    public static void contributeTags(Map<String, Supplier<byte[]>> out, Map<String, String> templateOf) {
        boolean cache = org.kylebeep.legacyconnector.core.LegacyConfig.perfBiomeJarCache();
        List<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>> keys = cache ? TAG_KEYS : null;
        if (keys == null) keys = biomeTagKeys();
        if (cache) TAG_KEYS = keys;
        // the members of the vanilla and NeoForge biome tags come from their jars, the same for the whole session
        Map<String, java.util.Set<String>> memberCache = cache ? TAG_MEMBERS : new HashMap<>();
        Map<String, List<String>> membership = new HashMap<>();
        for (var biome : templateOf.entrySet()) {
            String template = biome.getValue();
            for (var key : keys) {
                if (org.kylebeep.legacyconnector.core.worldgen.VillageBiomes.decides(key.location().getPath())) continue;
                java.util.Set<String> members;
                synchronized (memberCache) {
                    members = resolveTag(key.location(), memberCache, new java.util.HashSet<>());
                }
                if (!members.contains(template)) continue;
                membership.computeIfAbsent("data/" + key.location().getNamespace() + "/tags/worldgen/biome/" + key.location().getPath() + ".json", k -> new ArrayList<>())
                        .add(biome.getKey());
            }
        }
        writeTags(out, membership);
    }

    private static boolean inBiomeManagerList(BiomeGenBase b) {
        try {
            if (org.kylebeep.legacyconnector.v1_6_4.bridge.TypeBiomes.inAnyType(b)) return true;
            for (legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.BiomeType type : legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.BiomeType.values()) {
                for (var e : legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.getBiomes(type)) if (e.biome == b) return true;
            }
        } catch (RuntimeException | LinkageError e) {
            return true; // cannot tell: keep the tags
        }
        return false;
    }

    /** Session caches of what {@link #contributeTags} and {@link #template} read from the game's jars ({@code perf.biomeJarCache}). */
    private static volatile List<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>> TAG_KEYS;
    private static final Map<String, java.util.Set<String>> TAG_MEMBERS = new HashMap<>();
    private static final Map<String, JsonObject> TEMPLATES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The biome tag constants of {@code BiomeTags} and NeoForge's {@code Tags.Biomes}. */
    private static List<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>> biomeTagKeys() {
        List<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>> keys = new ArrayList<>();
        for (Class<?> holder : new Class<?>[] {net.minecraft.tags.BiomeTags.class, net.neoforged.neoforge.common.Tags.Biomes.class}) {
            for (var f : Declared.publicFields(holder)) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !net.minecraft.tags.TagKey.class.isAssignableFrom(f.getType())) continue;
                try {
                    @SuppressWarnings("unchecked")
                    var key = (net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>) f.get(null);
                    if (key.registry().equals(net.minecraft.core.registries.Registries.BIOME)) keys.add(key);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // not a readable constant
                }
            }
        }
        return List.copyOf(keys);
    }

    private static void writeTags(Map<String, Supplier<byte[]>> out, Map<String, List<String>> membership) {
        for (var e : membership.entrySet()) {
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            json.add("values", values);
            byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
            out.put(e.getKey(), () -> bytes);
        }
        if (!membership.isEmpty()) LOG.info("Legacy biomes joined {} biome tag(s)", membership.size());
    }

    /** The biome ids a data-pack biome tag contains (nested tags resolved), read from the vanilla and NeoForge jars. */
    private static java.util.Set<String> resolveTag(ResourceLocation tag, Map<String, java.util.Set<String>> cache, java.util.Set<String> visiting) {
        String id = tag.toString();
        var cached = cache.get(id);
        if (cached != null) return cached;
        java.util.Set<String> members = new java.util.HashSet<>();
        if (!visiting.add(id)) return members;
        String path = "data/" + tag.getNamespace() + "/tags/worldgen/biome/" + tag.getPath() + ".json";
        for (ClassLoader cl : new ClassLoader[] {net.minecraft.world.level.biome.Biome.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
            if (cl == null) continue;
            try (InputStream in = cl.getResourceAsStream(path)) {
                if (in == null) continue;
                JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement v : json.getAsJsonArray("values")) {
                    String value = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                    if (value.startsWith("#")) members.addAll(resolveTag(ResourceLocation.parse(value.substring(1)), cache, visiting));
                    else members.add(value);
                }
            } catch (Exception ignored) {
                // try the next loader
            }
        }
        cache.put(id, members);
        return members;
    }

    private static JsonObject biomeJson(BiomeGenBase b) {
        JsonObject json = template(templateFor(b));
        json.addProperty("temperature", b.temperature);
        json.addProperty("downfall", Math.max(0.0F, Math.min(1.0F, b.rainfall)));
        // how many animals a new chunk gets; the template's own rate is what the default stands for
        try {
            float chance = b.getSpawningChance();
            if (chance != 0.1F) json.addProperty("creature_spawn_probability", Math.max(0.0F, Math.min(0.9999999F, chance)));
        } catch (RuntimeException | LinkageError e) {
            // the template's
        }
        json.addProperty("has_precipitation", b.getEnableSnow() || b.canSpawnLightningBolt());
        applySpawnLists(json, b);
        JsonObject effects = json.getAsJsonObject("effects");
        if (effects == null) {
            effects = new JsonObject();
            json.add("effects", effects);
        }
        colours(effects, b);
        effects.addProperty("water_color", waterColor(safeColor(b::getWaterColorMultiplier, b.waterColorMultiplier)));
        effects.addProperty("sky_color", safeColor(() -> b.getSkyColorByTemp(b.temperature), 0x78A7FF) & 0xFFFFFF);
        JsonArray steps = json.getAsJsonArray("features");
        if (steps == null) {
            steps = new JsonArray();
            json.add("features", steps);
        }
        while (steps.size() <= VEGETAL_DECORATION) steps.add(new JsonArray());
        // Trees, grass, the small plants and the discs of sand, clay and gravel come from the legacy decorator, in the numbers the mod gave its biome.
        JsonArray vegetation = new JsonArray();
        for (JsonElement f : steps.get(VEGETAL_DECORATION).getAsJsonArray()) {
            String id = f.isJsonPrimitive() ? f.getAsString() : "";
            if (org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature.decoratorMakes(id)) continue;
            vegetation.add(f);
        }
        vegetation.add("legacyconnector:legacy_biome");
        steps.set(VEGETAL_DECORATION, vegetation);
        while (steps.size() <= org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.STEP) steps.add(new JsonArray());
        steps.get(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.STEP).getAsJsonArray().add(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.ID);
        JsonArray ores = new JsonArray();
        for (JsonElement f : steps.get(6).getAsJsonArray()) {
            if (!(f.isJsonPrimitive() && f.getAsString().startsWith("minecraft:disk_"))) ores.add(f);
        }
        steps.set(6, ores);
        if (b.theBiomeDecorator != null && !b.theBiomeDecorator.generateLakes) steps.set(8, new JsonArray()); // the springs
        return json;
    }

    /**
     * The biome's own spawn lists instead of the vanilla template's: a mod biome that cleared its monster list (the Aether has no
     * zombies) must not get the overworld's hostile mobs.
     */
    private static void applySpawnLists(JsonObject json, BiomeGenBase b) {
        JsonObject spawners = json.has("spawners") && json.get("spawners").isJsonObject() ? json.getAsJsonObject("spawners") : new JsonObject();
        json.add("spawners", spawners);
        String[] categories = {"monster", "creature", "water_creature", "ambient"};
        // every type, as 1.7.10's spawner went through them: those mods add to the enum spawn under the modern category they stand for
        var types = legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.values();
        int[] category = new int[types.length];
        for (int i = 0; i < types.length; i++) category[i] = Math.max(0, List.of(categories).indexOf(types[i].mcc$modern().getSerializedName()));
        LegacyEntitySpawns.collectListed();
        JsonArray[] lists = new JsonArray[categories.length];
        boolean[] failed = new boolean[categories.length];
        for (int i = 0; i < categories.length; i++) lists[i] = new JsonArray();
        for (int i = 0; i < types.length; i++) {
            try {
                var entries = b.getSpawnableList(types[i]);
                if (entries == null) continue;
                for (var entry : entries) {
                    if (entry.mcc$registered == b) continue; // added with addSpawn: a biome modifier brings it
                    ResourceLocation typeId = SpawnClasses.modernId(entry.entityClass);
                    if (typeId == null || entry.itemWeight <= 0) continue;
                    // a type has one modern category and the modifiers' lists must match it ("added under AMBIENT but registered as CREATURE"
                    // made mobs count against another cap): the type's own category decides the list, a MISC one takes the legacy list's
                    int target = category[i];
                    var modern = SpawnClasses.modernType(entry.entityClass);
                    // vanilla turns a MISC type in a spawn list into a pig (SpawnerData's constructor): a mob the class hierarchy could not
                    // place takes the category its mod listed it under, as in 1.7.10
                    LegacyEntitySpawns.adoptMiscCategory(modern, types[i].mcc$modern());
                    if (modern != null) {
                        for (int c = 0; c < categories.length; c++) if (categories[c].equals(modern.getCategory().getSerializedName())) target = c;
                    }
                    JsonObject o = new JsonObject();
                    o.addProperty("type", typeId.toString());
                    o.addProperty("weight", LegacyEntitySpawns.presentWeight(entry, types[i], entries));
                    o.addProperty("minCount", Math.max(1, entry.minGroupCount));
                    o.addProperty("maxCount", Math.max(Math.max(1, entry.minGroupCount), entry.maxGroupCount));
                    lists[target].add(o);
                }
            } catch (RuntimeException | LinkageError e) {
                failed[category[i]] = true; // keep the template's list for this category
            }
        }
        for (int i = 0; i < categories.length; i++) if (!failed[i]) spawners.add(categories[i], lists[i]);
    }

    /**
     * 1.7.10 multiplied its blue water texture with the biome's colour (white left it as it was); the game's water texture is
     * grey and tinted with the whole colour, so the multiplier applies to the default blue.
     */
    static int waterColor(int multiplier) {
        return org.kylebeep.legacyconnector.core.worldgen.LegacyClimate.modernWater(multiplier);
    }

    /** The climates mods wrote into the game's own biomes, as biome modifiers on the modern biomes (config {@code legacy.biomeClimate}). */
    public static void contributeClimates(Map<String, Supplier<byte[]>> out) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.biomeClimate()) return;
        BiomeGenBase.mcc$climateChanges().forEach((legacy, change) -> {
            ResourceLocation id = LegacyEntitySpawns.modernBiome(legacy);
            // several legacy biomes can stand on one modern biome (Desert and DesertHills): the main one decides, a variant edited alone changes nothing
            if (id == null || !id.getNamespace().equals("minecraft") || LegacyEntitySpawns.legacyBiome(id) != legacy) return;
            org.kylebeep.legacyconnector.core.worldgen.LegacyClimateModifier.contribute(out, "1710", id, change);
        });
    }

    /**
     * The colours are the legacy biome's own, never the template's: a wet warm biome took the swamp template, whose swamp grass modifier and foliage
     * colour painted every wet biome in swamp greys over its own colours. Only a biome whose grass is the 1.7.10 swamp's or
     * roofed forest's takes the game's modifier for it.
     */
    static void colours(JsonObject effects, BiomeGenBase b) {
        int mapGrass = b.mcc$mapGrass(0, 64, 0), mapFoliage = b.mcc$mapFoliage(0, 64, 0);
        String modifier = b.mcc$grassModifier(biome -> org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(biome.getClass(), "getBiomeGrassColor",
                int.class, int.class, int.class));
        org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.write(effects, safeColor(() -> b.getBiomeGrassColor(0, 64, 0), mapGrass), mapGrass,
                safeColor(() -> b.getBiomeFoliageColor(0, 64, 0), mapFoliage), mapFoliage, modifier);
    }

    private static int safeColor(Supplier<Integer> s, int fallback) {
        try {
            // without the BiomeEvent listeners, which are asked as the colour is drawn (BiomeColors1710)
            return org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probe(s).value();
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /** Closest vanilla biome, whose generation features the legacy biome inherits. */
    static String templateFor(BiomeGenBase b) {
        float t = b.temperature;
        float r = b.rainfall;
        int trees = b.theBiomeDecorator == null ? 0 : b.theBiomeDecorator.treesPerChunk;
        if (b.getEnableSnow() || t < 0.15F) return trees > 0 ? "snowy_taiga" : "snowy_plains";
        if (t >= 1.0F && r <= 0.2F) return b.topBlock == Blocks.sand ? "desert" : "savanna";
        if (t >= 0.95F && r >= 0.8F) return "jungle";
        if (r >= 0.85F && t >= 0.5F) return "swamp";
        if (t <= 0.3F) return trees > 0 ? "taiga" : "plains";
        return trees >= 2 ? "forest" : "plains";
    }

    private static JsonObject template(String name) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.perfBiomeJarCache()) return readTemplate(name);
        // a copy: biomeJson changes the template it gets
        return TEMPLATES.computeIfAbsent(name, LegacyBiomes::readTemplate).deepCopy();
    }

    private static JsonObject readTemplate(String name) {
        String path = "data/minecraft/worldgen/biome/" + name + ".json";
        for (ClassLoader cl : new ClassLoader[] {net.minecraft.world.level.biome.Biome.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
            if (cl == null) continue;
            try (InputStream in = cl.getResourceAsStream(path)) {
                if (in != null) return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception ignored) {
                // try the next loader
            }
        }
        LOG.warn("Vanilla biome template {} not found; generating a bare biome", name);
        JsonObject json = new JsonObject();
        JsonObject effects = new JsonObject();
        effects.addProperty("fog_color", 12638463);
        effects.addProperty("water_color", 4159204);
        effects.addProperty("water_fog_color", 329011);
        json.add("effects", effects);
        JsonObject spawners = new JsonObject();
        json.add("spawners", spawners);
        json.add("spawn_costs", new JsonObject());
        JsonObject carvers = new JsonObject();
        carvers.add("air", GSON.toJsonTree(List.of("minecraft:cave", "minecraft:cave_extra_underground", "minecraft:canyon")));
        json.add("carvers", carvers);
        JsonArray features = new JsonArray();
        for (int i = 0; i < 11; i++) features.add(new JsonArray());
        json.add("features", features);
        return json;
    }

    // ------------------------------------------------------------------ decoration

    private static boolean decorate(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        return decorate(ctx, byId);
    }

    /** The flowers bone meal finds: BlockGrass asked the world for its biome, and the biome for a flower. */
    static final org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.Source FLOWERS = new org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.Source() {
        @Override
        public boolean plant(WorldGenLevel level, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, BlockPos pos) {
            World world = World.mcc$wrap(level);
            return world.getBiomeGenForCoords(pos.getX(), pos.getZ()).mcc$boneMealFlower(world, world.rand, pos.getX(), pos.getY(), pos.getZ());
        }

        @Override
        public boolean changed() {
            return !replaced.isEmpty() || legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$grassPlants() || BiomeGenBase.mcc$flowersChanged();
        }

        @Override
        public boolean plantAdded(WorldGenLevel level, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, BlockPos pos) {
            boolean own = org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.gamesOwn(biome);
            if (!own && !legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$grassPlants()) return false;
            World world = World.mcc$wrap(level);
            return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$plantAdded(world, pos.getX(), pos.getY(), pos.getZ())
                    || own && world.getBiomeGenForCoords(pos.getX(), pos.getZ()).mcc$plantAdded(world, world.rand, pos.getX(), pos.getY(), pos.getZ());
        }
    };

    private static boolean decorateReplaced(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        return decorate(ctx, replaced);
    }

    private static boolean decorate(FeaturePlaceContext<NoneFeatureConfiguration> ctx, Map<ResourceLocation, BiomeGenBase> biomes) {
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        surfaces(level, chunkX, chunkZ, biomes);
        BlockPos center = new BlockPos((chunkX << 4) + 8, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, (chunkX << 4) + 8, (chunkZ << 4) + 8), (chunkZ << 4) + 8);
        BiomeGenBase legacy = level.getBiome(center).unwrapKey().map(k -> biomes.get(k.location())).orElse(null);
        if (legacy == null) {
            if (biomes == byId && SKIPPED_LOGGED.incrementAndGet() <= 5) {
                LOG.info("Legacy decoration skipped at chunk {} {}: biome at {} is {}", chunkX, chunkZ, center, level.getBiome(center).unwrapKey().orElse(null));
            }
            return false;
        }
        if (DECORATED.incrementAndGet() <= 5) LOG.info("Legacy decoration of chunk {} {} in {}", chunkX, chunkZ, legacy.mcc$modernId());
        World world = World.mcc$wrap(level);
        // 1.7.10 seeded each chunk's decoration from the world seed and chunk position.
        Random rand = new Random(level.getSeed());
        long a = rand.nextLong() / 2L * 2L + 1L;
        long b = rand.nextLong() / 2L * 2L + 1L;
        rand.setSeed(chunkX * a + chunkZ * b ^ level.getSeed());
        // under the biome's mod lock, as its world generators run: a 1.7.10 biome has one decorator object that keeps the chunk it
        // decorates in fields (currentWorld, chunk_X, chunk_Z). Two workers decorating the same biome at once (C2ME) made one
        // decorate the other's region: both wrote the same chunk section ("Accessing PalettedContainer from multiple threads"),
        // the chunk upgrade failed and the server waited for its spawn area for ever.
        org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy),
                () -> world.mcc$reading(() -> {
                    // coremod place BIOME_DECORATOR (ChunkProviderGenerate.populate's biome.decorate call): a hook that decorated leaves the biome's own out
                    if (!CoremodSitesGen.biomeDecorator(legacy, world, rand, chunkX << 4, chunkZ << 4)) legacy.decorate(world, rand, chunkX << 4, chunkZ << 4);
                }));
        return true;
    }

    /** The ground of the chunk's legacy biomes: every column has its own biome's, as ChunkProviderGenerate.replaceBlocksForBiome did it. */
    private static void surfaces(WorldGenLevel level, int chunkX, int chunkZ, Map<ResourceLocation, BiomeGenBase> biomes) {
        if (biomes.isEmpty()) return;
        var at = new BlockPos.MutableBlockPos();
        for (BiomeGenBase legacy : org.kylebeep.legacyconnector.core.worldgen.OwnSurface.kinds(chunkX, chunkZ, (x, z) -> level.getBiome(
                at.set(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z)).unwrapKey().map(k -> biomes.get(k.location())).orElse(null))) {
            // a biome built around the game's has the game's ground too
            if (biomes != byId && legacy.mcc$gameBiomeWithin() != null) continue;
            var own = new byte[1][];
            if (hasOwnSurface(legacy)) {
                World world = World.mcc$wrap(level);
                var ground = org.kylebeep.legacyconnector.core.worldgen.OwnSurface.of(level, p -> level.getBiome(p).unwrapKey().map(k -> biomes.get(k.location()) == legacy).orElse(false));
                org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy),
                        () -> world.mcc$reading(() -> own[0] = ownSurface(legacy, world, level.getSeed(), chunkX, chunkZ, ground)));
            }
            applySurface(level, chunkX, chunkZ, legacy, biomes, own[0]);
        }
    }

    /** The noise 1.7.10's generator gave the surface passes, for one world. */
    private record SurfaceNoise(long seed, legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin noise) {}

    private static volatile SurfaceNoise surfaceNoise;
    private static final Set<Class<?>> SURFACE_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean hasOwnSurface(BiomeGenBase legacy) {
        try {
            return Declared.publicOwner(legacy.getClass(), "genTerrainBlocks", World.class, Random.class, Block[].class, byte[].class,
                    int.class, int.class, double.class) != BiomeGenBase.class;
        } catch (NoSuchMethodException | LinkageError e) {
            return false;
        }
    }

    /**
     * Runs the biome's own {@code genTerrainBlocks} over its columns of the chunk, as ChunkProviderGenerate.replaceBlocksForBiome did. Many biomes choose their
     * ground only there (a moor's own grass, patches by noise). Answers the columns it did, as {@link org.kylebeep.legacyconnector.core.worldgen.OwnSurface#has} reads them, null for none:
     * the others (the pass failed, or a mountain above the old height) get the ground of the biome's fields.
     */
    static byte[] ownSurface(BiomeGenBase legacy, World world, long seed, int chunkX, int chunkZ, org.kylebeep.legacyconnector.core.worldgen.OwnSurface.Ground ground) {
        byte[] bare = org.kylebeep.legacyconnector.core.worldgen.OwnSurface.bare(ground, chunkX, chunkZ);
        if (bare == null) return null;
        var noise = surfaceNoise;
        if (noise == null || noise.seed() != seed) {
            var seeded = new Random(seed);
            // the generator made three other noises from the same numbers first
            for (int octaves : new int[] {16, 16, 8}) new legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorOctaves(seeded, octaves);
            surfaceNoise = noise = new SurfaceNoise(seed, new legacyconnector.v1_7_10.net.minecraft.world.gen.NoiseGeneratorPerlin(seeded, 4));
        }
        Block[] blocks = new Block[bare.length];
        byte[] meta = new byte[bare.length];
        for (int i = 0; i < bare.length; i++) {
            if (bare[i] == org.kylebeep.legacyconnector.core.worldgen.OwnSurface.STONE) blocks[i] = Blocks.stone;
            else if (bare[i] == org.kylebeep.legacyconnector.core.worldgen.OwnSurface.WATER) blocks[i] = Blocks.water;
        }
        Random rand = new Random(chunkX * 341873128712L + chunkZ * 132897987541L);
        try {
            for (int dz = 0; dz < 16; dz++) {
                for (int dx = 0; dx < 16; dx++) {
                    if (!org.kylebeep.legacyconnector.core.worldgen.OwnSurface.has(bare, dx, dz)) continue;
                    int x = (chunkX << 4) + dx, z = (chunkZ << 4) + dz;
                    double depth = noise.noise().func_151599_a(null, x, z, 1, 1, 0.0625D, 0.0625D, 1.0D)[0];
                    // the game's own mix: the chunk's corner is right, the place inside the chunk is swapped, and the pass swaps it back
                    legacy.genTerrainBlocks(world, rand, blocks, meta, (chunkX << 4) + dz, (chunkZ << 4) + dx, depth);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            if (SURFACE_FAILED.add(legacy.getClass())) LOG.warn("The surface pass of biome {} failed, its top and filler blocks are used: {}", legacy.biomeName, e.toString());
            return null;
        }
        org.kylebeep.legacyconnector.core.worldgen.OwnSurface.write(ground, chunkX, chunkZ, bare, (dx, y, dz) -> {
            int i = org.kylebeep.legacyconnector.core.worldgen.OwnSurface.index(dx, y, dz);
            Block b = blocks[i];
            if (b == null || b == Blocks.air) {
                return bare[i] == org.kylebeep.legacyconnector.core.worldgen.OwnSurface.AIR ? null : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            }
            if (b == Blocks.bedrock || b == Blocks.stone && meta[i] == 0 && bare[i] == org.kylebeep.legacyconnector.core.worldgen.OwnSurface.STONE
                    || b == Blocks.water && bare[i] == org.kylebeep.legacyconnector.core.worldgen.OwnSurface.WATER) return null;
            return BlockBridge.toModern(b, meta[i] & 15);
        });
        return bare;
    }

    /** The legacy biome's topBlock/fillerBlock replace grass/dirt in its columns: what genTerrainBlocks did for a biome that does not override it. */
    private static void applySurface(WorldGenLevel level, int chunkX, int chunkZ, BiomeGenBase legacy, Map<ResourceLocation, BiomeGenBase> biomes, byte[] done) {
        Block top = legacy.topBlock;
        Block filler = legacy.fillerBlock;
        if ((top == null || top == Blocks.grass) && (filler == null || filler == Blocks.dirt)) return;
        BlockState topState = top == null ? null : BlockBridge.toModern(top, legacy.topBlockMetadata);
        BlockState fillerState = filler == null ? null : BlockBridge.toModern(filler, 0);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (done != null && org.kylebeep.legacyconnector.core.worldgen.OwnSurface.has(done, dx, dz)) continue;
                int x = (chunkX << 4) + dx;
                int z = (chunkZ << 4) + dz;
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                pos.set(x, y, z);
                if (level.getBiome(pos).unwrapKey().map(k -> biomes.get(k.location()) != legacy).orElse(true)) continue;
                for (int depth = 0; depth < 4; depth++, pos.move(0, -1, 0)) {
                    BlockState s = level.getBlockState(pos);
                    if (depth == 0 && topState != null && s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)) {
                        level.setBlock(pos, topState, 2);
                    } else if (fillerState != null && (s.is(net.minecraft.world.level.block.Blocks.DIRT) || s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK))) {
                        level.setBlock(pos, fillerState, 2);
                    } else if (depth > 0) {
                        break;
                    }
                }
            }
        }
    }
}
