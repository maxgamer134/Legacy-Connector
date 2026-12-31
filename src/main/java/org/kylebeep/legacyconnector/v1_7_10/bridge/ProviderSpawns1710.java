package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator;

/**
 * The spawn lists of a mod dimension's own chunk provider. 1.7.10's natural spawner asked {@code getPossibleCreatures} of the
 * dimension's generator for every creature type, the mod's own {@code EnumHelper.addCreatureType} ones included; the modern spawner only
 * reads the biome. Entries the biome does not already have are added to the position's potential spawns.
 */
public final class ProviderSpawns1710 {
    private ProviderSpawns1710() {}

    private record Key(EntityType<?> type, int weight, int min, int max) {}

    private static final Map<Key, MobSpawnSettings.SpawnerData> DATA = new ConcurrentHashMap<>();

    /**
     * The one {@code SpawnerData} of these values. The spawner picks an entry, then asks for the list again and checks that the chosen
     * one is in it: a new instance each time never is, and nothing spawns.
     */
    static MobSpawnSettings.SpawnerData data(EntityType<?> type, int weight, int min, int max) {
        int low = Math.max(1, min);
        return DATA.computeIfAbsent(new Key(type, weight, low, Math.max(low, max)),
                k -> new MobSpawnSettings.SpawnerData(k.type(), k.weight(), k.min(), k.max()));
    }

    public static void onPotentialSpawns(LevelEvent.PotentialSpawns e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        if (!(level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator generator) || !generator.mcc$worldType().isEmpty()) return;
        // the game's land in a Nether a mod replaced keeps its mobs, those of its fortresses too
        if (org.kylebeep.legacyconnector.core.worldgen.OwnLand.keepsItsMobs(level, e.getPos(), e.getMobCategory())) return;
        IChunkProvider provider = generator.mcc$provider();
        if (provider == null) return;
        MobCategory category = e.getMobCategory();
        var pos = e.getPos();
        // A mod's own provider answers for the dimension: its list replaces the biome's (null or empty = no mob of that type), as 1.7.10's
        // spawner asked only the provider. The biome's own list (modern monsters of the plains template...) would otherwise stay.
        String providerClass = provider.getClass().getName();
        boolean replace = !providerClass.startsWith("legacyconnector.") && !providerClass.startsWith("org.kylebeep.");
        var additions = generator.mcc$netherAdditions();
        boolean cleared = false, biomes = additions != null;
        for (EnumCreatureType type : EnumCreatureType.values()) {
            if (type.mcc$modern() != category) continue;
            try {
                List<?> list = provider.getPossibleCreatures(type, pos.getX(), pos.getY(), pos.getZ());
                if ((replace || structuresList(provider, list, biomeList(level, type, pos.getX(), pos.getZ()))) && !cleared) {
                    cleared = true;
                    for (var old : List.copyOf(e.getSpawnerDataList())) e.removeSpawnerData(old);
                }
                if (list == null) {
                    biomes = false;
                    continue;
                }
                Set<EntityType<?>> before = listed(e);
                for (Object o : list) {
                    if (!(o instanceof BiomeGenBase.SpawnListEntry entry) || entry.itemWeight <= 0) continue;
                    EntityType<?> modern = SpawnClasses.modernType(entry.entityClass);
                    if (modern == null || modern.getCategory() == MobCategory.MISC || before.contains(modern)) continue;
                    // a type has one modern category (as the biome modifiers place it): a mob the mod added as creature and monster joins its own list only
                    if (entry.mcc$registered != null && modern.getCategory() != category) continue;
                    e.addSpawnerData(data(modern, entry.itemWeight, entry.minGroupCount, entry.maxGroupCount));
                }
                biomes = biomes && list == biomeList(level, type, pos.getX(), pos.getZ());
            } catch (RuntimeException | LinkageError failure) {
                biomes = false;
                LegacyCall.failed("getPossibleCreatures", provider, failure, null);
            }
        }
        if (biomes) added(e, additions, category);
    }

    /** On the land of a replaced Nether the mobs join that the modern game and modern mods gave the game's, except inside a structure of the mod's with a list of its own. */
    public static void added(LevelEvent.PotentialSpawns e, org.kylebeep.legacyconnector.core.worldgen.NetherAdditions additions, MobCategory category) {
        if (additions == null) return;
        Set<EntityType<?>> before = listed(e);
        for (var data : additions.mobs(category)) if (!before.contains(data.type)) e.addSpawnerData(data);
    }

    /** The old game's own generator answers with its biome's list, or, inside a hut or a fortress, with that structure's alone: nothing of the biome joins it. */
    static boolean structuresList(IChunkProvider provider, List<?> answer, List<?> biomes) {
        return provider.getClass().getName().startsWith("legacyconnector.") && answer != null && !answer.isEmpty() && biomes != null && answer != biomes;
    }

    private static List<?> biomeList(ServerLevel level, EnumCreatureType type, int x, int z) {
        BiomeGenBase biome = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level).getBiomeGenForCoords(x, z);
        return biome == null ? null : biome.getSpawnableList(type);
    }

    private static Set<EntityType<?>> listed(LevelEvent.PotentialSpawns e) {
        Set<EntityType<?>> types = new java.util.HashSet<>();
        for (var data : e.getSpawnerDataList()) types.add(data.type);
        return types;
    }
}
