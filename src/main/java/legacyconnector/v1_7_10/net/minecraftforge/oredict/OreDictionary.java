package legacyconnector.v1_7_10.net.minecraftforge.oredict;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event;
import org.kylebeep.legacyconnector.core.LiveArrayList;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;

/**
 * The Forge ore dictionary. Legacy registrations are kept here and exported as modern item tags
 * ({@code ingotCopper} -> {@code c:ingots/copper}) by {@link OreDictBridge}; lookups also see modern
 * items carrying the equivalent tag once tags are loaded, so legacy machines accept modern copper.
 * <p>
 * Every table is read and written under this class's lock: mods ask from threads of their own while others register, and asking for a name
 * nobody used makes it. Other versions' dictionaries, the bridges and event listeners are only called outside it.
 */
public class OreDictionary {
    /** Registrations of stacks whose block had no item yet (see {@link #drainPending}). */
    private static final List<Object[]> PENDING = new ArrayList<>();
    /** Whether {@link #PENDING} holds anything: read without the lock on every lookup. */
    private static volatile boolean pending;

    public static final int WILDCARD_VALUE = Short.MAX_VALUE;
    private static final List<String> idToName = new ArrayList<>();
    private static final Map<String, Integer> nameToId = new HashMap<>();
    /** Names that have a number only because a modern item's tag says so and an old mod asked for that item's names as it loaded. */
    private static final java.util.Set<String> ONLY_TAGS = new java.util.HashSet<>();
    /** The lists of {@link #mcc$old$getOres}, by ore id. */
    private static final Map<Integer, ArrayList<ItemStack>> OLD_VIEWS = new HashMap<>();
    private static final List<ArrayList<ItemStack>> idToStack = new ArrayList<>() {
        @Override
        public ArrayList<ItemStack> set(int id, ArrayList<ItemStack> list) {
            CHANGED.add(id); // a list a mod put in place of the dictionary's own tells nothing about its changes
            return super.set(id, list);
        }
    };
    /** The ids whose list was changed other than by registerOre: getOreIDs scans these alone, a pack has thousands of names. */
    private static final java.util.Set<Integer> CHANGED = new java.util.concurrent.ConcurrentSkipListSet<>();

    /** The registration list of one id. It is a plain list to the mods that read or change it by reflection. */
    private static final class Registered extends ArrayList<ItemStack> {
        private final transient int id;
        private transient boolean registering;

        Registered(int id) {
            this.id = id;
        }

        void register(ItemStack stack) {
            registering = true;
            try {
                super.add(stack);
            } finally {
                registering = false;
            }
        }

        private void changed() {
            if (!registering) CHANGED.add(id);
        }

        /** Another number after every change, also one a mod made through a view's field. */
        int version() {
            return modCount;
        }

        @Override
        public ItemStack set(int index, ItemStack stack) {
            ItemStack old = super.set(index, stack);
            modCount++;
            return old;
        }

        @Override
        public boolean add(ItemStack stack) {
            changed();
            return super.add(stack);
        }

        @Override
        public void add(int index, ItemStack stack) {
            changed();
            super.add(index, stack);
        }

        @Override
        public boolean addAll(java.util.Collection<? extends ItemStack> stacks) {
            changed();
            return super.addAll(stacks);
        }

        @Override
        public boolean addAll(int index, java.util.Collection<? extends ItemStack> stacks) {
            changed();
            return super.addAll(index, stacks);
        }

        @Override
        public ItemStack remove(int index) {
            changed();
            return super.remove(index);
        }

        @Override
        public boolean remove(Object stack) {
            changed();
            return super.remove(stack);
        }

        @Override
        public boolean removeAll(java.util.Collection<?> stacks) {
            changed();
            return super.removeAll(stacks);
        }

        @Override
        public boolean retainAll(java.util.Collection<?> stacks) {
            changed();
            return super.retainAll(stacks);
        }

        @Override
        public boolean removeIf(java.util.function.Predicate<? super ItemStack> filter) {
            changed();
            return super.removeIf(filter);
        }

        @Override
        protected void removeRange(int from, int to) {
            changed();
            super.removeRange(from, to);
        }

        @Override
        public void clear() {
            changed();
            super.clear();
        }
    }

    /** Forge's views of the lists, one per id: getOres hands out the same one each time, and mods keep it or read this field by reflection. */
    private static final List<ArrayList<ItemStack>> idToStackUn = new ArrayList<>();
    /** Whether writes to a view reach the registrations (see {@link #writable}); null until first asked. Tests set it. */
    static Boolean mcc$writable;
    /** How many stacks registerOre put in each id's list: a list of another size was changed by a mod directly (see getOreIDs). */
    private static final List<Integer> registeredCount = new ArrayList<>();
    /** Ore ids per item object and metadata (-1: any metadata), what registerOre put in the lists; getOreIDs reads it. */
    private static final Map<Item, Map<Integer, List<Integer>>> byItem = new HashMap<>();
    /** Forge's item-key to ore-ids map; mods that replace vanilla blocks read it by reflection. Key: item id | (damage + 1) << 16. */
    private static volatile Map<Integer, List<Integer>> stackToId = new HashMap<>();
    /** Ore ids registered for an item at any metadata (see getOreIDs). */
    private static final Map<Item, java.util.Set<Integer>> itemToIds = new HashMap<>();

