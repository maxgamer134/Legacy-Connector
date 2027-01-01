package legacyconnector.v1_12_2.net.minecraftforge.oredict;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.v1_12_2.bridge.OreList1122;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;

/** The 1.12.2 ore dictionary: names to stacks (metadata {@link #WILDCARD_VALUE} matches any). */
public class OreDictionary {
    public static final int WILDCARD_VALUE = Short.MAX_VALUE;
    /** The list returned for names nobody registered (shared; mods compare against it). */
    public static final NonNullList<ItemStack> EMPTY_LIST = NonNullList.create();

    private static final List<String> ID_TO_NAME = new ArrayList<>();
    private static final Map<String, Integer> NAME_TO_ID = new HashMap<>();
    /** Names that have a number only because a modern item's tag says so and an old mod asked for that item's names as it loaded. */
    private static final java.util.Set<String> ONLY_TAGS = new java.util.HashSet<>();
    /** The lists of {@link #mcc$old$getOres}, by the list they stand for. */
    private static final Map<NonNullList<ItemStack>, NonNullList<ItemStack>> OLD_VIEWS = new java.util.IdentityHashMap<>();
    /** Index = ore id, like Forge's field of the same name (mods remove an ore by reflection: RebornCore's OreUtil.remove replaces the list at the id). */
    private static final List<NonNullList<ItemStack>> idToStack = new org.kylebeep.legacyconnector.v1_12_2.bridge.OreIndex1122();
    /** Forge's second table of the same lists, and its other names of the two maps (CraftTweaker reads them by reflection, #393). */
    @SuppressWarnings("unused")
    private static final List<NonNullList<ItemStack>> idToStackUn = idToStack;
    @SuppressWarnings("unused")
    private static final List<String> idToName = ID_TO_NAME;
    @SuppressWarnings("unused")
    private static final Map<String, Integer> nameToId = NAME_TO_ID;

    /** The stacks Forge registered itself, by identity. */
    private static final java.util.Set<ItemStack> FORGES = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    static {
        VanillaOres.register();
        for (var list : idToStack) FORGES.addAll(OreList1122.registered(list));
        // modern ore blocks join the dictionary once tags are bound, as in the 1.7.10 one
        org.kylebeep.legacyconnector.v1_12_2.bridge.ModernOres1122.init();
    }

    /** Phantom: Forge's item key to ore ids table (key: item id, or item id | (damage + 1) << 16 for one damage). */
    @Deprecated private static Map<Integer, List<Integer>> stackToId;

    /**
     * Live view: reads the ore lists each time; putting key -> ore ids registers the keyed stack under those ores (as a mod editing Forge's
     * table meant), removing a key takes the stack off its ores.
     */
    public static Map<Integer, List<Integer>> mcc$get$stackToId() {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(OreDictionary::mcc$stackTable, (key, ids) -> {
            ItemStack stack = mcc$stackOfKey(key);
            if (stack == null || ids == null) return;
            for (Integer id : ids) if (id != null && id >= 0 && id < ID_TO_NAME.size()) registerOre(getOreName(id), stack);
        }, key -> {
            ItemStack stack = mcc$stackOfKey(key);
            if (stack == null) return;
            synchronized (OreDictionary.class) {
                for (var list : idToStack) OreList1122.registered(list).removeIf(s -> s != null && !s.isEmpty() && s.getItem() == stack.getItem() && s.getItemDamage() == stack.getItemDamage());
            }
        });
    }

    private static ItemStack mcc$stackOfKey(Integer key) {
        if (key == null) return null;
        var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getItemById(key & 0xFFFF);
        if (item == null) return null;
        int meta = (key >>> 16) == 0 ? WILDCARD_VALUE : (key >>> 16) - 1;
        return new ItemStack(item, 1, meta);
    }

    private static synchronized Map<Integer, List<Integer>> mcc$stackTable() {
        Map<Integer, List<Integer>> out = new HashMap<>();
        for (int oreId = 0; oreId < idToStack.size(); oreId++) {
            for (ItemStack ore : OreList1122.registered(idToStack.get(oreId))) {
                if (ore == null || ore.isEmpty() || ore.getItem() == null) continue;
                int item = legacyconnector.v1_12_2.net.minecraft.item.Item.getIdFromItem(ore.getItem());
                int key = ore.getItemDamage() == WILDCARD_VALUE ? item : item | ((ore.getItemDamage() + 1) << 16);
                List<Integer> ids = out.computeIfAbsent(key, k -> new ArrayList<>());
                if (!ids.contains(oreId)) ids.add(oreId);
            }
        }
        return out;
    }

