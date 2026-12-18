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
import org.kylepitcock.legacyconnector.v1_7_10.bridge.OreDictBridge;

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
    private static final List<ArrayList<ItemStack>> idToStack = new ArrayList<>();
    /** Forge's read-only views of the lists (getOres hands them out); the same lists here, as mods read either by reflection. */
    private static final List<ArrayList<ItemStack>> idToStackUn = idToStack;
    /** How many stacks registerOre put in each id's list: a list of another size was changed by a mod directly (see getOreIDs). */
    private static final List<Integer> registeredCount = new ArrayList<>();
    /** Ore ids per item object and metadata (-1: any metadata), what registerOre put in the lists; getOreIDs reads it. */
    private static final Map<Item, Map<Integer, List<Integer>>> byItem = new HashMap<>();
    /** Forge's item-key to ore-ids map; mods that replace vanilla blocks read it by reflection. Key: item id | (damage + 1) << 16. */
    private static final Map<Integer, List<Integer>> stackToId = new HashMap<>();
    /** Ore ids registered for an item at any metadata (see getOreIDs). */
    private static final Map<Integer, java.util.Set<Integer>> itemToIds = new HashMap<>();

    static {
        OreDictBridge.registerVanillaDefaults();
    }

    public static int getOreID(String name) {
        Integer id = nameToId.get(name);
        if (id == null) {
            idToName.add(name);
            id = idToName.size() - 1;
            nameToId.put(name, id);
            idToStack.add(new ArrayList<>());
            registeredCount.add(0);
        }
        return id;
    }

    public static String getOreName(int id) {
        return id >= 0 && id < idToName.size() ? idToName.get(id) : "Unknown";
    }

    public static String[] getOreNames() {
        for (String name : org.kylepitcock.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames()) getOreID(name);
        return idToName.toArray(new String[0]);
    }

    /**
     * Forge's lookup: the ids registered for the stack's item at any metadata and at its own metadata ({@code stackToId}), in id order.
     * A mod can change a registration list directly (DragonAPI reaches it through the {@code list} field of {@link #getOres}'s result); an
     * id whose list no longer has the size registerOre left is decided by scanning that list, as before.
     */
    public static int[] getOreIDs(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return new int[0];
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
        int itemId = Item.getIdFromItem(stack.getItem());
        for (int i = 0; i < idToStack.size(); i++) {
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
        java.util.Set<Integer> own = itemToIds.get(itemId);
        for (String name : OreDictBridge.modernNamesFor(stack)) {
            int id = getOreID(name);
            if (own != null && own.contains(id)) continue;
            if (!out.contains(id)) out.add(id);
        }
        for (String name : org.kylepitcock.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames(stack)) {
            int id = getOreID(name);
            if (!out.contains(id)) out.add(id);
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    @Deprecated
    public static int getOreID(ItemStack stack) {
        int[] ids = getOreIDs(stack);
        return ids.length == 0 ? -1 : ids[0];
    }

    /**
     * Grows whenever {@link #getOres(String)} may answer differently: a registration (in this or another legacy version) or tags bound again.
     * Recipes keep their resolved ore lists while it stays the same.
     */
    public static long mcc$stamp() {
        drainPending();
        return (long) org.kylepitcock.legacyconnector.core.crossversion.CrossOreDict.stamp()
                + org.kylepitcock.legacyconnector.v1_7_10.bridge.OreDictBridge.tagGeneration();
    }

    /** All stacks registered under {@code name}, plus modern items in the equivalent tag. */
    public static ArrayList<ItemStack> getOres(String name) {
        drainPending();
        ArrayList<ItemStack> backing = idToStack.get(getOreID(name));
        UnmodifiableArrayList<ItemStack> out = new UnmodifiableArrayList<>(backing);
        out.oreName = name;
        List<ItemStack> modern = OreDictBridge.modernItemsCached(name);
        // what other legacy versions registered under the name (CrossOreDict), as 1.7.10 stacks
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, out);
        if (modern.isEmpty()) {
            if (out.isEmpty()) org.kylepitcock.legacyconnector.core.degraded.Ledgers.missName("ore", String.valueOf(name));
            return out;
        }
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
        return out;
    }

    /**
     * Forge returns this view of a registration list; DragonAPI reaches the mutable backing list through the private
     * {@code list} field, so the field and the class name are part of the contract.
     */
    private static class UnmodifiableArrayList<E> extends ArrayList<E> {
        private final ArrayList<E> list;
        /** The name this list was asked for (set by {@link #getOres(String)}): a copy taken while vanilla tags were still unbound can be asked again later. */
        String oreName;

        UnmodifiableArrayList(ArrayList<E> list) {
            super(list);
            this.list = list;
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
        org.kylepitcock.legacyconnector.v1_7_10.bridge.CrossVersion1710.addForeignOres(name, out);
        return out.isEmpty() ? EMPTY_LIST : out;
    }

    /** Forge registered the vanilla ores here; the layer registers them from the modern tags on first lookup. */
    public static void initVanillaEntries() {
    }

    public static void rebakeMap() {
    }

    public static ArrayList<ItemStack> getOres(Integer id) {
        return getOres(getOreName(id));
    }

    public static boolean doesOreNameExist(String name) {
        return nameToId.containsKey(name) || org.kylepitcock.legacyconnector.v1_7_10.bridge.CrossVersion1710.foreignOreNames().contains(name);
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
        if (name != null && !name.isEmpty() && ore != null && ore.getItem() == null && ore.mcc$pendingBlock() != null) {
            synchronized (OreDictionary.class) {
                PENDING.add(new Object[] {name, ore});
            }
            return;
        }
        drainPending();
        if (name == null || name.isEmpty() || ore == null || ore.getItem() == null) return;
        int id = getOreID(name);
        ItemStack copy = ore.copy();
        idToStack.get(id).add(copy);
        registeredCount.set(id, registeredCount.get(id) + 1);
        int key = Item.getIdFromItem(copy.getItem());
        if (copy.getItemDamage() != WILDCARD_VALUE) key |= (copy.getItemDamage() + 1) << 16;
        List<Integer> ids = stackToId.computeIfAbsent(key, k -> new ArrayList<>());
        if (!ids.contains(id)) ids.add(id);
        int meta = copy.getItemDamage() == WILDCARD_VALUE ? -1 : copy.getItemDamage();
        List<Integer> mine = byItem.computeIfAbsent(copy.getItem(), k -> new HashMap<>()).computeIfAbsent(meta, k -> new ArrayList<>());
        if (!mine.contains(id)) mine.add(id);
        itemToIds.computeIfAbsent(Item.getIdFromItem(copy.getItem()), k -> new java.util.HashSet<>()).add(id);
        OreDictBridge.onRegister(name, copy);
        org.kylepitcock.legacyconnector.core.crossversion.CrossOreDict.changed("1.7.10");
        if (name.startsWith("stone") && copy.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock stone && copy.getItemDamage() != WILDCARD_VALUE) {
            // a mod's 1.8 stone (stoneAndesite, stoneGranitePolished, ...) stands for the vanilla one
            org.kylepitcock.legacyconnector.v1_7_10.bridge.VanillaEquivalents.considerOre(name, stone.mcc$block(), copy.getItemDamage());
        }
        if (name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3)) && copy.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib) {
            // a block registered as an ore generates deep too (deepslate twin); generators that build their WorldGenMinable while generating cannot register one then
            org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge.oreRegisteredInOreDict(ib, copy.getItemDamage(), name);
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
            java.lang.reflect.Method m = o.getClass().getMethod("asItemStack");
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
