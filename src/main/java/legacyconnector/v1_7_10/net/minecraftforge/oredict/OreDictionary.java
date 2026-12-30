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
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;

/**
 * The Forge ore dictionary. Legacy registrations are kept here and exported as modern item tags
 * ({@code ingotCopper} -> {@code c:ingots/copper}) by {@link OreDictBridge}; lookups also see modern
 * items carrying the equivalent tag once tags are loaded, so legacy machines accept modern copper.
 */
public class OreDictionary {
    /** Registrations of stacks whose block had no item yet (see {@link #drainPending}). */
    private static final List<Object[]> PENDING = new ArrayList<>();

    public static final int WILDCARD_VALUE = Short.MAX_VALUE;
    private static final List<String> idToName = new ArrayList<>();
    private static final Map<String, Integer> nameToId = new HashMap<>();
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

    /** Forge's read-only views of the lists (getOres hands them out); the same lists here, as mods read either by reflection. */
    private static final List<ArrayList<ItemStack>> idToStackUn = idToStack;
    /** How many stacks registerOre put in each id's list: a list of another size was changed by a mod directly (see getOreIDs). */
    private static final List<Integer> registeredCount = new ArrayList<>();
    /** Ore ids per item object and metadata (-1: any metadata), what registerOre put in the lists; getOreIDs reads it. */
    private static final Map<Item, Map<Integer, List<Integer>>> byItem = new HashMap<>();
    /** Forge's item-key to ore-ids map; mods that replace vanilla blocks read it by reflection. Key: item id | (damage + 1) << 16. */
    private static volatile Map<Integer, List<Integer>> stackToId = new HashMap<>();
    /** Ore ids registered for an item at any metadata (see getOreIDs). */
    private static final Map<Item, java.util.Set<Integer>> itemToIds = new HashMap<>();

    /** What {@link #getOres(String)} answered, by name. */
    private static final Map<String, Answer> ANSWERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** How many of each name's first stacks are the game's own. */
    private static final List<Integer> VANILLA_ENTRIES;

    static {
        OreDictBridge.registerVanillaDefaults();
        VANILLA_ENTRIES = List.copyOf(registeredCount);
    }

    public static int getOreID(String name) {
        Integer id = nameToId.get(name);
        if (id == null) {
            idToName.add(name);
            id = idToName.size() - 1;
            nameToId.put(name, id);
            idToStack.add(new Registered(id));
            registeredCount.add(0);
        }
        return id;
    }

    public static String getOreName(int id) {
        return id >= 0 && id < idToName.size() ? idToName.get(id) : "Unknown";
    }

    public static String[] getOreNames() {
        for (String name : org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames()) getOreID(name);
        return idToName.toArray(new String[0]);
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
        for (int i : CHANGED) if (idToStack.get(i).size() != registeredCount.get(i)) return true;
        return false;
    }

