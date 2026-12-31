package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.SpawnCaps;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * Changes mods make to the biomes' spawn lists while a world runs (spawn control mods: a config per world, a screen). 1.7.10's spawner read the lists for
 * every spawn; here they became biome modifiers when the world's data was built. What a list has lost, gained or weighs otherwise since then is applied to
 * the spawner's list of a position ({@code LevelEvent.PotentialSpawns}). The animals a new chunk is generated with come from the biome alone.
 */
public final class LateSpawnEdits1710 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Spawns");
    private static final int REFRESH_TICKS = 20;

    /** One spawn list entry, compared by value: mods replace entries by copies. */
    public record Entry(Class<?> cls, int weight, int min, int max) {}

    private record Edits(long tick, Map<EnumCreatureType, Map<Class<?>, List<Entry>>> byType) {}

    private static volatile Map<BiomeGenBase, Map<EnumCreatureType, List<Entry>>> baseline = Map.of();
    private static final Map<BiomeGenBase, Edits> EDITS = new IdentityHashMap<>();
    private static final Map<Holder<Biome>, java.util.Optional<BiomeGenBase>> BIOMES = new HashMap<>();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            synchronized (EDITS) {
                BIOMES.clear();
                EDITS.clear();
            }
        });
    }
    private static boolean logged;

    private LateSpawnEdits1710() {}

    public static void register() {
        SpawnCaps.follow(MobCategory.MONSTER, EnumCreatureType.monster::getMaxNumberOfCreature, 70);
        SpawnCaps.follow(MobCategory.CREATURE, EnumCreatureType.creature::getMaxNumberOfCreature, 10);
        SpawnCaps.follow(MobCategory.AMBIENT, EnumCreatureType.ambient::getMaxNumberOfCreature, 15);
        SpawnCaps.follow(MobCategory.WATER_CREATURE, EnumCreatureType.waterCreature::getMaxNumberOfCreature, 5);
    }

    /** Notes the lists as the biome data just built has them: that data carries every edit made so far, of the game's mobs too. */
    static synchronized void built() {
        Map<BiomeGenBase, Map<EnumCreatureType, List<Entry>>> now = new IdentityHashMap<>();
        for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
            if (biome == null || now.containsKey(biome)) continue;
            now.put(biome, read(biome));
        }
        baseline = now;
        synchronized (EDITS) {
            EDITS.clear();
            BIOMES.clear();
        }
    }

    private static Map<EnumCreatureType, List<Entry>> read(BiomeGenBase biome) {
        Map<EnumCreatureType, List<Entry>> out = new HashMap<>();
        for (EnumCreatureType type : EnumCreatureType.values()) {
            try {
                List<?> list = biome.getSpawnableList(type);
                if (list == null) continue;
                out.put(type, entries(list));
            } catch (RuntimeException | LinkageError e) {
                // a list that cannot be read has no edits
            }
        }
        // FML kept these in the same lists: addSpawn and removeSpawn while a world runs count as well
        for (var s : legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.mcc$spawns()) {
            List<Entry> list = s.weight() > 0 && s.biomes().contains(biome) ? out.get(s.type()) : null;
            if (list != null) list.add(new Entry(s.entityClass(), s.weight(), s.min(), s.max()));
        }
        return out;
    }

    /** The entries of a spawn list that spawn something. */
    static List<Entry> entries(List<?> list) {
        List<Entry> out = new ArrayList<>();
        for (Object o : list.toArray()) {
            if (o instanceof BiomeGenBase.SpawnListEntry e && e.entityClass != null && e.itemWeight > 0) {
                out.add(new Entry(e.entityClass, e.itemWeight, e.minGroupCount, e.maxGroupCount));
            }
        }
        return out;
    }

    /** The mobs whose entries differ, with the entries they have now (none: the mob was taken off the list). */
    public static Map<Class<?>, List<Entry>> diff(List<Entry> before, List<Entry> now) {
        Map<Class<?>, List<Entry>> was = byClass(before);
        Map<Class<?>, List<Entry>> is = byClass(now);
        Map<Class<?>, List<Entry>> out = new LinkedHashMap<>();
        for (Class<?> cls : was.keySet()) if (!is.containsKey(cls)) out.put(cls, List.of());
        is.forEach((cls, entries) -> {
            List<Entry> old = was.getOrDefault(cls, List.of());
            if (old.size() != entries.size() || !old.containsAll(entries) || !entries.containsAll(old)) out.put(cls, entries);
        });
        return out;
    }

    private static Map<Class<?>, List<Entry>> byClass(List<Entry> entries) {
        Map<Class<?>, List<Entry>> out = new LinkedHashMap<>();
        for (Entry e : entries) out.computeIfAbsent(e.cls(), k -> new ArrayList<>()).add(e);
        return out;
    }

    static void onPotentialSpawns(LevelEvent.PotentialSpawns e) {
        var known = baseline;
        if (known.isEmpty() || !(e.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        // a mod dimension's own provider answers with the lists as they are
        if (level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator generator && generator.mcc$worldType().isEmpty()) return;
        BiomeGenBase biome;
        Edits edits;
        synchronized (EDITS) {
            biome = BIOMES.computeIfAbsent(level.getBiome(e.getPos()), h -> java.util.Optional.ofNullable(legacyBiome(h))).orElse(null);
            var before = biome == null ? null : known.get(biome);
            if (before == null) return;
            long tick = level.getServer().getTickCount();
            edits = EDITS.get(biome);
            if (edits == null || tick < edits.tick() || tick - edits.tick() >= REFRESH_TICKS) EDITS.put(biome, edits = new Edits(tick, edits(before, read(biome))));
        }
        for (var byType : edits.byType().entrySet()) {
            if (byType.getKey().mcc$modern() == e.getMobCategory()) apply(e, biome, byType.getKey(), byType.getValue());
        }
    }

    private static Map<EnumCreatureType, Map<Class<?>, List<Entry>>> edits(Map<EnumCreatureType, List<Entry>> before, Map<EnumCreatureType, List<Entry>> now) {
        Map<EnumCreatureType, Map<Class<?>, List<Entry>>> out = new HashMap<>();
        now.forEach((type, list) -> {
            var diff = diff(before.getOrDefault(type, List.of()), list);
            if (!diff.isEmpty()) out.put(type, diff);
        });
        if (!out.isEmpty() && !logged) {
            logged = true;
            LOG.info("A mod changed the biomes' spawn lists while the world runs: the natural spawner follows them (logged once)");
        }
        return out;
    }

    private static void apply(LevelEvent.PotentialSpawns e, BiomeGenBase biome, EnumCreatureType type, Map<Class<?>, List<Entry>> edits) {
        ResourceLocation id = LegacyEntitySpawns.modernBiome(biome);
        edits.forEach((cls, entries) -> {
            EntityType<?> modern = SpawnClasses.modernType(cls);
            if (modern == null || modern.getCategory() != e.getMobCategory()) return;
            for (var data : List.copyOf(e.getSpawnerDataList())) if (data.type == modern) e.removeSpawnerData(data);
            for (Entry entry : entries) {
                e.addSpawnerData(ProviderSpawns1710.data(modern, LegacyEntitySpawns.presentWeight(cls, entry.weight(), type, id), entry.min(), entry.max()));
            }
        });
    }

    /** The biome whose lists hold for the modern one: its own, for another mod's the vanilla biome whose common family it is in, else none. */
    private static BiomeGenBase legacyBiome(Holder<Biome> holder) {
        ResourceLocation id = holder.unwrapKey().map(k -> k.location()).orElse(null);
        if (id == null) return null;
        if (id.getNamespace().equals("minecraft") || LegacyBiomes.byModernId(id) != null) return LegacyEntitySpawns.legacyBiome(id);
        for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
            if (biome == null || biome.mcc$isModBiome()) continue;
            ResourceLocation modern = LegacyEntitySpawns.modernBiome(biome);
            if (modern != null && LegacyEntitySpawns.matchesBiome(holder, List.of(modern.toString()))) return biome;
        }
        return null;
    }
}
