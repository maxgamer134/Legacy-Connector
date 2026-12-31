package legacyconnector.v1_12_2.net.minecraftforge.common;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedRandomChestContent;

/**
 * Forge 1.8.9's structure-chest loot categories, for the mods of that version. Legacy code reads the game's own items ({@code GameChests189}) and the
 * mods' additions; the additions become an extra pool of the modern loot table of the same structure ({@code ChestLoot189}), and an item of the game that a
 * mod took out or put back with other odds is as rare there.
 */
public class ChestGenHooks {
    public static final String MINESHAFT_CORRIDOR = "mineshaftCorridor";
    public static final String PYRAMID_DESERT_CHEST = "pyramidDesertyChest";
    public static final String PYRAMID_JUNGLE_CHEST = "pyramidJungleChest";
    public static final String PYRAMID_JUNGLE_DISPENSER = "pyramidJungleDispenser";
    public static final String STRONGHOLD_CORRIDOR = "strongholdCorridor";
    public static final String STRONGHOLD_LIBRARY = "strongholdLibrary";
    public static final String STRONGHOLD_CROSSING = "strongholdCrossing";
    public static final String VILLAGE_BLACKSMITH = "villageBlacksmith";
    public static final String BONUS_CHEST = "bonusChest";
    public static final String DUNGEON_CHEST = "dungeonChest";
    public static final String NETHER_FORTRESS = "netherFortress";

    private static final HashMap<String, ChestGenHooks> CHEST_INFO = new HashMap<>();

    static {
        org.kylebeep.legacyconnector.v1_8_9.bridge.ChestLoot189.used();
    }

    /** A category's list as handed out: a chest filled from it unchanged gets the category's modern loot table. */
    private static final class CategoryItems extends ArrayList<WeightedRandomChestContent> {
        private final transient String category;
        private final int handedOut;

        CategoryItems(String category, java.util.List<WeightedRandomChestContent> items) {
            super(items);
            this.category = category;
            this.handedOut = items.size();
        }
    }

    /** The category an item list came from, or null (a list the mod built or extended itself). */
    public static String mcc$categoryOf(java.util.List<WeightedRandomChestContent> items) {
        return items instanceof CategoryItems c && c.size() == c.handedOut ? c.category : null;
    }

    /** The entries mods added. One of the game that a mod took out and put back is none, nor are those of a list {@link #init} got whole. */
    public java.util.List<WeightedRandomChestContent> mcc$contents() {
        return mcc$changes().added();
    }

    /** What mods made of the list. */
    public org.kylebeep.legacyconnector.core.worldgen.OldChestList<WeightedRandomChestContent> mcc$changes() {
        synchronized (contents) {
            return org.kylebeep.legacyconnector.core.worldgen.OldChestList.read(mcc$ofTheGame, contents, MCC$KIND);
        }
    }

    /** The mods' entries for an item of the game. */
    public java.util.List<WeightedRandomChestContent> mcc$putBack(WeightedRandomChestContent game) {
        synchronized (contents) {
            return contents.stream().filter(c -> c != null && !mcc$ofTheGame.contains(c) && MCC$KIND.sameItem(c, game)).toList();
        }
    }

    /** The game's own entries, whether still in the list or not. */
    public java.util.Collection<WeightedRandomChestContent> mcc$game() {
        return mcc$ofTheGame;
    }

    public static final org.kylebeep.legacyconnector.core.worldgen.OldChestList.Kind<WeightedRandomChestContent> MCC$KIND =
            new org.kylebeep.legacyconnector.core.worldgen.OldChestList.Kind<>() {
        @Override
        public boolean sameItem(WeightedRandomChestContent c, WeightedRandomChestContent game) {
            if (c == game) return true;
            if (c.theItemId == null || game.theItemId == null) return false;
            var item = game.theItemId.mcc$item();
            return c.theItemId.mcc$item() == item && c.theItemId.getItemDamage() == game.theItemId.getItemDamage()
                    && (!c.theItemId.hasTagCompound() || item == legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK); // getItems enchants the book
        }

        @Override
        public boolean sameNumber(WeightedRandomChestContent c, WeightedRandomChestContent game) {
            return c.minStackSize == game.minStackSize && c.maxStackSize == game.maxStackSize;
        }

        @Override
        public double weight(WeightedRandomChestContent game) {
            return game.itemWeight;
        }

        @Override
        public double weight(WeightedRandomChestContent c, WeightedRandomChestContent game) {
            return c.itemWeight;
        }
    };

    /** Whether the stack is of no item. 1.8.9 asked for the item alone: a template stack of size 0 is one, and the chest gets the entry's amount of it. */
    private static boolean mcc$none(ItemStack s) {
        return s == null || s.mcc$item() == null || s.mcc$item() == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR;
    }

    /** A category if a mod asked for it, else null (none is made). */
    public static synchronized ChestGenHooks mcc$existing(String category) {
        return CHEST_INFO.get(category);
    }

    private final String category;
    private int countMin;
    private int countMax;
    private final ArrayList<WeightedRandomChestContent> contents = new ArrayList<>();
    /** Those of {@link #contents} that are the game's own. */
    private final java.util.Set<WeightedRandomChestContent> mcc$ofTheGame = new it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet<>(); // by identity, in the order of the list

