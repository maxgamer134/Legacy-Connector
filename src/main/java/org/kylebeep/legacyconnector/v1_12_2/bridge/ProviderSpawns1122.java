package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;

/**
 * What 1.12.2's natural spawner asked before it chose a mob: the {@code getPossibleCreatures} of the dimension's chunk generator (a fortress, a swamp hut, a
 * mod's own list), then the mods' {@code WorldEvent.PotentialSpawns} listeners. The modern spawner only reads the biome.
 */
public final class ProviderSpawns1122 {
    private ProviderSpawns1122() {}

    private record Key(EntityType<?> type, int weight, int min, int max) {}

    private static final Map<Key, MobSpawnSettings.SpawnerData> DATA = new ConcurrentHashMap<>();

    /** The one entry of these values: the spawner chooses one, asks for the list again and looks for the very same. */
    static MobSpawnSettings.SpawnerData data(EntityType<?> type, int weight, int min, int max) {
        int low = Math.max(1, min);
        return DATA.computeIfAbsent(new Key(type, weight, low, Math.max(low, max)), k -> new MobSpawnSettings.SpawnerData(k.type(), k.weight(), k.min(), k.max()));
    }

    public static void register() {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGH, ProviderSpawns1122::ofTheGenerator);
        bus.addListener(EventPriority.LOW, ProviderSpawns1122::ofTheListeners); // after the late edits of the biomes' lists
    }

    static EntityType<?> modern(Class<?> cls) {
        Hosts1122.Info info = Hosts1122.info(cls);
        return info != null ? info.type() : VanillaEntities1122.mcc$modernTypeOf(cls);
    }

    static void ofTheGenerator(LevelEvent.PotentialSpawns e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        LegacyChunkGenerator1122 host = LegacyChunkGenerator1122.of(level);
        IChunkGenerator generator = host == null ? null : host.legacyGenerator();
        if (generator == null || org.kylebeep.legacyconnector.core.worldgen.OwnLand.keepsItsMobs(level, e.getPos(), e.getMobCategory())) return; // the game's land in a Nether a mod replaced
        BlockPos pos = BlockPos.mcc$of(e.getPos());
        List<MobSpawnSettings.SpawnerData> own = null;
        try {
            Biome biome = WorldBridge1122.wrap(level).getBiome(pos);
            own = answers(generator, biome, e.getMobCategory(), pos);
        } catch (RuntimeException | LinkageError failure) {
            LegacyCall.failed("getPossibleCreatures", generator, failure, null);
        }
        if (own == null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.ProviderSpawns1710.added(e, host.mcc$netherAdditions(), e.getMobCategory());
            return;
        }
        for (var old : List.copyOf(e.getSpawnerDataList())) e.removeSpawnerData(old);
        for (var entry : own) e.addSpawnerData(entry);
    }

    /**
     * The entries of a category the generator names itself, or null when it answers with its biome's own lists for every kind of creature: those are the
     * modern biome's spawns already.
     */
    static List<MobSpawnSettings.SpawnerData> answers(IChunkGenerator generator, Biome biome, MobCategory category, BlockPos pos) {
        List<MobSpawnSettings.SpawnerData> out = new ArrayList<>();
        boolean own = false;
        for (EnumCreatureType type : EnumCreatureType.values()) {
            if (Spawns1122.mobCategory(type) != category) continue;
            List<Biome.SpawnListEntry> list = generator.getPossibleCreatures(type, pos);
            if (biome == null || list != biome.getSpawnableList(type)) own = true;
            if (list == null) continue;
            for (Biome.SpawnListEntry entry : List.copyOf(list)) {
                if (entry == null || entry.entityClass == null || entry.itemWeight <= 0) continue;
                EntityType<?> modern = modern(entry.entityClass);
                if (modern != null && modern.getCategory() != MobCategory.MISC) out.add(data(modern, entry.itemWeight, entry.minGroupCount, entry.maxGroupCount));
            }
        }
        return own ? out : null;
    }

    private static void ofTheListeners(LevelEvent.PotentialSpawns e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(WorldEvent.PotentialSpawns.class)) return;
        for (EnumCreatureType type : EnumCreatureType.values()) {
            if (Spawns1122.mobCategory(type) != e.getMobCategory()) continue;
            // the game's own type of the category comes first; those mods added after it share it
            edited(e, WorldBridge1122.wrap(level), type, BlockPos.mcc$of(e.getPos()));
            return;
        }
    }

    /** Hands the list to the listeners and takes over what they changed. An entry left alone stays the very instance it was. */
    static void edited(LevelEvent.PotentialSpawns e, World world, EnumCreatureType type, BlockPos pos) {
        Map<Biome.SpawnListEntry, MobSpawnSettings.SpawnerData> origin = new IdentityHashMap<>();
        List<Biome.SpawnListEntry> list = new ArrayList<>();
        for (var data : e.getSpawnerDataList()) {
            Class<? extends Entity> cls = legacy(data.type);
            if (cls == null) continue; // a mob the old game has no class for: no listener could name it
            var entry = new Biome.SpawnListEntry(cls, data.getWeight().asInt(), data.minCount, data.maxCount);
            origin.put(entry, data);
            list.add(entry);
        }
        var event = new WorldEvent.PotentialSpawns(world, type, pos, list);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            e.setCanceled(true);
            return;
        }
        Set<MobSpawnSettings.SpawnerData> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        List<MobSpawnSettings.SpawnerData> added = new ArrayList<>();
        for (Biome.SpawnListEntry entry : event.getList()) {
            if (entry == null || entry.entityClass == null) continue;
            var data = origin.get(entry);
            if (data != null && entry.itemWeight == data.getWeight().asInt() && entry.minGroupCount == data.minCount && entry.maxGroupCount == data.maxCount) {
                kept.add(data);
                continue;
            }
            EntityType<?> modern = modern(entry.entityClass);
            if (modern != null && modern.getCategory() != MobCategory.MISC && entry.itemWeight > 0) added.add(data(modern, entry.itemWeight, entry.minGroupCount, entry.maxGroupCount));
        }
        for (var data : origin.values()) if (!kept.contains(data)) e.removeSpawnerData(data);
        for (var data : added) e.addSpawnerData(data);
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends Entity> legacy(EntityType<?> type) {
        Hosts1122.Info info = Hosts1122.info(type);
        if (info != null) return (Class<? extends Entity>) info.legacyClass();
        String name = VanillaEntities1122.mcc$legacyNameOf(type);
        return name == null ? null : (Class<? extends Entity>) VanillaEntities1122.mcc$legacyClass(name);
    }
}