    private static int[] findIds(ItemStack stack) {
        drainPending(); // registrations made before their block had an item (Forestry's ores) count too
        java.util.TreeSet<Integer> found = new java.util.TreeSet<>();
        Map<Integer, List<Integer>> forItem = byItem.get(stack.getItem());
        if (forItem != null) {
            List<Integer> any = forItem.get(-1);
            if (any != null) found.addAll(any);
            int damage = stack.getItemDamage();
            List<Integer> exact = damage == WILDCARD_VALUE ? null : forItem.get(damage);
            if (exact != null) found.addAll(exact);
        }
        for (int i : CHANGED) {
            ArrayList<ItemStack> list = idToStack.get(i);
            if (list.size() == registeredCount.get(i)) continue;
            found.remove(i);
            for (ItemStack s : list) {
                if (itemMatches(s, stack, false)) {
                    found.add(i);
                    break;
                }
            }
        }
        List<Integer> out = new ArrayList<>(found);
        // Names from the modern item's tags (a modern mod's or vanilla's copper in c:ingots/copper). Tags cannot tell metadata apart: a
        // name this item was registered under at some metadata is in the tag of the whole item (Mariculture's materials item carried every
        // one of its subtypes' names, dyes included, on each subtype), and the metadata-exact entries above have already answered for it.
        java.util.Set<Integer> own = itemToIds.get(stack.getItem());
        for (String name : OreDictBridge.modernNamesFor(stack)) {
            int id = getOreID(name);
            if (own != null && own.contains(id)) continue;
            if (!out.contains(id)) out.add(id);
        }
        for (String name : org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames(stack)) {
            int id = getOreID(name);
            if (!out.contains(id)) out.add(id);
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    @Deprecated
    public static int getOreID(ItemStack stack) {
        int[] ids = idsOf(stack);
        return ids.length == 0 ? -1 : ids[0];
    }

    /**
     * Grows whenever {@link #getOres(String)} may answer differently: a registration (in this or another legacy version) or tags bound again.
     * Recipes keep their resolved ore lists while it stays the same.
     */
    public static long mcc$stamp() {
        drainPending();
        return (long) org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.stamp()
                + org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagGeneration();
    }

    /** All stacks registered under {@code name}, plus modern items in the equivalent tag. */
    public static ArrayList<ItemStack> getOres(String name) {
        drainPending();
        ArrayList<ItemStack> backing = idToStack.get(getOreID(name));
        List<ItemStack> modern = OreDictBridge.modernItemsCached(name);
        int stamp = org.kylebeep.legacyconnector.core.crossversion.CrossOreDict.stamp();
        Answer known = ANSWERS.get(String.valueOf(name));
        if (known != null && known.modern == modern && known.stamp == stamp && sameStacks(known.registered, backing)) {
            return new UnmodifiableArrayList<>(known.all, backing, name);
        }
        ItemStack[] registered = backing.toArray(new ItemStack[0]);
        UnmodifiableArrayList<ItemStack> out = new UnmodifiableArrayList<>(backing);
        out.oreName = name;
        // what other legacy versions registered under the name (CrossOreDict), as 1.7.10 stacks
        boolean settled = org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, out);
        addModern(out, modern);
        if (out.isEmpty()) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("ore", String.valueOf(name));
        else if (settled) ANSWERS.put(String.valueOf(name), new Answer(registered, modern, stamp, new ArrayList<>(out)));
        return out;
    }

    /** The answer of {@link #getOres(String)} without some of its stacks: the same kind of list; a recipe made with it still takes them ({@link #mcc$wholeName}). */
    public static ArrayList<ItemStack> mcc$without(ArrayList<ItemStack> ores, java.util.function.Predicate<ItemStack> left) {
        if (ores == null || ores.stream().noneMatch(left)) return ores;
        ArrayList<ItemStack> rest = new ArrayList<>(ores);
        rest.removeIf(left);
        UnmodifiableArrayList<ItemStack> out = new UnmodifiableArrayList<>(rest, ores instanceof UnmodifiableArrayList<ItemStack> u ? u.list : rest, oreNameOf(ores));
        out.shortened = true;
        return out;
    }

    /** The name to ask again for a recipe's ore list: one made while the name had nothing yet, or without stacks its mod does not know; null for any other. */
    public static String mcc$wholeName(List<?> list) {
        return list.isEmpty() || list instanceof UnmodifiableArrayList<?> u && u.shortened ? oreNameOf(list) : null;
    }

    /** What a name's lookup answered and what it was made from. Forge kept its lists; recipes ask for them for every slot they compare. */
    private record Answer(ItemStack[] registered, List<ItemStack> modern, int stamp, ArrayList<ItemStack> all) {}

    private static boolean sameStacks(ItemStack[] before, ArrayList<ItemStack> now) {
        if (before.length != now.size()) return false;
        for (int i = 0; i < before.length; i++) if (before[i] != now.get(i)) return false;
        return true;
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
     * Forge returns this view of a registration list; DragonAPI reaches the mutable backing list through the private
     * {@code list} field, so the field and the class name are part of the contract.
     */
    private static class UnmodifiableArrayList<E> extends ArrayList<E> {
        private final ArrayList<E> list;
        /** The name this list was asked for (set by {@link #getOres(String)}): a copy taken while vanilla tags were still unbound can be asked again later. */
        String oreName;
        /** Stacks were left out ({@link #mcc$without}). */
        boolean shortened;

        UnmodifiableArrayList(ArrayList<E> list) {
            super(list);
            this.list = list;
        }

        UnmodifiableArrayList(ArrayList<E> all, ArrayList<E> list, String oreName) {
            super(all);
            this.list = list;
            this.oreName = oreName;
        }
    }

    /**
     * The ore name a list of {@link #getOres(String)} was made for, or null for any other list. Mods keep these lists in their recipes
     * ({@code Object[]} inputs that held an ore name), and one made while mods were loading can be empty although the name has items by the
     * time recipes are translated; the recipe bridge asks the name again then.
     */
    public static String oreNameOf(Object list) {
        return list instanceof UnmodifiableArrayList<?> u ? u.oreName : null;
    }

    /** The shared empty result for unknown names ({@link #getOres(String, boolean)} without creating the entry). */
    public static final ArrayList<ItemStack> EMPTY_LIST = new UnmodifiableArrayList<>(new ArrayList<>());

    /**
     * 1.7.10.2+: {@code alwaysCreateEntry} registers the name when it is unknown; otherwise an unknown name gives
     * {@link #EMPTY_LIST} (unless modern items carry the equivalent tag) and is not registered.
     */
    public static ArrayList<ItemStack> getOres(String name, boolean alwaysCreateEntry) {
        if (alwaysCreateEntry || name == null || nameToId.containsKey(name)) return getOres(name);
        ArrayList<ItemStack> out = new UnmodifiableArrayList<>(new ArrayList<>(OreDictBridge.modernItemsCached(name)));
        org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, out);
        return out.isEmpty() ? EMPTY_LIST : out;
    }

    /** Forge registered the vanilla ores here; the layer registers them from the modern tags on first lookup. */
    public static void initVanillaEntries() {
    }

    /** Forge: numbers changed, so the maps that are keyed by them are made again. */
    public static void rebakeMap() {
        // a finished map takes the old one's place: a tooltip on the client's thread may ask while the server's changes the numbers
        Map<Integer, List<Integer>> baked = new HashMap<>();
        byItem.forEach((item, metas) -> {
            int itemId = Item.getIdFromItem(item);
            metas.forEach((meta, ids) -> {
                int key = meta < 0 ? itemId : itemId | (meta + 1) << 16;
                List<Integer> list = baked.computeIfAbsent(key, k -> new ArrayList<>());
                for (Integer id : ids) if (!list.contains(id)) list.add(id);
            });
        });
        stackToId = baked;
    }

    public static ArrayList<ItemStack> getOres(Integer id) {
        return getOres(getOreName(id));
    }

    public static boolean doesOreNameExist(String name) {
        return nameToId.containsKey(name) || org.kylebeep.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames().contains(name);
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
    private static synchronized void drainPending() {
        if (PENDING.isEmpty()) return;
        for (var it = new ArrayList<>(PENDING).iterator(); it.hasNext();) {
            Object[] e = it.next();
            ItemStack stack = (ItemStack) e[1];
            if (stack.getItem() == null) continue;
            PENDING.remove(e);
            registerOre((String) e[0], stack);
        }
    }

    public static void registerOre(String name, ItemStack ore) {
        if (name != null && !name.isEmpty() && ore != null && ore.mcc$pending()) {
            synchronized (OreDictionary.class) {
                PENDING.add(new Object[] {name, ore});
            }
            return;
        }
        drainPending();
        if (name == null || name.isEmpty() || ore == null || ore.getItem() == null) return;
        int id = getOreID(name);
        ItemStack copy = ore.copy();
        if (idToStack.get(id) instanceof Registered list) list.register(copy);
        else idToStack.get(id).add(copy);
        registeredCount.set(id, registeredCount.get(id) + 1);
        int key = Item.getIdFromItem(copy.getItem());
        if (copy.getItemDamage() != WILDCARD_VALUE) key |= (copy.getItemDamage() + 1) << 16;
        List<Integer> ids = stackToId.computeIfAbsent(key, k -> new ArrayList<>());
        if (!ids.contains(id)) ids.add(id);
        int meta = copy.getItemDamage() == WILDCARD_VALUE ? -1 : copy.getItemDamage();
        List<Integer> mine = byItem.computeIfAbsent(copy.getItem(), k -> new HashMap<>()).computeIfAbsent(meta, k -> new ArrayList<>());
        if (!mine.contains(id)) mine.add(id);
        itemToIds.computeIfAbsent(copy.getItem(), k -> new java.util.HashSet<>()).add(id);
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

    /** Snapshot of every legacy registration, for tag generation. */
    public static Map<String, List<ItemStack>> mcc$registrations() {
        drainPending();
        Map<String, List<ItemStack>> out = new HashMap<>();
        for (int i = 0; i < idToName.size(); i++) if (!idToStack.get(i).isEmpty()) out.put(idToName.get(i), idToStack.get(i));
        return out;
    }

    /** What the mods registered, without the game's own items: Forge had no entries of its own before Minecraft 1.4. */
    public static Map<String, List<ItemStack>> mcc$modRegistrations() {
        drainPending();
        Map<String, List<ItemStack>> out = new HashMap<>();
        for (int i = 0; i < idToName.size(); i++) {
            List<ItemStack> all = idToStack.get(i);
            int own = i < VANILLA_ENTRIES.size() ? VANILLA_ENTRIES.get(i) : 0;
            if (all.size() > own) out.put(idToName.get(i), List.copyOf(all.subList(own, all.size())));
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
        }
        return o;
    }
}
