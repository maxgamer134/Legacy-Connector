package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.core.worldgen.DungeonMobWeights;

/**
 * Forge's {@code DungeonHooks.addDungeonMob}: 1.21.1 reads a monster room's spawner mobs from the {@code neoforge:monster_room_mobs} data map, so what the
 * mods register in code goes there ({@code DungeonMobWeights}), together with what mods of the other versions do.
 */
public final class DungeonMobs1201 {
    private static final Map<ResourceLocation, Integer> WEIGHTS = new ConcurrentHashMap<>();

    private DungeonMobs1201() {}

    /** Forge added the rate to what the type already had; returns the new weight. */
    public static float add(EntityType<?> type, int rate) {
        ResourceLocation id = type == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (id == null || rate <= 0) return 0;
        return DungeonMobWeights.GAME.getOrDefault(id, 0) + WEIGHTS.merge(id, rate, Integer::sum);
    }

    /** Forge took the whole type out of the list and answered the weight it had. */
    public static int remove(EntityType<?> type) {
        ResourceLocation id = type == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (id == null) return 0;
        int game = DungeonMobWeights.GAME.getOrDefault(id, 0);
        Integer before = game > 0 ? WEIGHTS.put(id, -game) : WEIGHTS.remove(id);
        return game + (before == null ? 0 : before);
    }

    /**
     * {@code DungeonHooks.getRandomDungeonMob(random)}: a monster room's spawner mob, drawn by weight from the {@code neoforge:monster_room_mobs} data map
     * (vanilla's entries, the other mods' and the ones the legacy mods registered in code). Called from mods' world generators, so it never throws: while
     * that list is empty (data maps not loaded yet, or a data pack emptied it; NeoForge's own hook throws then) the mob is drawn from Forge 1.20.1's own
     * list instead: its defaults (skeleton 100, zombie 200, spider 100) plus what the mods added with {@code addDungeonMob}.
     */
    public static EntityType<?> randomMob(RandomSource random) {
        try {
            EntityType<?> type = net.neoforged.neoforge.common.MonsterRoomHooks.getRandomMonsterRoomMob(random);
            if (type != null) return type;
        } catch (RuntimeException empty) {
            // NoSuchElementException from an empty list: fall through to Forge 1.20.1's list
        }
        return pick(random, forgeList());
    }

    /** Forge 1.20.1's {@code DungeonHooks} list: its three defaults with the weights the mods added on top. */
    static Map<EntityType<?>, Integer> forgeList() {
        Map<EntityType<?>, Integer> list = new LinkedHashMap<>();
        list.put(EntityType.SKELETON, 100);
        list.put(EntityType.ZOMBIE, 200);
        list.put(EntityType.SPIDER, 100);
        WEIGHTS.forEach((id, weight) -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).ifPresent(type -> list.merge(type, weight, Integer::sum)));
        return list;
    }

    /** A weighted draw ({@code WeightedRandom.getRandomItem}); a zombie when the list has no positive weight. */
    static EntityType<?> pick(RandomSource random, Map<EntityType<?>, Integer> weights) {
        long total = 0;
        for (int weight : weights.values()) if (weight > 0) total += weight;
        if (total <= 0) return EntityType.ZOMBIE;
        long roll = (long) (random.nextDouble() * total);
        for (Map.Entry<EntityType<?>, Integer> entry : weights.entrySet()) {
            if (entry.getValue() <= 0) continue;
            roll -= entry.getValue();
            if (roll < 0) return entry.getKey();
        }
        return EntityType.ZOMBIE;
    }

    /** The mods' changes, for {@code DungeonMobWeights}. */
    public static void changes(Map<ResourceLocation, Integer> out) {
        WEIGHTS.forEach((id, weight) -> out.merge(id, weight, Integer::sum));
    }
}
