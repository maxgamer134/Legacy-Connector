package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import org.kylebeep.legacyconnector.core.crossversion.CrossOreDict;

/**
 * An ore name's list. Forge 1.12.2 answers {@code getOres} with the dictionary's own list: the same object each time, which has what is registered
 * later, and what a mod takes out of it is no longer the ore (CraftTweaker's {@code <ore:x>.remove}; it also finds an ingredient's name by which
 * list it holds). This one is that, and shows after the registered stacks what other legacy versions and modern tags have under the name.
 */
public final class OreList1122 extends NonNullList<ItemStack> {
    /** How long an answer is kept: stacks of items that are registered later convert later, and nothing tells of it. */
    private static final long KEEP_NANOS = 2_000_000_000L;

    private record Seen(ItemStack[] registered, int stamp, List<?> tagged, long at, ItemStack[] all) {}

    private final String name;
    private final List<ItemStack> registered;
    /** Stacks of other versions or modern tags (item, metadata) that a mod took out. */
    private final Set<Object> takenOut;
    /** Whether modern mods' tags are left out while old mods load (see {@link #old()}). */
    private final boolean old;
    private volatile Seen seen;

    /** @param registered the stacks registered in this version, written through to */
    public OreList1122(String name, List<ItemStack> registered) {
        this(name, registered, ConcurrentHashMap.newKeySet(), false);
    }

    private OreList1122(String name, List<ItemStack> registered, Set<Object> takenOut, boolean old) {
        super(List.of(), null);
        this.name = name;
        this.registered = registered;
        this.takenOut = takenOut;
        this.old = old;
    }

    /** The same list as a mod sees it that registers its own item when the name has none: without modern mods' items while old mods load. */
    public OreList1122 old() {
        return new OreList1122(name, registered, takenOut, true);
    }

    /** What this version registered in a list of the dictionary; hold the dictionary's lock. */
    public static List<ItemStack> registered(NonNullList<ItemStack> list) {
        return list instanceof OreList1122 own ? own.registered : list;
    }

    /** Whether the stacks are in a list a mod made, which it can change by itself. */
    boolean wrapsAnother() {
        return registered.getClass() != ArrayList.class;
    }

    /** Whether a mod took this stack, which another version or a tag gives the name, out of the list. */
    public boolean tookOut(ItemStack stack) {
        return !takenOut.isEmpty() && (takenOut.contains(key(stack)) || takenOut.contains(List.of(stack.getItem(), OreDictionary.WILDCARD_VALUE)));
    }

    /** A registration brings back what was taken out. */
    public void registering(ItemStack stack) {
        takenOut.remove(key(stack));
    }

    private static Object key(ItemStack stack) {
        return List.of(stack.getItem(), stack.mcc$rawDamage());
    }

    private ItemStack[] now() {
        List<ItemStack> live = new ArrayList<>();
        synchronized (OreDictionary.class) {
            for (ItemStack s : registered) if (s != null && !s.isEmpty()) live.add(s);
        }
        int stamp = CrossOreDict.stamp();
        boolean without = old && org.kylebeep.legacyconnector.core.tags.StartTags.answering();
        List<?> tagged = name == null || without ? List.of() : ModernOres1122.tagged(name);
        Seen known = seen;
        if (known != null && known.stamp == stamp && known.tagged == tagged && System.nanoTime() - known.at < KEEP_NANOS
                && same(known.registered, live) && nonEmpty(known.all)) return known.all;
        ItemStack[] own = live.toArray(new ItemStack[0]);
        // outside the lock: the other versions lock their own dictionaries
        NonNullList<ItemStack> all = NonNullList.create();
        all.addAll(live);
        CrossVersion1122.addForeignOres(name, all);
        if (!without) ModernOres1122.addTagged(name, all);
        List<ItemStack> out = new ArrayList<>(live);
        for (ItemStack s : all.subList(own.length, all.size())) if (!tookOut(s)) out.add(before(known, s));
        ItemStack[] answer = out.toArray(new ItemStack[0]);
        seen = new Seen(own, stamp, tagged, System.nanoTime(), answer);
        return answer;
    }

    /** The object that stood for this stack before: a mod looks a stack up and then removes that very object. */
    private static ItemStack before(Seen known, ItemStack stack) {
        if (known != null) for (int i = known.registered.length; i < known.all.length; i++) {
            ItemStack s = known.all[i];
            if (!s.isEmpty() && s.getItem() == stack.getItem() && s.mcc$rawDamage() == stack.mcc$rawDamage()) return s;
        }
        return stack;
    }

    private static boolean same(ItemStack[] a, List<ItemStack> b) {
        if (a.length != b.size()) return false;
        for (int i = 0; i < a.length; i++) if (a[i] != b.get(i)) return false;
        return true;
    }

    private static boolean nonEmpty(ItemStack[] stacks) {
        for (ItemStack s : stacks) if (s.isEmpty()) return false;
        return true;
    }

    private void changed() {
        seen = null;
        CrossOreDict.changed("1.12.2");
    }

    /** Takes one stack of an answer out. */
    private void takeOut(ItemStack stack) {
        synchronized (OreDictionary.class) {
            for (int i = 0; i < registered.size(); i++) {
                if (registered.get(i) != stack) continue;
                registered.remove(i);
                break;
            }
        }
        // a registered stack can hide the same one of a tag, which must not take its place
        takenOut.add(key(stack));
        changed();
    }

    @Override
    public ItemStack get(int index) {
        ItemStack[] all = now();
        return all[java.util.Objects.checkIndex(index, all.length)];
    }

    @Override
    public int size() {
        return now().length;
    }

    @Override
    public ItemStack set(int index, ItemStack stack) {
        java.util.Objects.requireNonNull(stack);
        ItemStack old = get(index);
        boolean own = false;
        synchronized (OreDictionary.class) {
            for (int i = 0, live = 0; i < registered.size() && !own; i++) {
                ItemStack s = registered.get(i);
                if (s == null || s.isEmpty() || live++ != index) continue;
                registered.set(i, stack);
                own = true;
            }
            if (!own) registered.add(stack);
            OreDictionary.mcc$put(name, stack);
        }
        if (!own) takenOut.add(key(old));
        if (!stack.isEmpty()) registering(stack);
        changed();
        return old;
    }

    @Override
    public void add(int index, ItemStack stack) {
        java.util.Objects.requireNonNull(stack);
        synchronized (OreDictionary.class) {
            registered.add(Math.min(index, registered.size()), stack);
            OreDictionary.mcc$put(name, stack);
        }
        if (!stack.isEmpty()) registering(stack);
        changed();
    }

    @Override
    public ItemStack remove(int index) {
        ItemStack old = get(index);
        takeOut(old);
        return old;
    }

    @Override
    public void clear() {
        for (ItemStack s : now()) takeOut(s);
    }

    /** Over what the list holds now, so another thread's registration does not disturb it. */
    @Override
    public Iterator<ItemStack> iterator() {
        ItemStack[] all = now();
        return new Iterator<>() {
            private int next;
            private boolean removable;

            @Override
            public boolean hasNext() {
                return next < all.length;
            }

            @Override
            public ItemStack next() {
                if (next >= all.length) throw new java.util.NoSuchElementException();
                removable = true;
                return all[next++];
            }

            @Override
            public void remove() {
                if (!removable) throw new IllegalStateException();
                removable = false;
                takeOut(all[next - 1]);
            }
        };
    }
}
