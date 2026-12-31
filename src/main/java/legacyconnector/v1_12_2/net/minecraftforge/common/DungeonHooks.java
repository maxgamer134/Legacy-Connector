package legacyconnector.v1_12_2.net.minecraftforge.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * The weighted list of mobs dungeon spawners get (vanilla's skeleton, zombie, zombie, spider by default). Mods add and remove
 * their mobs; the list is what {@link #getRandomDungeonMob} picks from, and what the mods changed goes to the game's own monster rooms too.
 */
public class DungeonHooks {
    private static final List<DungeonMob> dungeonMobs = new ArrayList<>();

    static {
        addDungeonMob(new ResourceLocation("skeleton"), 100);
        addDungeonMob(new ResourceLocation("zombie"), 200);
        addDungeonMob(new ResourceLocation("spider"), 100);
    }

    /** Adds weight to the mob's entry (a new entry if absent); returns the entry's weight. */
    public static float addDungeonMob(ResourceLocation name, int rarity) {
        if (rarity <= 0) throw new IllegalArgumentException("Rarity must be greater then zero");
        synchronized (dungeonMobs) {
            for (DungeonMob mob : dungeonMobs) {
                if (name.equals(mob.type)) return mob.itemWeight += rarity;
            }
            dungeonMobs.add(new DungeonMob(rarity, name));
            return rarity;
        }
    }

    public static int removeDungeonMob(ResourceLocation name) {
        synchronized (dungeonMobs) {
            for (DungeonMob mob : dungeonMobs) {
                if (name.equals(mob.type)) {
                    dungeonMobs.remove(mob);
                    return mob.itemWeight;
                }
            }
        }
        return 0;
    }

    /** What the mods changed in the list, for the game's own monster rooms. */
    public static void mcc$changes(java.util.Map<net.minecraft.resources.ResourceLocation, Integer> out) {
        java.util.Map<net.minecraft.resources.ResourceLocation, Integer> list = new java.util.HashMap<>();
        synchronized (dungeonMobs) {
            for (DungeonMob mob : dungeonMobs) {
                var type = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$modernType(mob.type);
                if (type != null) list.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), mob.itemWeight, Integer::sum);
            }
        }
        org.kylebeep.legacyconnector.core.worldgen.DungeonMobWeights.changes(list, out);
    }

    public static ResourceLocation getRandomDungeonMob(Random rand) {
        synchronized (dungeonMobs) {
            int total = 0;
            for (DungeonMob mob : dungeonMobs) total += mob.itemWeight;
            if (total <= 0) return new ResourceLocation("pig");
            int pick = rand.nextInt(total);
            for (DungeonMob mob : dungeonMobs) {
                pick -= mob.itemWeight;
                if (pick < 0) return mob.type;
            }
            return dungeonMobs.get(0).type;
        }
    }

    public static class DungeonMob extends legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.Item {
        /** Phantom field: the weight is {@code itemWeight}, as in Forge; this name is the layer's older one. */
        @Deprecated
        public int weight;
        public ResourceLocation type;

        public static int mcc$get$weight(DungeonMob mob) {
            return mob.itemWeight;
        }

        public static void mcc$set$weight(DungeonMob mob, int weight) {
            mob.itemWeight = weight;
        }

        public DungeonMob(int weight, ResourceLocation type) {
            super(weight);
            this.type = type;
        }

        @Override
        public boolean equals(Object target) {
            return target instanceof DungeonMob m && type.equals(m.type);
        }

        @Override
        public int hashCode() {
            return type.hashCode();
        }
    }
}
