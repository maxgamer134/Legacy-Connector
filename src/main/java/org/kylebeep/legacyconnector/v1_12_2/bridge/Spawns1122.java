package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;

/**
 * Natural spawning as 1.12.2 mods change it.
 *
 * <p>The spawn lists of the 1.12 vanilla biomes start as the modern biome's own mob spawns (as views of the vanilla mob classes:
 * EntityZombie, EntityCow...), read from the vanilla registries the first time a list is asked for. What mods change in the
 * lists ({@code EntityRegistry.addSpawn}/{@code removeSpawn}, or editing {@code Biome.getSpawnableList} directly) becomes NeoForge
 * biome modifiers in the generated data pack: added entries {@code add_spawns}, removed vanilla entries {@code remove_spawns}, on
 * the modern biomes each legacy vanilla biome stands for. Mod biomes the modern game does not have are left out (a modifier naming
 * an unknown biome would fail to load).
 */
public final class Spawns1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Spawns1122");

    private Spawns1122() {}

    /** One spawn entry by value. */
    private record Entry(Class<?> cls, int weight, int min, int max) {
        static Entry of(Biome.SpawnListEntry e) {
            return new Entry(e.entityClass, e.itemWeight, e.minGroupCount, e.maxGroupCount);
        }
    }

    /** What each filled vanilla biome's lists held when they were filled. */
    private static final Map<Biome, Map<EnumCreatureType, List<Entry>>> BASELINE = new IdentityHashMap<>();
    private static volatile net.minecraft.core.HolderLookup.RegistryLookup<net.minecraft.world.level.biome.Biome> vanillaBiomes;
    private static final ThreadLocal<Boolean> FILLING = new ThreadLocal<>();

    // ------------------------------------------------------------------ vanilla biome lists

    /** Called by {@code Biome.getSpawnableList}: fills a 1.12 vanilla biome's lists from its modern biome the first time. */
    public static void ensureVanilla(Biome biome) {
        if (biome == null || FILLING.get() != null) return;
        var name = biome.getRegistryName();
        if (name == null || !"minecraft".equals(name.getNamespace())) return;
        synchronized (BASELINE) {
            if (BASELINE.containsKey(biome)) return;
            Map<EnumCreatureType, List<Entry>> baseline = new java.util.concurrent.ConcurrentHashMap<>();
            BASELINE.put(biome, baseline);
            FILLING.set(Boolean.TRUE);
            try {
                List<Identifier> modern = BiomeBridge1122.modernIds(biome);
                var settings = modern.isEmpty() ? null : mobSettings(modern.get(0));
                for (EnumCreatureType type : EnumCreatureType.values()) {
                    List<Biome.SpawnListEntry> list = biome.getSpawnableList(type);
                    if (settings != null) {
                        for (var data : settings.getMobs(mobCategory(type)).unwrap()) {
                            Class<?> cls = legacyClass(data.type);
                            if (cls == null) continue;
                            @SuppressWarnings("unchecked")
                            var entry = new Biome.SpawnListEntry((Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity>) cls,
                                    data.getWeight().asInt(), data.minCount, data.maxCount);
                            list.add(entry);
                        }
                    }
                    List<Entry> copy = new ArrayList<>();
                    for (var e : list) copy.add(Entry.of(e));
                    baseline.put(type, copy);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Could not read the vanilla spawns of {}: {}", name, e.toString());
            } finally {
                FILLING.remove();
            }
        }
    }

    private static Class<?> legacyClass(EntityType<?> type) {
        String legacy = VanillaEntities1122.mcc$legacyNameOf(type);
        return legacy == null ? null : VanillaEntities1122.mcc$legacyClass(legacy);
    }

    /** A vanilla biome's spawn settings as the game's own registries define them (built once). */
    private static net.minecraft.world.level.biome.MobSpawnSettings mobSettings(Identifier id) {
        var biomes = vanillaBiomes;
        if (biomes == null) {
            synchronized (Spawns1122.class) {
                if (vanillaBiomes == null) {
                    vanillaBiomes = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
                }
                biomes = vanillaBiomes;
            }
        }
        return biomes.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id))
                .map(h -> h.value().getMobSettings()).orElse(null);
    }

    // ------------------------------------------------------------------ biome modifiers

    private record AddKey(EntityType<?> type, boolean modEntity, EnumCreatureType creature, int weight, int min, int max) {}

    private record ChangeKey(EntityType<?> type, net.minecraft.world.entity.MobCategory category,
            List<org.kylebeep.legacyconnector.core.worldgen.LegacySpawnListModifier.Group> entries) {}

    private static boolean lists(java.util.Collection<Entry> list, Class<?> cls) {
        for (Entry e : list) if (e.cls() == cls) return true;
        return false;
    }

    /** The entries of the class that spawn something. */
    private static List<Entry> of(java.util.Collection<Entry> list, Class<?> cls) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : list) if (e.cls() == cls && e.weight() > 0) out.add(e);
        return out;
    }

    private static boolean sameEntries(List<Entry> a, List<Entry> b) {
        return a.size() == b.size() && a.containsAll(b) && b.containsAll(a);
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        try {
            legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS.getBiomeName(); // the vanilla biome views exist
        } catch (RuntimeException | LinkageError e) {
            // only mod biomes then
        }
        Map<AddKey, Set<String>> adds = new LinkedHashMap<>();
        Map<EntityType<?>, Set<String>> removes = new LinkedHashMap<>();
        Map<ChangeKey, Set<String>> changes = new LinkedHashMap<>();
        Map<Biome, Map<EnumCreatureType, Set<Entry>>> packed = new IdentityHashMap<>();
        for (Biome biome : Registries1122.BIOMES.getValues()) {
            List<Identifier> modern = BiomeBridge1122.modernIds(biome);
            if (modern.isEmpty()) continue;
            for (EnumCreatureType type : EnumCreatureType.values()) {
                List<Biome.SpawnListEntry> list;
                try {
                    list = biome.getSpawnableList(type);
                } catch (RuntimeException | LinkageError e) {
                    continue;
                }
                if (list == null) continue;
                List<Entry> baseline;
                synchronized (BASELINE) {
                    var b = BASELINE.get(biome);
                    baseline = b == null ? List.of() : b.getOrDefault(type, List.of());
                }
                List<Entry> now = new ArrayList<>();
                for (Biome.SpawnListEntry e : List.copyOf(list)) if (e != null && e.entityClass != null) now.add(Entry.of(e));
                packed.computeIfAbsent(biome, b -> new java.util.EnumMap<>(EnumCreatureType.class)).put(type, new java.util.HashSet<>(now));
                // added (or changed) entries
                for (Entry e : now) {
                    if (e.weight() <= 0 || lists(baseline, e.cls())) continue;
                    Hosts1122.Info info = Hosts1122.info(e.cls());
                    EntityType<?> et = info != null ? info.type() : VanillaEntities1122.mcc$modernTypeOf(e.cls());
                    if (et == null) continue;
                    int min = Math.max(1, e.min());
                    AddKey key = new AddKey(et, info != null, type, e.weight(), min, Math.max(min, e.max()));
                    Set<String> biomes = adds.computeIfAbsent(key, k -> new LinkedHashSet<>());
                    for (Identifier id : modern) biomes.add(id.toString());
                }
                // vanilla entries a mod removed (a class no longer listed at all) or gave another weight or group size
                for (Entry e : baseline) {
                    EntityType<?> et = VanillaEntities1122.mcc$modernTypeOf(e.cls());
                    if (et == null) continue;
                    if (lists(now, e.cls())) {
                        List<Entry> mine = of(now, e.cls());
                        if (sameEntries(of(baseline, e.cls()), mine)) continue;
                        List<org.kylebeep.legacyconnector.core.worldgen.LegacySpawnListModifier.Group> groups = new ArrayList<>();
                        for (Entry m : mine) groups.add(org.kylebeep.legacyconnector.core.worldgen.LegacySpawnListModifier.Group.of(m.weight(), m.min(), m.max()));
                        Set<String> biomes = changes.computeIfAbsent(new ChangeKey(et, mobCategory(type), groups), k -> new LinkedHashSet<>());
                        for (Identifier id : modern) biomes.add(id.toString());
                        continue;
                    }
                    Set<String> biomes = removes.computeIfAbsent(et, k -> new LinkedHashSet<>());
                    for (Identifier id : modern) biomes.add(id.toString());
                }
            }
        }
        int n = 0;
        for (var entry : adds.entrySet()) {
            AddKey k = entry.getKey();
            if (k.modEntity()) adoptCategory(k.type(), k.creature());
            Identifier typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(k.type());
            JsonObject json = new JsonObject();
            json.addProperty("type", "neoforge:add_spawns");
            // a tag (the biomes plus the common tags of the vanilla ones) so the pack's modded biomes get the mob too (#155)
            json.addProperty("biomes", org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.biomeTag(out,
                    "legacy_spawn1122_" + typeId.getNamespace() + "_" + typeId.getPath() + "_" + n, entry.getValue()));
            JsonObject spawner = new JsonObject();
            spawner.addProperty("type", typeId.toString());
            spawner.addProperty("weight", k.weight());
            spawner.addProperty("minCount", k.min());
            spawner.addProperty("maxCount", k.max());
            json.add("spawners", spawner);
            put(out, "add_" + typeId.getNamespace() + "_" + typeId.getPath() + "_" + n, json);
            n++;
        }
        int r = 0;
        for (var entry : removes.entrySet()) {
            Identifier typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entry.getKey());
            JsonObject json = new JsonObject();
            json.addProperty("type", "neoforge:remove_spawns");
            json.add("biomes", array(entry.getValue()));
            json.addProperty("entity_types", typeId.toString());
            put(out, "remove_" + typeId.getNamespace() + "_" + typeId.getPath() + "_" + (r++), json);
        }
        int c = 0;
        for (var entry : changes.entrySet()) {
            ChangeKey k = entry.getKey();
            org.kylebeep.legacyconnector.core.worldgen.LegacySpawnListModifier.contribute(out, "spawns1122/change_" + c++, entry.getValue(), List.of(), k.category(),
                    k.type(), k.entries());
        }
        if (n + r + c > 0) LOG.info("1.12.2 mob spawns: {} additions, {} removals and {} changed entries applied to the modern biomes", n, r, c);
        PACKED = packed;
        late = null;
    }

    // ------------------------------------------------------------------ entries added after the data pack was built

    /** The spawn lists as the last generated data pack saw them (its biome modifiers carry those entries). */
    private static volatile Map<Biome, Map<EnumCreatureType, Set<Entry>>> PACKED = Map.of();
    /** What changed since for one biome and category: the mobs whose packed entries no longer hold, and the entries they have now. */
    private static final class Late {
        final Set<EntityType<?>> gone = new java.util.HashSet<>();
        final List<net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData> now = new ArrayList<>();

        void add(net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData data) {
            // several legacy biomes can be one modern biome
            for (var d : now) if (d.type == data.type && d.getWeight().equals(data.getWeight()) && d.minCount == data.minCount && d.maxCount == data.maxCount) return;
            now.add(data);
        }
    }

    /** Edits made since, per modern biome and category; null: to be worked out again. */
    private static volatile Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>,
            Map<net.minecraft.world.entity.MobCategory, Late>> late;

    /**
     * Spawn entries a mod adds, changes or takes away after the server's data pack was built (1.12 mods that read their spawn config in
     * {@code FMLServerStartingEvent}, which runs after the world's data packs and biome modifiers were loaded) reach the natural spawner
     * through NeoForge's {@code LevelEvent.PotentialSpawns}, the runtime spawn list of a position; the next data pack build turns them
     * into biome modifiers like the rest.
     */
    public static void register() {
        for (EnumCreatureType type : List.of(EnumCreatureType.MONSTER, EnumCreatureType.CREATURE, EnumCreatureType.AMBIENT, EnumCreatureType.WATER_CREATURE)) {
            org.kylebeep.legacyconnector.core.SpawnCaps.follow(mobCategory(type), type::getMaxNumberOfCreature, type.getMaxNumberOfCreature());
        }
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        // after the legacy FMLServerStartingEvent handlers (posted from ServerStartingEvent)
        bus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> late = null);
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns e) -> {
            var map = late;
            if (map == null) late = map = computeLate();
            if (map.isEmpty()) return;
            var byCategory = map.get(e.getLevel().getBiome(e.getPos()).unwrapKey().orElse(null));
            if (byCategory == null) return;
            var extra = byCategory.get(e.getMobCategory());
            if (extra == null) return;
            // the same instances every time: the spawner checks a chosen entry against this list again before spawning it
            for (var data : List.copyOf(e.getSpawnerDataList())) if (extra.gone.contains(data.type) && !extra.now.contains(data)) e.removeSpawnerData(data);
            for (var data : extra.now) if (!e.getSpawnerDataList().contains(data)) e.addSpawnerData(data);
        });
    }

    private static Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>,
            Map<net.minecraft.world.entity.MobCategory, Late>> computeLate() {
        Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>,
                Map<net.minecraft.world.entity.MobCategory, Late>> out = new java.util.HashMap<>();
        var packed = PACKED;
        int count = 0;
        try {
            for (Biome biome : Registries1122.BIOMES.getValues()) {
                List<Identifier> modern = BiomeBridge1122.modernIds(biome);
                if (modern.isEmpty()) continue;
                var packedLists = packed.get(biome);
                for (EnumCreatureType type : EnumCreatureType.values()) {
                    List<Biome.SpawnListEntry> list;
                    try {
                        list = biome.getSpawnableList(type);
                    } catch (RuntimeException | LinkageError e) {
                        continue;
                    }
                    if (list == null) continue;
                    Set<Entry> seen = packedLists == null ? Set.of() : packedLists.getOrDefault(type, Set.of());
                    Set<Entry> now = new LinkedHashSet<>();
                    for (Biome.SpawnListEntry e : List.copyOf(list)) if (e != null && e.entityClass != null && e.itemWeight > 0) now.add(Entry.of(e));
                    for (Entry old : seen) {
                        if (old.weight() <= 0 || now.contains(old)) continue;
                        Hosts1122.Info info = Hosts1122.info(old.cls());
                        EntityType<?> et = info != null ? info.type() : VanillaEntities1122.mcc$modernTypeOf(old.cls());
                        if (et == null) continue;
                        for (Identifier id : modern) late(out, id, mobCategory(type)).gone.add(et);
                        count++;
                    }
                    for (Entry entry : now) {
                        // an entry that still holds comes from the data pack, unless another of its mob went and took it along
                        if (seen.contains(entry) && now.containsAll(of(seen, entry.cls()))) continue;
                        Hosts1122.Info info = Hosts1122.info(entry.cls());
                        EntityType<?> et = info != null ? info.type() : VanillaEntities1122.mcc$modernTypeOf(entry.cls());
                        if (et == null) continue;
                        var category = mobCategory(type);
                        if (info != null) adoptCategory(et, type);
                        int min = Math.max(1, entry.min());
                        var data = new net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData(et, entry.weight(), min, Math.max(min, entry.max()));
                        for (Identifier id : modern) {
                            late(out, id, category).add(data);
                        }
                        count++;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not read the 1.12.2 spawn lists: {}", e.toString());
        }
        if (count > 0) LOG.info("1.12.2 mob spawns: {} entries changed after the data pack was built go through the runtime spawn lists", count);
        return out;
    }

    private static Late late(Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome>, Map<net.minecraft.world.entity.MobCategory, Late>> out,
            Identifier biome, net.minecraft.world.entity.MobCategory category) {
        return out.computeIfAbsent(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, biome),
                k -> new java.util.EnumMap<>(net.minecraft.world.entity.MobCategory.class)).computeIfAbsent(category, k -> new Late());
    }

    private static JsonArray array(Set<String> values) {
        JsonArray a = new JsonArray();
        values.forEach(a::add);
        return a;
    }

    private static void put(Map<String, Supplier<byte[]>> out, String name, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/legacyconnector/neoforge/biome_modifier/spawns1122/" + name + ".json", () -> bytes);
    }

    public static net.minecraft.world.entity.MobCategory mobCategory(EnumCreatureType type) {
        // a type a mod added with EnumHelper.addCreatureType (a switch map made before it was added is too short for it): a peaceful one spawns like an
        // animal, any other like a monster
        if (type.ordinal() > EnumCreatureType.WATER_CREATURE.ordinal()) {
            return type.getPeacefulCreature() ? net.minecraft.world.entity.MobCategory.CREATURE : net.minecraft.world.entity.MobCategory.MONSTER;
        }
        return switch (type) {
            case MONSTER -> net.minecraft.world.entity.MobCategory.MONSTER;
            case CREATURE -> net.minecraft.world.entity.MobCategory.CREATURE;
            case AMBIENT -> net.minecraft.world.entity.MobCategory.AMBIENT;
            case WATER_CREATURE -> net.minecraft.world.entity.MobCategory.WATER_CREATURE;
        };
    }

    /**
     * The natural spawner only spawns a mob in the category of its type, and a host type's category comes from the class
     * hierarchy: the kind the mod gave its spawn entry is authoritative (as in the 1.7.10 bridge). Vanilla types are left alone.
     */
    static void adoptCategory(EntityType<?> type, EnumCreatureType creature) {
        if (type == null) return;
        org.kylebeep.legacyconnector.v1_12_2.entity.SpawnPlaces1122.listed(type, creature);
        adoptCategory(type, mobCategory(creature));
    }

    private static void adoptCategory(EntityType<?> type, net.minecraft.world.entity.MobCategory wanted) {
        if (type == null || wanted == null || type.getCategory() == wanted) return;
        try {
            java.lang.reflect.Field f = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(EntityType.class, "category");
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, type, wanted);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not set the spawn category of {}: {}", type, e.toString());
        }
    }
}