    public ChestGenHooks(String category) {
        this.category = category;
    }

    public ChestGenHooks(String category, WeightedRandomChestContent[] items, int min, int max) {
        this(category);
        for (WeightedRandomChestContent i : items) contents.add(i);
        this.countMin = min;
        this.countMax = max;
    }

    /** 1.8: makes a category with these items, or replaces the one of that name. */
    public static synchronized void init(String category, java.util.List<WeightedRandomChestContent> items, int min, int max) {
        ChestGenHooks info = new ChestGenHooks(category, items.toArray(new WeightedRandomChestContent[0]), min, max);
        if (org.kylebeep.legacyconnector.core.worldgen.OldChestDraws.of189(category).weight() > 0) {
            info.mcc$ofTheGame.addAll(org.kylebeep.legacyconnector.v1_8_9.bridge.GameChests189.of(category));
        }
        CHEST_INFO.put(category, info);
    }

    public static synchronized ChestGenHooks getInfo(String category) {
        ChestGenHooks info = CHEST_INFO.get(category);
        if (info == null) {
            info = new ChestGenHooks(category);
            var draws = org.kylebeep.legacyconnector.core.worldgen.OldChestDraws.of189(category);
            if (draws.weight() > 0) { // a category of the game; one of a mod draws nothing until the mod says how often
                info.countMin = draws.min();
                info.countMax = draws.max();
                info.contents.addAll(org.kylebeep.legacyconnector.v1_8_9.bridge.GameChests189.of(category));
                info.mcc$ofTheGame.addAll(info.contents);
            }
            CHEST_INFO.put(category, info);
        }
        return info;
    }

    public static ArrayList<WeightedRandomChestContent> getItems(String category, Random rnd) {
        return getInfo(category).getItems(rnd);
    }

    public static int getCount(String category, Random rand) {
        return getInfo(category).getCount(rand);
    }

    public static void addItem(String category, WeightedRandomChestContent item) {
        getInfo(category).addItem(item);
    }

    public static void removeItem(String category, ItemStack item) {
        getInfo(category).removeItem(item);
    }

    public static ItemStack[] generateStacks(Random rand, ItemStack source, int min, int max) {
        int count = min + rand.nextInt(Math.max(0, max - min) + 1); // asked for a single amount too: what is built next draws from the same numbers
        if (mcc$none(source)) return new ItemStack[0];
        if (count > source.getMaxStackSize()) { // more than a stack holds: one by one
            ItemStack[] single = new ItemStack[count];
            for (int i = 0; i < count; i++) {
                single[i] = source.copy();
                single[i].setCount(1);
            }
            return single;
        }
        ItemStack s = source.copy();
        s.setCount(count);
        return new ItemStack[] {s};
    }

    public static ItemStack getOneItem(String category, Random rand) {
        return getInfo(category).getOneItem(rand);
    }

    public void addItem(WeightedRandomChestContent item) {
        synchronized (contents) {
            contents.add(item);
        }
    }

    public void removeItem(ItemStack item) {
        synchronized (contents) {
            contents.removeIf(c -> c.theItemId != null && item != null && item.mcc$item() == c.theItemId.mcc$item()
                    && (item.getItemDamage() == c.theItemId.getItemDamage() || item.getItemDamage() == 32767)); // the wildcard
        }
    }

    public ArrayList<WeightedRandomChestContent> getItems(Random rnd) {
        java.util.List<WeightedRandomChestContent> rolled = new ArrayList<>();
        synchronized (contents) {
            for (WeightedRandomChestContent c : contents) {
                if (c == null || mcc$none(c.theItemId)) continue;
                WeightedRandomChestContent n = mcc$roll(c, rnd);
                if (n != null) rolled.add(n);
            }
        }
        return new CategoryItems(category, rolled);
    }

    /** One roll of an entry through its item's {@code getChestGenBase}; a hook that fails keeps the entry as registered. */
    private WeightedRandomChestContent mcc$roll(WeightedRandomChestContent entry, Random rnd) {
        var item = entry.theItemId.mcc$item();
        try {
            return item.getChestGenBase(this, rnd, entry);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL,
                    org.kylebeep.legacyconnector.core.degraded.DegradedOwners.of(item.getClass()),
                    "getChestGenBase " + item.getClass().getName(), () -> "getChestGenBase failed, the entry is used unchanged: " + e);
            return entry;
        }
    }

    public int getCount(Random rand) {
        return countMin < countMax ? countMin + rand.nextInt(countMax - countMin) : countMin;
    }

    public ItemStack getOneItem(Random rand) {
        ArrayList<WeightedRandomChestContent> items = getItems(rand);
        if (items.isEmpty()) return ItemStack.EMPTY;
        WeightedRandomChestContent item = WeightedRandom.getRandomItem(rand, items);
        ItemStack[] stacks = generateStacks(rand, item.theItemId, item.minStackSize, item.maxStackSize);
        return stacks.length > 0 ? stacks[0] : ItemStack.EMPTY;
    }

    public int getMin() {
        return countMin;
    }

    public int getMax() {
        return countMax;
    }

    public void setMin(int value) {
        countMin = value;
    }

    public void setMax(int value) {
        countMax = value;
    }

    @Override
    public String toString() {
        return "ChestGenHooks{" + category + ", " + contents.size() + " entries}";
    }
}