    /** The number of a name a modern item's tag gives. */
    private static synchronized int mcc$idOfTag(String name) {
        Integer id = NAME_TO_ID.get(name);
        if (id != null) return id;
        int made = getOreID(name);
        if (org.kylebeep.legacyconnector.core.tags.StartTags.answering()) ONLY_TAGS.add(name);
        return made;
    }

    /**
     * {@link #getOres(String)} for a mod that registers its own block or item when the name has none (the loader sends those questions here,
     * {@code OreRegistrationQuestions}): while old mods load, without what modern mods' tag files say, so the block a world already holds stays registered
     * beside a modern mod with the same metal. Once the tags are bound the list has the modern items like any other.
     */
    public static NonNullList<ItemStack> mcc$old$getOres(String name) {
        return mcc$old$getOres(name, true);
    }

    public static NonNullList<ItemStack> mcc$old$getOres(String name, boolean alwaysCreateEntry) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return getOres(name, alwaysCreateEntry);
        synchronized (OreDictionary.class) {
            Integer id = alwaysCreateEntry ? Integer.valueOf(getOreID(name)) : NAME_TO_ID.get(name);
            return mcc$oldView(id != null ? mcc$list(id) : new OreList1122(name, new ArrayList<>()));
        }
    }

    public static NonNullList<ItemStack> mcc$old$getOres(Integer id) {
        NonNullList<ItemStack> list = getOres(id);
        return list == EMPTY_LIST || !org.kylebeep.legacyconnector.core.tags.StartTags.answering() ? list : mcc$oldView(list);
    }

    private static synchronized NonNullList<ItemStack> mcc$oldView(NonNullList<ItemStack> list) {
        return list instanceof OreList1122 own ? OLD_VIEWS.computeIfAbsent(list, l -> own.old()) : list;
    }

    public static boolean mcc$old$doesOreNameExist(String name) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return doesOreNameExist(name);
        synchronized (OreDictionary.class) {
            if (NAME_TO_ID.containsKey(name) && !ONLY_TAGS.contains(name)) return true;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.foreignOreNames().contains(name);
    }

    public static String[] mcc$old$getOreNames() {
        String[] all = getOreNames();
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return all;
        synchronized (OreDictionary.class) {
            return ONLY_TAGS.isEmpty() ? all : java.util.Arrays.stream(all).filter(n -> !ONLY_TAGS.contains(n)).toArray(String[]::new);
        }
    }

    public static int[] mcc$old$getOreIDs(ItemStack stack) {
        return getOreIDs(stack, !org.kylebeep.legacyconnector.core.tags.StartTags.answering());
    }

    public static synchronized int getOreID(String name) {
        ONLY_TAGS.remove(name); // somebody uses the name itself
        Integer id = NAME_TO_ID.get(name);
        if (id == null) {
            id = ID_TO_NAME.size();
            ID_TO_NAME.add(name);
            NAME_TO_ID.put(name, id);
            idToStack.add(new OreList1122(name, new ArrayList<>()));
        }
        return id;
    }

    /** Forge rebuilt its stack-to-ids cache after registry changes; ids here are looked up from the live lists, so there is nothing to rebuild. */
    public static void rebakeMap() {
    }

    public static synchronized String getOreName(int id) {
        return id >= 0 && id < ID_TO_NAME.size() ? ID_TO_NAME.get(id) : "Unknown";
    }

    public static String[] getOreNames() {
        // names other legacy versions registered (CrossOreDict) get ids here too; looked up outside the lock, as the other versions lock theirs
        for (String name : org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.foreignOreNames()) getOreID(name);
        synchronized (OreDictionary.class) {
            return ID_TO_NAME.toArray(new String[0]);
        }
    }

    public static boolean doesOreNameExist(String name) {
        synchronized (OreDictionary.class) {
            if (NAME_TO_ID.containsKey(name)) return true;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.foreignOreNames().contains(name)
                || org.kylebeep.legacyconnector.v1_12_2.bridge.ModernOres1122.has(name);
    }

    public static int[] getOreIDs(ItemStack stack) {
        return getOreIDs(stack, true);
    }

    private static int[] getOreIDs(ItemStack stack, boolean tags) {
        int[] own = ownOreIDs(stack);
        if (stack == null || stack.isEmpty()) return own;
        java.util.Set<String> foreign = new java.util.LinkedHashSet<>(org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.foreignOreNames(stack));
        // the names of the item's modern tags (a modern mod's copper ingot in c:ingots/copper is ingotCopper), as the 1.7.10 dictionary has it
        if (tags) foreign.addAll(org.kylebeep.legacyconnector.v1_12_2.bridge.ModernOres1122.namesOf(stack));
        if (foreign.isEmpty()) return own;
        java.util.LinkedHashSet<Integer> ids = new java.util.LinkedHashSet<>();
        for (int id : own) ids.add(id);
        for (String name : foreign) if (!mcc$tookOut(name, stack)) ids.add(mcc$idOfTag(name));
        return ids.stream().mapToInt(Integer::intValue).toArray();
    }

    private static org.kylebeep.legacyconnector.v1_12_2.bridge.OreIndex1122 index() {
        return (org.kylebeep.legacyconnector.v1_12_2.bridge.OreIndex1122) idToStack;
    }

    /** A mod put a stack in the name's list itself. */
    public static synchronized void mcc$put(String name, ItemStack stack) {
        Integer id = NAME_TO_ID.get(name);
        if (id != null) index().put(id, stack);
    }

    private static synchronized int[] ownOreIDs(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new int[0];
        List<Integer> ids = new ArrayList<>();
        java.util.BitSet some = index().idsWith(stack.getItem());
        for (int oreId = some.nextSetBit(0); oreId >= 0; oreId = some.nextSetBit(oreId + 1)) {
            for (ItemStack ore : OreList1122.registered(idToStack.get(oreId))) {
                if (!ore.isEmpty() && itemMatches(ore, stack, false)) {
                    ids.add(oreId);
                    break;
                }
            }
        }
        int[] out = new int[ids.size()];
        for (int i = 0; i < out.length; i++) out[i] = ids.get(i);
        return out;
    }

    /** The name's list itself, as Forge answers: the same object each time, see {@link OreList1122}. */
    public static NonNullList<ItemStack> getOres(String name) {
        return getOres(name, true);
    }

    public static NonNullList<ItemStack> getOres(String name, boolean alwaysCreateEntry) {
        Integer id;
        synchronized (OreDictionary.class) {
            id = alwaysCreateEntry ? Integer.valueOf(getOreID(name)) : NAME_TO_ID.get(name);
        }
        // a name only another version or a modern tag knows gets no id by being asked for
        NonNullList<ItemStack> out = id != null ? mcc$list(id) : new OreList1122(name, new ArrayList<>());
        // what is registered answers for itself: only a name without any asks the tags
        if (!mcc$registered(id) && out.isEmpty()) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("ore", String.valueOf(name));
            if (id == null) return EMPTY_LIST;
        }
        return out;
    }

    private static synchronized boolean mcc$registered(Integer id) {
        if (id != null) for (ItemStack s : OreList1122.registered(idToStack.get(id))) if (s != null && !s.isEmpty()) return true;
        return false;
    }

    /** {@link #getOres(String)} for a recipe that only keeps the list: nothing is looked up yet, so an empty name is not reported as missed. */
    static NonNullList<ItemStack> mcc$view(String name) {
        return mcc$list(getOreID(name));
    }

    private static synchronized NonNullList<ItemStack> mcc$list(int id) {
        NonNullList<ItemStack> list = idToStack.get(id);
        if (list instanceof OreList1122) return list;
        // a mod put a list of its own at the id
        NonNullList<ItemStack> own = new OreList1122(ID_TO_NAME.get(id), list);
        idToStack.set(id, own);
        return own;
    }

    /** Whether a mod took a stack that another version or a modern tag gives the name out of the name's list. */
    public static synchronized boolean mcc$tookOut(String name, ItemStack stack) {
        Integer id = NAME_TO_ID.get(name);
        return id != null && idToStack.get(id) instanceof OreList1122 list && list.tookOut(stack);
    }

    /** The ore id's list, as {@link #getOres(String)}. */
    public static NonNullList<ItemStack> getOres(Integer id) {
        synchronized (OreDictionary.class) {
            return id == null || id < 0 || id >= idToStack.size() ? EMPTY_LIST : mcc$list(id);
        }
    }

    /** Whether a stack of {@link #getOres(String)} matches, without building that list: a grid asks every ore recipe of the registry. */
    public static boolean mcc$matches(String name, ItemStack input) {
        synchronized (OreDictionary.class) {
            Integer id = NAME_TO_ID.get(name);
            if (id != null) for (ItemStack s : OreList1122.registered(idToStack.get(id))) if (!s.isEmpty() && itemMatches(s, input, false)) return true;
        }
        if (mcc$tookOut(name, input)) return false;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CrossVersion1122.matchesForeign(name, input)
                || org.kylebeep.legacyconnector.v1_12_2.bridge.ModernOres1122.matches(name, input);
    }

    /** Whether the stack has the name because a mod registered it, not from Forge's own list. */
    public static synchronized boolean mcc$addedByMod(String name, ItemStack input) {
        Integer id = NAME_TO_ID.get(name);
        if (id == null) return false;
        boolean added = false;
        for (ItemStack s : OreList1122.registered(idToStack.get(id))) {
            if (s.isEmpty() || !itemMatches(s, input, false)) continue;
            if (FORGES.contains(s)) return false;
            added = true;
        }
        return added;
    }

    public static boolean itemMatches(ItemStack target, ItemStack input, boolean strict) {
        if (input.isEmpty() && !target.isEmpty() || !input.isEmpty() && target.isEmpty()) return false;
        if (target.getItem() != input.getItem()) return false;
        int wanted = target.getMetadata(), given = input.getMetadata(); // Forge asked the items
        return wanted == given || wanted == WILDCARD_VALUE && !strict;
    }

    public static boolean containsMatch(boolean strict, List<ItemStack> inputs, ItemStack... targets) {
        for (ItemStack input : inputs) for (ItemStack target : targets) if (itemMatches(target, input, strict)) return true;
        return false;
    }

    public static void registerOre(String name, Item ore) {
        registerOre(name, new ItemStack(ore));
    }

    public static void registerOre(String name, Block ore) {
        registerOre(name, new ItemStack(ore));
    }

    public static void registerOre(String name, ItemStack ore) {
        ore = org.kylebeep.legacyconnector.v1_10_2.bridge.ZeroSizeStacks1102.ingredient(ore);
        if (ore == null || ore.isEmpty()) return;
        int id = getOreID(name);
        ItemStack stored;
        synchronized (OreDictionary.class) {
            List<ItemStack> registered = OreList1122.registered(idToStack.get(id));
            for (ItemStack have : registered) if (ItemStack.areItemsEqual(have, ore)) return;
            stored = ore.copy();
            registered.add(stored);
            index().put(id, stored);
            if (idToStack.get(id) instanceof OreList1122 list) list.registering(ore);
        }
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.12.2");
        MinecraftForge.EVENT_BUS.post(new OreRegisterEvent(name, stored)); // as Forge: a listener sees the stack in the list
    }

    public static synchronized Map<String, List<ItemStack>> mcc$registrations() {
        Map<String, List<ItemStack>> out = new LinkedHashMap<>();
        for (int i = 0; i < idToStack.size(); i++) {
            List<ItemStack> live = new ArrayList<>();
            for (ItemStack s : OreList1122.registered(idToStack.get(i))) if (!s.isEmpty()) live.add(s);
            out.put(ID_TO_NAME.get(i), live);
        }
        return out;
    }

    public static class OreRegisterEvent extends Event {
        private final String name;
        private final ItemStack ore;

        public OreRegisterEvent(String name, ItemStack ore) {
            this.name = name;
            this.ore = ore;
        }

        public String getName() {
            return name;
        }

        public ItemStack getOre() {
            return ore;
        }
    }

    /** Forge's NonNullList form of {@link #containsMatch(boolean, List, ItemStack...)}. */
    public static boolean containsMatch(boolean strict, legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> inputs, ItemStack... targets) {
        return containsMatch(strict, (List<ItemStack>) inputs, targets);
    }
}