    /** The kinds (see {@link #kind}) scripts took out of a name, by ore id: the name's tag and the other legacy versions do not bring them back. */
    private static final Map<Integer, java.util.Set<Object>> TAKEN_OUT = new java.util.concurrent.ConcurrentHashMap<>();
    /** Ore ids that show another id's list because a script mirrored it: MineTweaker put the one list at both ids. */
    private static final Map<Integer, Integer> SHOWN = new java.util.concurrent.ConcurrentHashMap<>();

    /** How many of each name's first stacks are the game's own. */
    private static final List<Integer> VANILLA_ENTRIES;

    static {
        OreDictBridge.registerVanillaDefaults();
        VANILLA_ENTRIES = List.copyOf(registeredCount);
    }

    /** The number of a name a modern item's tag gives. */
    private static synchronized int idOfTag(String name) {
        Integer id = nameToId.get(name);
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
    public static ArrayList<ItemStack> mcc$old$getOres(String name) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return getOres(name);
        drainPending();
        synchronized (OreDictionary.class) {
            int id = listOf(getOreID(name));
            return OLD_VIEWS.computeIfAbsent(id, i -> new UnmodifiableArrayList(idToName.get(i), idToStack.get(i), true));
        }
    }

    public static ArrayList<ItemStack> mcc$old$getOres(String name, boolean alwaysCreateEntry) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return getOres(name, alwaysCreateEntry);
        if (alwaysCreateEntry || name == null || numberOf(name) != null) return mcc$old$getOres(name);
        ArrayList<ItemStack> others = new ArrayList<>();
        org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, others);
        return others.isEmpty() ? EMPTY_LIST : new UnmodifiableArrayList(others);
    }

    public static ArrayList<ItemStack> mcc$old$getOres(Integer id) {
        String name;
        synchronized (OreDictionary.class) {
            name = id >= 0 && id < idToName.size() ? idToName.get(id) : null;
        }
        return name != null ? mcc$old$getOres(name) : EMPTY_LIST;
    }

    public static boolean mcc$old$doesOreNameExist(String name) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return doesOreNameExist(name);
        synchronized (OreDictionary.class) {
            if (nameToId.containsKey(name) && !ONLY_TAGS.contains(name)) return true;
        }
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames().contains(name);
    }

    public static String[] mcc$old$getOreNames() {
        String[] all = getOreNames();
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return all;
        synchronized (OreDictionary.class) {
            return ONLY_TAGS.isEmpty() ? all : java.util.Arrays.stream(all).filter(n -> !ONLY_TAGS.contains(n)).toArray(String[]::new);
        }
    }

    public static int[] mcc$old$getOreIDs(ItemStack stack) {
        if (!org.kylebeep.legacyconnector.core.tags.StartTags.answering()) return getOreIDs(stack);
        return stack == null || stack.getItem() == null ? new int[0] : findIds(stack, false);
    }

    public static int mcc$old$getOreID(ItemStack stack) {
        int[] ids = mcc$old$getOreIDs(stack);
        return ids.length == 0 ? -1 : ids[0];
    }

    public static synchronized int getOreID(String name) {
        ONLY_TAGS.remove(name); // somebody uses the name itself
        Integer id = nameToId.get(name);
        if (id == null) {
            idToName.add(name);
            id = idToName.size() - 1;
            nameToId.put(name, id);
            Registered list = new Registered(id);
            idToStack.add(list);
            idToStackUn.add(new UnmodifiableArrayList(name, list));
            registeredCount.add(0);
        }
        return id;
    }

    public static synchronized String getOreName(int id) {
        return id >= 0 && id < idToName.size() ? idToName.get(id) : "Unknown";
    }

    public static String[] getOreNames() {
        for (String name : org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames()) getOreID(name);
        synchronized (OreDictionary.class) {
            return idToName.toArray(new String[0]);
        }
    }

    /**
     * Forge's lookup: the ids registered for the stack's item at any metadata and at its own metadata ({@code stackToId}), in id order.
     * A mod can change a registration list directly (DragonAPI reaches it through the {@code list} field of {@link #getOres}'s result); an
     * id whose list no longer has the size registerOre left is decided by scanning that list, as before.
     */
    public static int[] getOreIDs(ItemStack stack) {
        int[] ids = idsOf(stack);
        return ids.length == 0 ? ids : ids.clone();
    }

    /** One item at one metadata; the modern item tells apart what a legacy item number stands for. */
    private record Kind(Item item, int damage, net.minecraft.world.item.Item modern) {}

    /** What {@link #getOreIDs} answered while {@link #mcc$stamp} stayed the same. */
    private record Known(long stamp, Map<Kind, int[]> ids) {}

    private static volatile Known known = new Known(-1, Map.of());
    private static final int KNOWN_LIMIT = 100_000;

    /**
     * Forge read the ids from a table; here they also come from the modern item's tags, so an answer is kept once the tags are bound: recipe viewers and
     * recipe lookups ask for the same items hundreds of thousands of times. Do not change the array.
     */
    private static int[] idsOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return new int[0];
        net.minecraft.world.item.Item modern = OreDictBridge.tagGeneration() == 0 ? null : modernItemOf(stack);
        if (modern == null || listsChangedByMods()) return findIds(stack);
        long stamp = mcc$stamp();
        Known now = known;
        if (now.stamp != stamp || now.ids.size() > KNOWN_LIMIT) known = now = new Known(stamp, new java.util.concurrent.ConcurrentHashMap<>());
        Kind kind = new Kind(stack.getItem(), stack.getItemDamage(), modern);
        int[] ids = now.ids.get(kind);
        if (ids == null) {
            ids = findIds(stack);
            if (stamp == mcc$stamp()) now.ids.put(kind, ids);
        }
        return ids;
    }

    /** The item the stack's subtype has in this game, null while it has none. */
    private static net.minecraft.world.item.Item modernItemOf(ItemStack stack) {
        net.minecraft.world.item.ItemStack modern = stack.mcc$modern();
        return modern == null || modern.getItem() == net.minecraft.world.item.Items.AIR ? null : modern.getItem();
    }

    private static boolean listsChangedByMods() {
        if (CHANGED.isEmpty()) return false;
        synchronized (OreDictionary.class) {
            for (int i : CHANGED) if (idToStack.get(i).size() != registeredCount.get(i)) return true;
        }
        return false;
    }

    private static int[] findIds(ItemStack stack) {
        return findIds(stack, true);
    }

    private static int[] findIds(ItemStack stack, boolean tags) {
        drainPending(); // registrations made before their block had an item (Forestry's ores) count too
        java.util.TreeSet<Integer> found = new java.util.TreeSet<>();
        Item item = stack.getItem();
        int damage = stack.getItemDamage();
        java.util.Set<Integer> own;
        Map<Integer, List<ItemStack>> changed = null; // by a mod directly
        synchronized (OreDictionary.class) {
            Map<Integer, List<Integer>> forItem = byItem.get(item);
            if (forItem != null) {
                List<Integer> any = forItem.get(-1);
                if (any != null) found.addAll(any);
                List<Integer> exact = damage == WILDCARD_VALUE ? null : forItem.get(damage);
                if (exact != null) found.addAll(exact);
            }
            java.util.Set<Integer> ids = itemToIds.get(item);
            own = ids == null ? java.util.Set.of() : java.util.Set.copyOf(ids);
            for (int i : CHANGED) {
                ArrayList<ItemStack> list = idToStack.get(i);
                if (list.size() == registeredCount.get(i)) continue;
                if (changed == null) changed = new HashMap<>();
                changed.put(i, new ArrayList<>(list));
            }
        }
        if (changed != null) changed.forEach((id, list) -> {
            found.remove(id);
            for (ItemStack s : list) {
                if (itemMatches(s, stack, false)) {
                    found.add(id);
                    break;
                }
            }
        });
        List<Integer> out = new ArrayList<>(found);
        // What a script took out of a name stays out, whatever the item is tagged with.
        // Names from the modern item's tags (a modern mod's or vanilla's copper in c:ingots/copper). Tags cannot tell metadata apart: a
        // name this item was registered under at some metadata is in the tag of the whole item (Mariculture's materials item carried every
        // one of its subtypes' names, dyes included, on each subtype), and the metadata-exact entries above have already answered for it.
        if (tags) for (String name : OreDictBridge.modernNamesFor(stack)) {
            int id = idOfTag(name);
            if (own.contains(id) || tookOut(id, stack)) continue;
            if (!out.contains(id)) out.add(id);
        }
        for (String name : org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames(stack)) {
            int id = getOreID(name);
            if (!out.contains(id) && !tookOut(id, stack)) out.add(id);
        }
        return shown(out).stream().mapToInt(Integer::intValue).toArray();
    }

    /** The id whose list this one shows: itself, unless a script mirrored another name to it. */
    private static int listOf(int id) {
        return SHOWN.isEmpty() ? id : SHOWN.getOrDefault(id, id);
    }

    /** The ids that show the lists of these ids. */
    private static List<Integer> shown(List<Integer> lists) {
        if (SHOWN.isEmpty()) return lists;
        List<Integer> out = new ArrayList<>();
        for (int id : lists) if (listOf(id) == id) out.add(id);
        for (var e : new java.util.TreeMap<>(SHOWN).entrySet()) if (lists.contains(e.getValue())) out.add(e.getKey());
        return out;
    }

    private static Object kind(ItemStack stack) {
        return List.of(stack.getItem(), stack.getItemDamage());
    }

    /** Whether a script took the stack's kind out of the id's list. */
    private static boolean tookOut(int id, ItemStack stack) {
        java.util.Set<Object> out = TAKEN_OUT.get(id);
        if (out == null || out.isEmpty() || stack == null || stack.getItem() == null) return false;
        Item item = stack.getItem();
        if (out.contains(kind(stack)) || out.contains(List.of(item, WILDCARD_VALUE))) return true;
        // a tag holds the item, not its damage: a worn tool, and any metadata of an item with one kind, is what was taken out
        return (stack.getItemDamage() == WILDCARD_VALUE || !item.getHasSubtypes()) && out.contains(List.of(item, 0));
    }

    /** The number a name has, null for a name nobody used. */
    private static synchronized Integer numberOf(String name) {
        return nameToId.get(name);
    }

    /** Whether the items of the name's own tag stay out of it: a script took the stack out, or the name shows another one's list. */
    public static boolean mcc$refuses(String name, ItemStack stack) {
        Integer id = numberOf(name);
        return id != null && (listOf(id) != id || tookOut(id, stack));
    }

    @Deprecated
    public static int getOreID(ItemStack stack) {
        int[] ids = idsOf(stack);
        return ids.length == 0 ? -1 : ids[0];
    }

    /**
     * Grows whenever {@link #getOres(String)} may answer differently: a registration (in this or another legacy version) or tags bound again.
     * Whoever keeps something made from ore lists keeps it while this stays the same.
     */
    public static long mcc$stamp() {
        drainPending();
        return (long) org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.stamp()
                + org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagGeneration() + org.kylebeep.legacyconnector.core.tags.StartTags.changes();
    }

    /**
     * All stacks registered under {@code name}, plus modern items in the equivalent tag. As in Forge the same list each time, which also has
     * what is registered later.
     */
    public static ArrayList<ItemStack> getOres(String name) {
        drainPending();
        ArrayList<ItemStack> view = mcc$view(name);
        // what is registered answers for itself: only a name without any asks the tags
        if (!anyRegistered(name) && view.isEmpty()) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("ore", String.valueOf(name));
        return view;
    }

    private static synchronized boolean anyRegistered(String name) {
        return !idToStack.get(listOf(getOreID(name))).isEmpty();
    }

    /** {@link #getOres(String)} for a recipe that only keeps the list: nothing is looked up yet, so an empty name is not reported as missed. */
    static synchronized ArrayList<ItemStack> mcc$view(String name) {
        return idToStackUn.get(listOf(getOreID(name)));
    }

    /**
     * Adds what modern tags and other legacy versions have under {@code name} after the registered stacks. False when one of those has no stack yet and
     * the name is to be asked again.
     */
    private static boolean addOthers(String name, List<ItemStack> out, boolean old) {
        List<ItemStack> modern = old && org.kylebeep.legacyconnector.core.tags.StartTags.answering() ? List.of() : OreDictBridge.modernItemsCached(name);
        // what other legacy versions registered under the name (CrossOreDict), as 1.7.10 stacks
        boolean settled = org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, out);
        addModern(out, modern);
        return settled;
    }

    private static void addModern(List<ItemStack> out, List<ItemStack> modern) {
        if (modern.isEmpty()) return;
        // itemMatches(registered, modern): the same item, at any metadata (wildcard) or at the modern stack's own
        java.util.Set<Object> wildcard = new java.util.HashSet<>();
        java.util.Set<Object> exact = new java.util.HashSet<>();
        for (ItemStack s : out) {
            if (s == null || s.getItem() == null) continue;
            if (s.getItemDamage() == WILDCARD_VALUE) wildcard.add(s.getItem());
            else exact.add(java.util.List.of(s.getItem(), s.getItemDamage()));
        }
        for (ItemStack m : modern) {
            if (m.getItem() == null || wildcard.contains(m.getItem())) continue;
            if (exact.add(java.util.List.of(m.getItem(), m.getItemDamage()))) out.add(m);
        }
    }

    /**
     * Forge 1.7.10's views refuse writes. Up to 1.6.4 {@code getOres} answered the dictionary's own list and what a mod put into it was
     * registered, so with such a mod loaded writes go through to the registrations.
     */
    private static boolean writable() {
        Boolean known = mcc$writable;
        if (known == null) {
            mcc$writable = known = org.kylebeep.legacyconnector.core.LegacyMods.ordered().stream()
                    .anyMatch(m -> m.version.equals("1.6.4") || m.version.equals("1.5.2") || m.version.equals("1.4.7"));
        }
        return known;
    }

    /**
     * Forge returns this view of a registration list; DragonAPI reaches the mutable backing list through the private
     * {@code list} field, so the field and the class name are part of the contract. A read costs a comparison of two numbers while
     * nothing was registered.
     */
    private static class UnmodifiableArrayList extends LiveArrayList<ItemStack> {
        private final ArrayList<ItemStack> list;
        /** The name whose tags and other versions' stacks the view shows too; null for a fixed list. */
        final String oreName;
        /** Whether modern mods' tags are left out while old mods load ({@link #mcc$old$getOres}). */
        private final boolean old;
        private int seenVersion = -1;
        private long seenStamp;
        /** When the entries are looked over again although no number moved (other versions' items that had no stack yet), or 0. */
        private long expires;
        /** Stacks of tags or other versions that a mod took out (old versions only). */
        private java.util.Set<Object> takenOut;

        /** Forge's own constructor: a view of exactly this list. */
        UnmodifiableArrayList(ArrayList<ItemStack> list) {
            this(null, list);
        }

        UnmodifiableArrayList(String oreName, ArrayList<ItemStack> list) {
            this(oreName, list, false);
        }

        UnmodifiableArrayList(String oreName, ArrayList<ItemStack> list, boolean old) {
            this.old = old;
            this.oreName = oreName;
            this.list = list;
        }

        @Override
        protected void fresh() {
            int version = list instanceof Registered r ? r.version() : list.size();
            long stamp = oreName == null ? 0 : (long) org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.stamp() + OreDictBridge.tagGeneration()
                    + org.kylebeep.legacyconnector.core.tags.StartTags.changes();
            if (version == seenVersion && stamp == seenStamp && (expires == 0 || System.nanoTime() - expires < 0)) return;
            refresh(version, stamp);
        }

        /** Changes only the entries that differ, so a walk is disturbed only when this name's stacks changed, and no reader sees it empty. */
        private void refresh(int version, long stamp) {
            // gathered outside the lock: the other versions lock their own dictionaries
            List<ItemStack> now;
            synchronized (OreDictionary.class) {
                now = new ArrayList<>(list);
            }
            expires = 0;
            if (oreName != null) {
                int own = now.size();
                boolean settled = addOthers(oreName, now, old);
                if (takenOut != null) now.subList(own, now.size()).removeIf(this::takenOut);
                int id = getOreID(oreName);
                if (TAKEN_OUT.containsKey(id)) now.subList(own, now.size()).removeIf(o -> tookOut(id, o));
                if (!settled) expires = System.nanoTime() + 2_000_000_000L | 1;
            }
            apply(now);
            seenVersion = version;
            seenStamp = stamp;
        }

        private synchronized void apply(List<ItemStack> now) {
            int both = Math.min(rawSize(), now.size());
            for (int i = 0; i < both; i++) if (rawGet(i) != now.get(i)) rawSet(i, now.get(i));
            while (rawSize() > now.size()) rawRemove(rawSize() - 1);
            while (rawSize() < now.size()) rawAdd(rawSize(), now.get(rawSize()));
        }

        private boolean takenOut(ItemStack s) {
            return takenOut.contains(key(s)) || s != null && takenOut.contains(java.util.Arrays.asList(s.getItem(), WILDCARD_VALUE));
        }

        private static Object key(ItemStack s) {
            return s == null ? null : java.util.Arrays.asList(s.getItem(), s.getItem() == null ? 0 : s.getItemDamage());
        }

        private void mayWrite() {
            if (oreName == null || !writable()) throw new UnsupportedOperationException();
        }

        private void written() {
            seenVersion = -1;
            org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10");
        }

        private void takeOut(ItemStack s) {
            if (takenOut == null) takenOut = new java.util.HashSet<>();
            takenOut.add(key(s));
        }

        @Override
        public boolean add(ItemStack stack) {
            mayWrite();
            list.add(stack);
            written();
            return true;
        }

        @Override
        public void add(int index, ItemStack stack) {
            mayWrite();
            list.add(Math.min(index, list.size()), stack);
            written();
        }

        @Override
        public ItemStack set(int index, ItemStack stack) {
            mayWrite();
            ItemStack old = get(index);
            if (index < list.size()) list.set(index, stack);
            else list.add(stack);
            takeOut(old);
            written();
            return old;
        }

        @Override
        public ItemStack remove(int index) {
            mayWrite();
            ItemStack old = get(index);
            if (index < list.size()) list.remove(index);
            takeOut(old);
            written();
            return old;
        }

        @Override
        public void sort(java.util.Comparator<? super ItemStack> c) {
            mayWrite();
            list.sort(c);
            written();
        }

        // Forge's view refuses these even when they would change nothing

        @Override
        public boolean remove(Object o) {
            mayWrite();
            return super.remove(o);
        }

        @Override
        public boolean addAll(java.util.Collection<? extends ItemStack> c) {
            mayWrite();
            return super.addAll(c);
        }

        @Override
        public boolean addAll(int index, java.util.Collection<? extends ItemStack> c) {
            mayWrite();
            return super.addAll(index, c);
        }

        @Override
        public boolean removeIf(java.util.function.Predicate<? super ItemStack> filter) {
            mayWrite();
            return super.removeIf(filter);
        }

        @Override
        public boolean removeAll(java.util.Collection<?> c) {
            mayWrite();
            return super.removeAll(c);
        }

        @Override
        public boolean retainAll(java.util.Collection<?> c) {
            mayWrite();
            return super.retainAll(c);
        }

        @Override
        public void clear() {
            mayWrite();
            super.clear();
        }

        /** Forge's clone shares the backing list, so it is the same view. */
        @Override
        public Object clone() {
            return this;
        }
    }

    /**
     * The ore name a list of {@link #getOres(String)} was made for, or null for any other list. Mods keep these lists in their recipes
     * ({@code Object[]} inputs that held an ore name); one can still be empty when recipes are translated, and the recipe bridge then asks
     * by the name.
     */
    public static String oreNameOf(Object list) {
        return list instanceof UnmodifiableArrayList u ? u.oreName : null;
    }

    /**
     * An element of an ore recipe's input as a recipe argument: what the recipe was built from, else the element itself, an ore list as its
     * name (so the modern recipe takes the tag, with what is registered later).
     */
    static Object mcc$argument(Object element, Map<Object, Object> built) {
        if (element == null) return null;
        Object given = built.get(element);
        if (given != null) return given;
        String name = oreNameOf(element);
        return name != null ? name : element;
    }

    /** The shared empty result for unknown names ({@link #getOres(String, boolean)} without creating the entry). */
    public static final ArrayList<ItemStack> EMPTY_LIST = new UnmodifiableArrayList(new ArrayList<>());

    /**
     * 1.7.10.2+: {@code alwaysCreateEntry} registers the name when it is unknown; otherwise an unknown name gives
     * {@link #EMPTY_LIST} (unless modern items carry the equivalent tag) and is not registered.
     */
    public static ArrayList<ItemStack> getOres(String name, boolean alwaysCreateEntry) {
        if (alwaysCreateEntry || name == null || numberOf(name) != null) return getOres(name);
        ArrayList<ItemStack> others = new ArrayList<>();
        others.addAll(OreDictBridge.modernItemsCached(name));
        org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, others);
        return others.isEmpty() ? EMPTY_LIST : new UnmodifiableArrayList(others);
    }

    /** Forge registered the vanilla ores here; the layer registers them from the modern tags on first lookup. */
    public static void initVanillaEntries() {
    }

    /** Forge: numbers changed, so the maps that are keyed by them are made again. */
    public static void rebakeMap() {
        // a finished map takes the old one's place: a tooltip on the client's thread may ask while the server's changes the numbers
        List<Item> items;
        synchronized (OreDictionary.class) {
            items = new ArrayList<>(byItem.keySet());
        }
        Map<Item, Integer> numbers = numbersOf(items);
        Map<Integer, List<Integer>> baked = new HashMap<>();
        synchronized (OreDictionary.class) {
            byItem.forEach((item, metas) -> {
                int itemId = numberIn(numbers, item);
                metas.forEach((meta, ids) -> {
                    if (ids.isEmpty()) return;
                    int key = meta < 0 ? itemId : itemId | (meta + 1) << 16;
                    List<Integer> list = baked.computeIfAbsent(key, k -> new ArrayList<>());
                    for (Integer id : ids) if (!list.contains(id)) list.add(id);
                });
            });
            stackToId = baked;
        }
    }

    public static ArrayList<ItemStack> getOres(Integer id) {
        // Forge answers its empty list for a number no name has
        String name;
        synchronized (OreDictionary.class) {
            name = id >= 0 && id < idToName.size() ? idToName.get(id) : null;
        }
        return name != null ? getOres(name) : EMPTY_LIST;
    }

    public static boolean doesOreNameExist(String name) {
        return numberOf(name) != null || org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames().contains(name)
                || !OreDictBridge.modernItemsCached(name).isEmpty();
    }

    public static boolean containsMatch(boolean strict, ItemStack[] inputs, ItemStack... targets) {
        for (ItemStack input : inputs) for (ItemStack target : targets) if (itemMatches(target, input, strict)) return true;
        return false;
    }

    public static boolean containsMatch(boolean strict, List<ItemStack> inputs, ItemStack... targets) {
        return containsMatch(strict, inputs.toArray(new ItemStack[0]), targets);
    }

    public static boolean itemMatches(ItemStack target, ItemStack input, boolean strict) {
        if (input == null && target != null || input != null && target == null) return false;
        if (input == null) return true;
        return target.getItem() == input.getItem()
                && (target.getItemDamage() == WILDCARD_VALUE && !strict || target.getItemDamage() == input.getItemDamage());
    }

    public static void registerOre(String name, Item ore) {
        registerOre(name, new ItemStack(ore));
    }

    public static void registerOre(String name, Block ore) {
        registerOre(name, new ItemStack(ore));
    }

    public static void registerOre(int id, ItemStack ore) {
        registerOre(getOreName(id), ore);
    }

    /**
     * 1.4.7 mods write a block's item straight into {@code Item.itemsList} and register the ore names of its subtypes at once, before the block is
     * registered (Forestry's ores): the stack has no item yet. Such registrations wait until the block has one, then count (they were dropped, so
     * oreCopper, oreTin and oreApatite never reached the ore tags, #382).
     */
    private static void drainPending() {
        if (!pending) return;
        List<Object[]> waiting;
        synchronized (OreDictionary.class) {
            waiting = new ArrayList<>(PENDING);
        }
        for (Object[] e : waiting) {
            ItemStack stack = (ItemStack) e[1];
            if (stack.getItem() == null) continue;
            synchronized (OreDictionary.class) {
                if (!PENDING.remove(e)) continue; // another thread has it
                pending = !PENDING.isEmpty();
            }
            registerOre((String) e[0], stack);
        }
    }

    public static void registerOre(String name, ItemStack ore) {
        if (name != null && !name.isEmpty() && ore != null && ore.mcc$pending()) {
            synchronized (OreDictionary.class) {
                PENDING.add(new Object[] {name, ore});
                pending = true;
            }
            return;
        }
        drainPending();
        if (name == null || name.isEmpty() || ore == null || ore.getItem() == null) return;
        int id = listOf(getOreID(name));
        ItemStack copy = ore.copy();
        Map<Item, Integer> numbers = numbersOf(List.of(copy.getItem()));
        synchronized (OreDictionary.class) {
            if (idToStack.get(id) instanceof Registered list) list.register(copy);
            else idToStack.get(id).add(copy);
            registeredCount.set(id, registeredCount.get(id) + 1);
            index(id, copy, numbers);
        }
        java.util.Set<Object> takenOut = TAKEN_OUT.get(id);
        if (takenOut != null) { // a registration brings back what was taken out
            if (copy.getItemDamage() == WILDCARD_VALUE) takenOut.removeIf(k -> ((List<?>) k).get(0) == copy.getItem());
            else takenOut.remove(kind(copy));
        }
        OreDictBridge.onRegister(name, copy);
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10");
        if (name.startsWith("stone") && copy.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock stone && copy.getItemDamage() != WILDCARD_VALUE) {
            // a mod's 1.8 stone (stoneAndesite, stoneGranitePolished, ...) stands for the vanilla one
            org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaEquivalents.considerOre(name, stone.mcc$block(), copy.getItemDamage());
        }
        if (name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3)) && copy.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib) {
            // a block registered as an ore generates deep too (deepslate twin); generators that build their WorldGenMinable while generating cannot register one then
            org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.oreRegisteredInOreDict(ib, copy.getItemDamage(), name);
        }
        MinecraftForge.EVENT_BUS.post(new OreRegisterEvent(name, copy));
    }

    /** Notes a registered stack in the tables {@link #getOreIDs} and mods read. */
    private static void index(int id, ItemStack stack, Map<Item, Integer> numbers) {
        int meta = stack.getItemDamage() == WILDCARD_VALUE ? -1 : stack.getItemDamage();
        List<Integer> ids = stackToId.computeIfAbsent(tableKey(numberIn(numbers, stack.getItem()), meta), k -> new ArrayList<>());
        if (!ids.contains(id)) ids.add(id);
        List<Integer> mine = byItem.computeIfAbsent(stack.getItem(), k -> new HashMap<>()).computeIfAbsent(meta, k -> new ArrayList<>());
        if (!mine.contains(id)) mine.add(id);
        itemToIds.computeIfAbsent(stack.getItem(), k -> new java.util.HashSet<>()).add(id);
    }

    /** The items' numbers, asked before the lock is taken: finding one can take the item registry's own lock. */
    private static Map<Item, Integer> numbersOf(java.util.Collection<Item> items) {
        Map<Item, Integer> out = new java.util.IdentityHashMap<>();
        for (Item item : items) out.put(item, Item.getIdFromItem(item));
        return out;
    }

    /** One of those numbers; an item that came in between is asked now. */
    private static int numberIn(Map<Item, Integer> numbers, Item item) {
        Integer number = numbers.get(item);
        return number != null ? number : Item.getIdFromItem(item);
    }

    private static int tableKey(int key, int meta) {
        return meta < 0 ? key : key | (meta + 1) << 16;
    }

    /** Gives an id these registrations. Nothing is registered: no event, and the count and the tables say what the list holds. */
    private static void setList(int id, List<ItemStack> stacks) {
        java.util.Set<Item> items = new java.util.HashSet<>();
        for (ItemStack s : stacksOf(id)) if (s != null && s.getItem() != null) items.add(s.getItem());
        for (ItemStack s : stacks) if (s != null && s.getItem() != null) items.add(s.getItem());
        fillList(id, stacks, numbersOf(items));
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10");
    }

    private static synchronized void fillList(int id, List<ItemStack> stacks, Map<Item, Integer> numbers) {
        ArrayList<ItemStack> list = idToStack.get(id);
        java.util.Set<Item> touched = new java.util.HashSet<>();
        for (ItemStack s : list) if (s != null && s.getItem() != null) touched.add(s.getItem());
        // a mod changed the list itself: the tables can still name items that are gone from it
        if (CHANGED.contains(id)) itemToIds.forEach((item, ids) -> {
            if (ids.contains(id)) touched.add(item);
        });
        list.clear();
        list.addAll(stacks);
        registeredCount.set(id, stacks.size());
        for (Item item : touched) {
            java.util.Set<Integer> ids = itemToIds.get(item);
            if (ids != null) ids.remove(id);
            Map<Integer, List<Integer>> metas = byItem.get(item);
            if (metas != null) metas.forEach((meta, of) -> {
                of.remove(Integer.valueOf(id));
                int key = tableKey(numberIn(numbers, item), meta);
                List<Integer> table = stackToId.get(key);
                if (table != null && table.remove(Integer.valueOf(id)) && table.isEmpty()) stackToId.remove(key);
            });
        }
        for (ItemStack s : stacks) if (s != null && s.getItem() != null) index(id, s, numbers);
        if (list instanceof Registered) CHANGED.remove(id);
    }

    /**
     * A script takes these kinds of stacks out of a name (MineTweaker took them out of Forge's own list, which was all there was). They stay
     * out although the name's modern tag or another legacy version has them; the tag itself is not touched. Returns what undoes it.
     */
    public static Runnable mcc$takeOut(String name, List<ItemStack> stacks) {
        drainPending();
        int id = listOf(getOreID(name));
        java.util.Set<Object> kinds = new java.util.HashSet<>();
        for (ItemStack s : stacks) if (s != null && s.getItem() != null) kinds.add(kind(s));
        java.util.Set<Object> takenOut = TAKEN_OUT.computeIfAbsent(id, k -> java.util.concurrent.ConcurrentHashMap.newKeySet());
        List<Object> marked = new ArrayList<>();
        for (Object kind : kinds) if (takenOut.add(kind)) marked.add(kind);
        List<ItemStack> kept = new ArrayList<>();
        Map<Integer, ItemStack> gone = new java.util.TreeMap<>(); // by place
        List<ItemStack> list = stacksOf(id);
        for (int i = 0; i < list.size(); i++) {
            ItemStack s = list.get(i);
            // Forge refused a second registration of the same kind, here there can be several
            if (s != null && s.getItem() != null && kinds.contains(kind(s))) gone.put(i, s);
            else kept.add(s);
        }
        setList(id, kept);
        return () -> {
            marked.forEach(takenOut::remove);
            List<ItemStack> now = stacksOf(id);
            gone.forEach((place, s) -> now.add(Math.min(place, now.size()), s));
            setList(id, now);
        };
    }

    /** A script registers these stacks under a name. Returns what undoes it: a stack the name did not have before is then not in it, tagged or not. */
    public static Runnable mcc$add(String name, List<ItemStack> stacks) {
        List<ItemStack> had = List.copyOf(getOres(name));
        int id = listOf(getOreID(name));
        java.util.Set<Object> takenOut = TAKEN_OUT.computeIfAbsent(id, k -> java.util.concurrent.ConcurrentHashMap.newKeySet());
        java.util.Set<Object> back = new java.util.HashSet<>(takenOut);
        java.util.Set<ItemStack> added = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        java.util.Set<ItemStack> before = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        before.addAll(stacksOf(id));
        java.util.Set<Object> kinds = new java.util.HashSet<>();
        for (ItemStack s : List.copyOf(stacks)) {
            registerOre(name, s);
            if (s.getItem() == null) continue;
            kinds.add(kind(s));
            boolean known = false;
            for (ItemStack h : had) known |= itemMatches(h, s, false);
            if (!known) back.add(kind(s));
        }
        for (ItemStack s : stacksOf(id)) if (s != null && s.getItem() != null && !before.contains(s) && kinds.contains(kind(s))) added.add(s);
        back.removeAll(takenOut); // what it brought back, and what is new to the name
        return () -> {
            takenOut.addAll(back);
            List<ItemStack> now = stacksOf(id);
            now.removeIf(added::contains);
            setList(id, now);
        };
    }

    /** A script makes a name show another one's list, as it is now and as it becomes; what is registered under either is in both. Returns what undoes it. */
    public static Runnable mcc$mirror(String name, String from) {
        drainPending();
        int id = getOreID(name), list = listOf(getOreID(from));
        Integer before = SHOWN.get(id);
        show(id, list == id ? null : list);
        return () -> show(id, before);
    }

    private static void show(int id, Integer list) {
        if (list == null) SHOWN.remove(id);
        else SHOWN.put(id, list);
        org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10");
    }

    /** What is registered under an id now. */
    private static synchronized List<ItemStack> stacksOf(int id) {
        return new ArrayList<>(idToStack.get(id));
    }

    /** Snapshot of every legacy registration, for tag generation. */
    public static Map<String, List<ItemStack>> mcc$registrations() {
        drainPending();
        Map<String, List<ItemStack>> out = new HashMap<>();
        synchronized (OreDictionary.class) {
            for (int i = 0; i < idToName.size(); i++) {
                List<ItemStack> list = idToStack.get(listOf(i));
                if (!list.isEmpty()) out.put(idToName.get(i), new ArrayList<>(list));
            }
        }
        return out;
    }

    /** What {@link #mcc$registrations()} has under one name, without copying the rest; empty for a name nobody registered. */
    public static List<ItemStack> mcc$registrations(String name) {
        drainPending();
        Integer id = numberOf(name);
        return id == null ? List.of() : stacksOf(listOf(id));
    }

    /** What the mods registered, without the game's own items: Forge had no entries of its own before Minecraft 1.4. */
    public static Map<String, List<ItemStack>> mcc$modRegistrations() {
        drainPending();
        Map<String, List<ItemStack>> out = new HashMap<>();
        synchronized (OreDictionary.class) {
            for (int i = 0; i < idToName.size(); i++) {
                List<ItemStack> all = idToStack.get(i);
                int own = i < VANILLA_ENTRIES.size() ? VANILLA_ENTRIES.get(i) : 0;
                if (all.size() > own) out.put(idToName.get(i), List.copyOf(all.subList(own, all.size())));
            }
        }
        return out;
    }

    public static class OreRegisterEvent extends Event {
        public final String Name;
        public final ItemStack Ore;

        public OreRegisterEvent(String name, ItemStack ore) {
            this.Name = name;
            this.Ore = ore;
        }
    }

    /** Whether the stack is one of these (null: none). */
    static boolean mcc$oneOf(List<ItemStack> stacks, ItemStack slot) {
        if (stacks != null) for (ItemStack s : stacks) if (itemMatches(s, slot, false)) return true;
        return false;
    }

    /**
     * A recipe ingredient that is none of the types Forge's ore recipes accept. DragonAPI patches {@code ShapedOreRecipe} (RecipeStackParsing)
     * so that its {@code BlockKey} (a block with metadata) is an ingredient: it becomes the stack of that block. The raw key stayed in the
     * recipe here, and IndustrialCraft 2's recipe scan, which accepts stacks, ore names and stack lists only, ended the game at start-up
     * over 53 RotaryCraft/ChromatiCraft recipes. Any object that offers {@code asItemStack()} becomes that stack; others are kept.
     */
    public static Object mcc$ingredient(Object o) {
        if (o == null || o instanceof ItemStack || o instanceof String || o instanceof java.util.List) return o;
        try {
            java.lang.reflect.Method m = Declared.publicMethod(o.getClass(), "asItemStack");
            if (ItemStack.class.isAssignableFrom(m.getReturnType())) {
                Object stack = m.invoke(o);
                if (stack != null) return stack;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            // not a stack-like ingredient: kept as it is
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.reportUnlessMissing(o.getClass(), "asItemStack() failed, the ingredient is kept as it is", e);
        }
        return o;
    }
}
