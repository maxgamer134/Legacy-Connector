package legacyconnector.v1_7_10.net.minecraftforge.common;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;

/**
 * Forge 1.7.10 structure-chest loot categories. Legacy code reads the game's own items ({@code GameChests1710}) and the mods' additions; the additions
 * become an extra pool of the modern loot table of the same structure ({@code ChestLootBridge1710}), which has the game's items already; one of those that a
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

    private static final HashMap<String, ChestGenHooks> chestInfo = new HashMap<>();

    private final String category;
    private int countMin;
    private int countMax;
    private final ArrayList<WeightedRandomChestContent> contents = new ArrayList<>();
    /** Those of {@link #contents} that are the game's own. */
    private final java.util.Set<WeightedRandomChestContent> mcc$ofTheGame = new it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet<>(); // by identity, in the order of the list

    /** Weight of the game's own items in the list an entry was written for, where that is not 1.7.10's ({@code OldDungeons}). */
    private final Map<WeightedRandomChestContent, Integer> mcc$totals = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /** The dungeon's items of the versions before 1.6 that a mod took out: "total:place in the list". */
    private final java.util.Set<String> mcc$oldGone = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** What the game's own items weigh together in 1.7.10. */
    private final int mcc$now;

    public ChestGenHooks(String category) {
        this.category = category;
        this.mcc$now = org.kylebeep.legacyconnector.core.worldgen.OldChestDraws.of1710(category).weight();
    }

    public ChestGenHooks(String category, WeightedRandomChestContent[] items, int min, int max) {
        this(category);
        for (WeightedRandomChestContent i : items) contents.add(i);
        this.countMin = min;
        this.countMax = max;
    }

    public static synchronized ChestGenHooks getInfo(String category) {
        ChestGenHooks info = chestInfo.get(category);
        if (info == null) {
            info = new ChestGenHooks(category);
            var draws = org.kylebeep.legacyconnector.core.worldgen.OldChestDraws.of1710(category);
            if (draws.weight() > 0) { // a category of the game; one of a mod draws nothing until the mod says how often
                info.countMin = draws.min();
                info.countMax = draws.max();
                java.util.Collections.addAll(info.contents, org.kylebeep.legacyconnector.v1_7_10.bridge.GameChests1710.of(category));
                info.mcc$ofTheGame.addAll(info.contents);
            }
            chestInfo.put(category, info);
        }
        return info;
    }

    public static ItemStack[] generateStacks(Random rand, ItemStack source, int min, int max) {
        int count = min + rand.nextInt(Math.max(0, max - min) + 1); // asked for a single amount too: what is built next draws from the same numbers
        if (source.getItem() == null) return new ItemStack[0];
        if (count > source.getMaxStackSize()) { // more than a stack holds: one by one
            ItemStack[] single = new ItemStack[count];
            for (int i = 0; i < count; i++) {
                single[i] = source.copy();
                ItemStack.mcc$set$stackSize(single[i], 1);
            }
            return single;
        }
        ItemStack s = source.copy();
        ItemStack.mcc$set$stackSize(s, count);
        return new ItemStack[] {s};
    }

    public static WeightedRandomChestContent[] getItems(String category, Random rnd) {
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

    public static ItemStack getOneItem(String category, Random rand) {
        return getInfo(category).getOneItem(rand);
    }

    public void addItem(WeightedRandomChestContent item) {
        mcc$add(item, mcc$callers());
    }

    /** What the game's own items weighed together in this chest in the version of the mod that calls. */
    private int mcc$callers() {
        return org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons.callers(category, mcc$now);
    }

    /** Adds an entry whose weight counts beside game items weighing {@code total} together. */
    public void mcc$add(WeightedRandomChestContent item, int total) {
        if (item != null && mcc$total(item) != total && contents.stream().anyMatch(c -> c == item)) { // the same object by a mod of another version
            mcc$add(new WeightedRandomChestContent(item.theItemId, item.theMinimumChanceToGenerateItem, item.theMaximumChanceToGenerateItem, item.itemWeight), total);
            return;
        }
        contents.add(item);
        if (total != mcc$now) mcc$totals.put(item, total);
        else mcc$totals.remove(item);
    }

    public int mcc$total(WeightedRandomChestContent item) {
        return mcc$totals.getOrDefault(item, mcc$now);
    }

    public void mcc$removeIf(java.util.function.Predicate<WeightedRandomChestContent> which) {
        contents.removeIf(c -> c != null && which.test(c));
        if (!DUNGEON_CHEST.equals(category)) return;
        for (int total : org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons.OLD) {
            var game = org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons.game(total);
            for (int i = 0; i < game.length; i++) if (which.test(game[i])) mcc$oldGone.add(total + ":" + i);
        }
    }

    /** The dungeon's entries as a mod of that total's version saw them (any other chest's as they are): its game's items, less those a mod took out, and the mods', each as common as it was written. */
    public java.util.List<WeightedRandomChestContent> mcc$list(int total) {
        ArrayList<WeightedRandomChestContent> out = new ArrayList<>(contents.size());
        boolean dungeon = DUNGEON_CHEST.equals(category), own = !dungeon || total == mcc$now;
        if (!own) {
            var game = org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons.game(total);
            for (int i = 0; i < game.length; i++) if (!mcc$oldGone.contains(total + ":" + i)) out.add(game[i]);
        }
        for (WeightedRandomChestContent c : contents) {
            if (c == null || c.theItemId == null || !own && mcc$ofTheGame.contains(c)) continue;
            int written = dungeon ? mcc$total(c) : total;
            out.add(written == total || c.itemWeight <= 0 ? c : new WeightedRandomChestContent(c.theItemId, c.theMinimumChanceToGenerateItem,
                    c.theMaximumChanceToGenerateItem, (int) Math.max(1, Math.round((double) c.itemWeight * total / written))));
        }
        return out;
    }

    private static boolean mcc$sameItem(WeightedRandomChestContent c, WeightedRandomChestContent game) {
        if (c == game) return true;
        if (c.theItemId == null || game.theItemId == null) return false;
        var item = game.theItemId.getItem();
        return c.theItemId.getItem() == item && c.theItemId.getItemDamage() == game.theItemId.getItemDamage()
                && (!c.theItemId.hasTagCompound() || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemEnchantedBook); // getItems enchants the book
    }

    public void removeItem(ItemStack item) {
        if (item == null) return;
        mcc$removeIf(c -> c.theItemId != null && (item.isItemEqual(c.theItemId)
                || item.getItemDamage() == 32767 && item.getItem() == c.theItemId.getItem())); // the wildcard
    }

    /**
     * As Forge: each entry's item may replace it for this roll ({@code Item.getChestGenBase}: Advanced Lightsabers gives its crystals and
     * lightsaber parts a random colour or kind there; without it every chest held the same one), or drop it by answering null.
     */
    public WeightedRandomChestContent[] getItems(Random rnd) {
        return mcc$items(rnd, mcc$callers());
    }

    private WeightedRandomChestContent[] mcc$items(Random rnd, int total) {
        ArrayList<WeightedRandomChestContent> rolled = new ArrayList<>(contents.size());
        for (WeightedRandomChestContent c : mcc$list(total)) {
            if (c.theItemId.getItem() == null) continue;
            WeightedRandomChestContent n = mcc$roll(c, rnd);
            if (n != null) rolled.add(n);
        }
        WeightedRandomChestContent[] out = rolled.toArray(new WeightedRandomChestContent[0]);
        MCC$CATEGORIES.put(out, category);
        return out;
    }

    /** One roll of an entry through its item's {@code getChestGenBase}; a hook that fails keeps the entry as registered. */
    public WeightedRandomChestContent mcc$roll(WeightedRandomChestContent entry, Random rnd) {
        if (entry == null || entry.theItemId == null || entry.theItemId.getItem() == null) return entry;
        try {
            return entry.theItemId.getItem().getChestGenBase(this, rnd, entry);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL,
                    org.kylebeep.legacyconnector.core.degraded.DegradedOwners.of(entry.theItemId.getItem().getClass()),
                    "getChestGenBase " + entry.theItemId.getItem().getClass().getName(), () -> "getChestGenBase failed, the entry is used unchanged: " + e);
            return entry;
        }
    }

    /** A category if a mod asked for it, else null (none is made). */
    public static synchronized ChestGenHooks mcc$existing(String category) {
        return chestInfo.get(category);
    }

    /** The entries mods added, before any item's roll. One of the game that a mod took out and put back is none. */
    public java.util.List<WeightedRandomChestContent> mcc$contents() {
        return mcc$changes().added();
    }

    /** What mods made of the list. */
    public org.kylebeep.legacyconnector.core.worldgen.OldChestList<WeightedRandomChestContent> mcc$changes() {
        return org.kylebeep.legacyconnector.core.worldgen.OldChestList.read(mcc$game(), contents, mcc$kind);
    }

    /** The mods' entries for an item of the game. */
    public java.util.List<WeightedRandomChestContent> mcc$putBack(WeightedRandomChestContent game) {
        return contents.stream().filter(c -> c != null && !mcc$ofTheGame.contains(c) && mcc$sameItem(c, game)).toList();
    }

    /** The game's own entries, whether still in the list or not. */
    public java.util.Collection<WeightedRandomChestContent> mcc$game() {
        return mcc$ofTheGame;
    }

    public final org.kylebeep.legacyconnector.core.worldgen.OldChestList.Kind<WeightedRandomChestContent> mcc$kind =
            new org.kylebeep.legacyconnector.core.worldgen.OldChestList.Kind<>() {
        /** The game's entry of the item in the list the mod's version had, where that is another one. */
        private WeightedRandomChestContent older(WeightedRandomChestContent entry) {
            int total = mcc$total(entry);
            if (total == mcc$now || !DUNGEON_CHEST.equals(category)) return null;
            for (var g : org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons.game(total)) if (mcc$sameItem(entry, g)) return g;
            return null;
        }

        @Override
        public boolean sameItem(WeightedRandomChestContent entry, WeightedRandomChestContent game) {
            return mcc$sameItem(entry, game);
        }

        @Override
        public boolean sameNumber(WeightedRandomChestContent entry, WeightedRandomChestContent game) {
            var g = older(entry);
            if (g == null) g = game;
            return entry.theMinimumChanceToGenerateItem == g.theMinimumChanceToGenerateItem && entry.theMaximumChanceToGenerateItem == g.theMaximumChanceToGenerateItem;
        }

        @Override
        public double weight(WeightedRandomChestContent game) {
            return game.itemWeight;
        }

        @Override
        public double weight(WeightedRandomChestContent entry, WeightedRandomChestContent game) {
            var g = older(entry);
            int total = mcc$total(entry);
            return g != null ? (double) entry.itemWeight * game.itemWeight / g.itemWeight : total == mcc$now ? entry.itemWeight : (double) entry.itemWeight * mcc$now / total;
        }
    };

    /** The entries but, once for each, those equal to one of {@code game}: a mod that writes a whole list hands the game's items over again. */
    public static java.util.List<WeightedRandomChestContent> mcc$without(java.util.List<WeightedRandomChestContent> entries,
            java.util.Collection<WeightedRandomChestContent> game) {
        ArrayList<WeightedRandomChestContent> left = new ArrayList<>(game), out = new ArrayList<>();
        for (WeightedRandomChestContent c : entries) {
            if (c == null) continue;
            int at = -1;
            for (int i = 0; i < left.size() && at < 0; i++) if (mcc$same(c, left.get(i))) at = i;
            if (at < 0) out.add(c);
            else left.remove(at);
        }
        return out;
    }

    private static boolean mcc$same(WeightedRandomChestContent c, WeightedRandomChestContent game) {
        return mcc$sameItem(c, game) && c.itemWeight == game.itemWeight && c.theMinimumChanceToGenerateItem == game.theMinimumChanceToGenerateItem
                && c.theMaximumChanceToGenerateItem == game.theMaximumChanceToGenerateItem;
    }

    /** The category of item lists handed out by {@link #getItems} (arrays compare by identity; entries go with the arrays). */
    private static final java.util.Map<WeightedRandomChestContent[], String> MCC$CATEGORIES =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The category an item list came from, or null (a list the mod built itself). */
    public static String mcc$categoryOf(WeightedRandomChestContent[] items) {
        return items == null ? null : MCC$CATEGORIES.get(items);
    }

    public int getCount(Random rand) {
        return countMin < countMax ? countMin + rand.nextInt(countMax - countMin) : countMin;
    }

    public ItemStack getOneItem(Random rand) {
        return mcc$one(rand, mcc$callers());
    }

    public ItemStack mcc$one(Random rand, int total) {
        WeightedRandomChestContent[] items = mcc$items(rand, total);
        if (items.length == 0) return null;
        WeightedRandomChestContent item = (WeightedRandomChestContent) WeightedRandom.getRandomItem(rand, items);
        ItemStack[] stacks = generateStacks(rand, item.theItemId, item.theMinimumChanceToGenerateItem, item.theMaximumChanceToGenerateItem);
        return stacks.length > 0 ? stacks[0] : null;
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
