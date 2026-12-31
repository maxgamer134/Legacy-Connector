package legacyconnector.v1_7_10.net.minecraftforge.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons;

/** The mob spawner types a dungeon (monster room) can contain, by name and weight. */
public class DungeonHooks {
    private static final List<DungeonMob> DUNGEON_MOBS = new ArrayList<>();

    static {
        addDungeonMob("Skeleton", 100);
        addDungeonMob("Zombie", 200);
        addDungeonMob("Spider", 100);
    }

    public static class DungeonMob extends WeightedRandom.Item {
        public String type;

        public DungeonMob(int weight, String type) {
            super(weight);
            this.type = type;
        }

        @Override
        public boolean equals(Object target) {
            return target instanceof DungeonMob other && type.equals(other.type);
        }

        @Override
        public int hashCode() {
            return type.hashCode();
        }
    }

    // ---- the chests' items, which 1.3.2 to 1.4.7 had here (weights by those versions' lists: OldDungeons)

    public static void addDungeonLoot(ItemStack item, int rarity) {
        addDungeonLoot(item, rarity, 1, 1);
    }

    public static float addDungeonLoot(ItemStack item, int rarity, int min, int max) {
        if (item == null) return 0;
        int total = OldDungeons.hooks();
        int sum = OldDungeons.add(item, min, max, rarity, total);
        return total == OldDungeons.total("1.3.2") ? sum : rarity;
    }

    public static void removeDungeonLoot(ItemStack item) {
        ChestGenHooks.removeItem(ChestGenHooks.DUNGEON_CHEST, item);
    }

    /** 1.4.7 took the item out whatever its counts. */
    public static void removeDungeonLoot(ItemStack item, int min, int max) {
        if (item != null && OldDungeons.hooks() == OldDungeons.total("1.3.2")) OldDungeons.remove(item, min, max, OldDungeons.hooks());
        else removeDungeonLoot(item);
    }

    public void addDungeonLoot(DungeonLoot loot) {
        ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST).mcc$add(loot, OldDungeons.hooks());
    }

    public boolean removeDungeonLoot(DungeonLoot loot) {
        boolean[] there = new boolean[1];
        ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST).mcc$removeIf(c -> c == loot && (there[0] = true));
        return there[0];
    }

    /** How many stacks a dungeon's chest is filled with. */
    public static void setDungeonLootTries(int number) {
        OldDungeons.tries(number);
    }

    public static int getDungeonLootTries() {
        return ChestGenHooks.getInfo(ChestGenHooks.DUNGEON_CHEST).getMax();
    }

    public static ItemStack getRandomDungeonLoot(Random rand) {
        return OldDungeons.draw(rand, OldDungeons.hooks());
    }

    public static class DungeonLoot extends WeightedRandomChestContent {
        public DungeonLoot(int weight, ItemStack item, int min, int max) {
            super(item, min, max, weight);
        }

        public ItemStack generateStack(Random rand) {
            ItemStack made = theItemId.copy();
            made.mcc$setCount(theMinimumChanceToGenerateItem + rand.nextInt(theMaximumChanceToGenerateItem - theMinimumChanceToGenerateItem + 1));
            return made;
        }

        public boolean equals(ItemStack item, int min, int max) {
            return min == theMinimumChanceToGenerateItem && max == theMaximumChanceToGenerateItem && equals(item);
        }

        public boolean equals(ItemStack item) {
            return item.isItemEqual(theItemId) && ItemStack.areItemStackTagsEqual(item, theItemId);
        }
    }

    public static synchronized float addDungeonMob(String name, int rarity) {
        if (rarity <= 0) throw new IllegalArgumentException("Rarity must be greater then zero");
        for (DungeonMob mob : DUNGEON_MOBS) {
            if (name.equals(mob.type)) {
                mob.itemWeight += rarity;
                return mob.itemWeight;
            }
        }
        DUNGEON_MOBS.add(new DungeonMob(rarity, name));
        return rarity;
    }

    public static synchronized int removeDungeonMob(String name) {
        for (DungeonMob mob : DUNGEON_MOBS) {
            if (name.equals(mob.type)) {
                DUNGEON_MOBS.remove(mob);
                return mob.itemWeight;
            }
        }
        return 0;
    }

    /** What the mods changed in the list, for the game's own monster rooms. */
    public static synchronized void mcc$changes(java.util.Map<net.minecraft.resources.ResourceLocation, Integer> out) {
        java.util.Map<net.minecraft.resources.ResourceLocation, Integer> list = new java.util.HashMap<>();
        for (DungeonMob mob : DUNGEON_MOBS) {
            var type = legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(mob.type);
            if (type != null) list.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), mob.itemWeight, Integer::sum);
        }
        org.kylebeep.legacyconnector.core.worldgen.DungeonMobWeights.changes(list, out);
    }

    public static synchronized String getRandomDungeonMob(Random rand) {
        if (DUNGEON_MOBS.isEmpty()) return "Zombie";
        DungeonMob mob = (DungeonMob) WeightedRandom.getRandomItem(rand, DUNGEON_MOBS);
        return mob.type;
    }
}
