package org.kylebeep.legacyconnector.compat.nei;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/**
 * Legacy mods without a "same item, with something added" recipe type register one recipe per item ("these boots, now with ...") or per material
 * ("this upgrade, from copper, from tin, ..."), and the recipe viewer showed as many pages that differ only by that. Such recipes share one page
 * here: the slot steps through what differs, and the result with it. Only what is shown changes; every recipe stays registered and craftable as it
 * was, and the page finds each of them.
 *
 * <p>Only upgrades are looked at: recipes whose result is an item that went in. They share a page when their handler, the kind of recipe and the
 * plain values it keeps, and every slot (position, stacks, data) are the same, except for one of two things. Either the upgraded item differs: the
 * result is then that item in each, and what the recipe adds to its data is the same for all. Or one material differs, in all the slots it fills:
 * the result is then exactly the same. Whatever else a handler draws is drawn from the recipe shown at the moment ({@link Variants}).
 */
public final class RecipeGroups {
    /**
     * Two such recipes can be a coincidence and are read quickly; from three on it is a rule the mod applied item by item (the number from which
     * the EMI plugin also takes a mod's tables together).
     */
    public static final int MIN = 3;

    private RecipeGroups() {}

    /** The recipes of a grouped page, in the handler's order, and which of its slots step through them. */
    public static final class Variants {
        private final List<Integer> inputs;
        private final int output;
        private final List<NeiBridge.Recipe> members;
        private final Map<Item, List<Integer>> byItem = new IdentityHashMap<>();
        /** For the viewer's plugin: what it worked out about this page (a name, its own form of the slot). */
        public volatile Object viewerData;

        private Variants(List<Integer> inputs, int output, List<NeiBridge.Recipe> members) {
            this.inputs = inputs;
            this.output = output;
            this.members = List.copyOf(members);
            for (int i = 0; i < members.size(); i++) byItem.computeIfAbsent(in(i).getItem(), k -> new ArrayList<>(1)).add(i);
        }

        /** The places in {@link NeiBridge.Recipe#inputs()} of the slots that step through the items: one, or all that a material fills. */
        public List<Integer> inputs() {
            return inputs;
        }

        /** The place in {@link NeiBridge.Recipe#outputs()} of the result that goes with the item, -1 when all recipes give the same. */
        public int output() {
            return output;
        }

        public List<NeiBridge.Recipe> members() {
            return members;
        }

        /** The item recipe {@code i} takes. */
        public ItemStack in(int i) {
            NeiBridge.Recipe r = members.get(i);
            return r.inputs().get(inputs.get(0)).stacks().get(0);
        }

        private ItemStack out(int i) {
            NeiBridge.Recipe r = members.get(i);
            return r.outputs().get(output).stacks().get(0);
        }

        /** The recipe that takes this stack (its data first, then its legacy subtype), -1 when none does. */
        public int indexOf(ItemStack stack) {
            List<Integer> at = stack == null || stack.isEmpty() ? null : byItem.get(stack.getItem());
            if (at == null) return -1;
            for (int i : at) if (ItemStack.isSameItemSameComponents(in(i), stack)) return i;
            if (output >= 0) for (int i : at) if (ItemStack.isSameItemSameComponents(out(i), stack)) return i;
            for (int i : at) if (meta(in(i)) == meta(stack)) return i;
            return -1;
        }
    }

    /** {@link #group(List, Predicate)} with nothing kept apart, or the recipes as they are when {@code recipes.groupPages} is off. */
    public static List<NeiBridge.Recipe> pages(List<NeiBridge.Recipe> recipes, Predicate<ItemStack> apart) {
        return LegacyConfig.groupRecipePages() ? group(recipes, apart) : recipes;
    }

    /** The slots of one recipe that could step through items, and the recipes that agree with it in everything else. */
    private record Place(int recipe, List<Integer> inputs, int output, Bucket bucket) {}

    private static final class Bucket {
        int size;
        final List<Place> members = new ArrayList<>();
        final Set<List<Object>> items = new HashSet<>();
    }

    /**
     * The pages of a handler's recipes: a group where its first recipe was, every other recipe unchanged and in its order. A recipe whose item
     * {@code apart} names (one the viewer hides, with every page that has it) stays by itself. One pass over the recipes; those whose result is
     * none of their inputs, nearly all, cost no more than that look.
     */
    static List<NeiBridge.Recipe> group(List<NeiBridge.Recipe> recipes, Predicate<ItemStack> apart) {
        if (recipes.size() < MIN) return recipes;
        Map<List<Object>, Bucket> buckets = new HashMap<>();
        Map<Integer, List<Place>> places = new HashMap<>();
        for (int i = 0; i < recipes.size(); i++) {
            NeiBridge.Recipe r = recipes.get(i);
            if (r.handler() == null || r.variants() != null) continue;
            Parts parts = null;
            Set<Integer> upgraded = new HashSet<>();
            for (int out = 0; out < r.outputs().size(); out++) {
                ItemStack made = single(r.outputs().get(out));
                if (made == null) continue;
                for (int in = 0; in < r.inputs().size(); in++) {
                    ItemStack taken = single(r.inputs().get(in));
                    if (taken == null || taken.getItem() != made.getItem() || meta(taken) != meta(made)) continue;
                    upgraded.add(in);
                    if (apart != null && (apart.test(taken) || apart.test(made))) continue;
                    if (parts == null) parts = new Parts(r);
                    List<Object> key = parts.without(List.of(in), out);
                    key.add(made.getCount());
                    key.add(added(taken, made));
                    place(places, buckets, i, List.of(in), out, key);
                }
            }
            if (upgraded.isEmpty()) continue;
            Set<Integer> done = new HashSet<>(upgraded);
            for (int in = 0; in < r.inputs().size(); in++) {
                ItemStack material = done.contains(in) ? null : single(r.inputs().get(in));
                if (material == null) continue;
                List<Integer> same = new ArrayList<>(2);
                for (int k = in; k < r.inputs().size(); k++) {
                    ItemStack other = done.contains(k) ? null : single(r.inputs().get(k));
                    if (other != null && ItemStack.matches(material, other)) same.add(k);
                }
                done.addAll(same);
                if (apart != null && apart.test(material)) continue;
                if (parts == null) parts = new Parts(r);
                place(places, buckets, i, List.copyOf(same), -1, parts.without(same, -1));
            }
        }
        if (places.isEmpty()) return recipes;
        Bucket[] of = new Bucket[recipes.size()];
        for (int i = 0; i < of.length; i++) {
            Place best = null;
            for (Place p : places.getOrDefault(i, List.of())) if (p.bucket.size >= MIN && (best == null || p.bucket.size > best.bucket.size)) best = p;
            if (best == null) continue;
            ItemStack taken = recipes.get(i).inputs().get(best.inputs.get(0)).stacks().get(0);
            // the same recipe listed twice stays listed twice
            if (!best.bucket.items.add(List.of(taken.getItem(), taken.getComponentsPatch()))) continue;
            best.bucket.members.add(best);
            of[i] = best.bucket;
        }
        List<NeiBridge.Recipe> pages = new ArrayList<>(recipes.size());
        for (int i = 0; i < of.length; i++) {
            if (of[i] == null || of[i].members.size() < MIN) pages.add(recipes.get(i));
            else if (of[i].members.get(0).recipe == i) pages.add(page(recipes, of[i].members));
        }
        return pages.size() == recipes.size() ? recipes : pages;
    }

    private static void place(Map<Integer, List<Place>> places, Map<List<Object>, Bucket> buckets, int recipe, List<Integer> inputs, int output, List<Object> key) {
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket());
        b.size++;
        places.computeIfAbsent(recipe, k -> new ArrayList<>(2)).add(new Place(recipe, inputs, output, b));
    }

    private static NeiBridge.Recipe page(List<NeiBridge.Recipe> recipes, List<Place> places) {
        Place first = places.get(0);
        List<NeiBridge.Recipe> members = new ArrayList<>(places.size());
        for (Place p : places) members.add(recipes.get(p.recipe));
        Variants v = new Variants(first.inputs, first.output, members);
        List<ItemStack> in = new ArrayList<>(members.size()), out = new ArrayList<>(members.size());
        for (int i = 0; i < members.size(); i++) {
            in.add(v.in(i));
            if (first.output >= 0) out.add(v.out(i));
        }
        NeiBridge.Recipe r = members.get(0);
        return new NeiBridge.Recipe(with(r.inputs(), first.inputs, in), first.output < 0 ? r.outputs() : with(r.outputs(), List.of(first.output), out),
                r.others(), r.handler(), r.index(), r.id(), v);
    }

    private static List<NeiBridge.Slot> with(List<NeiBridge.Slot> slots, List<Integer> places, List<ItemStack> stacks) {
        List<NeiBridge.Slot> out = new ArrayList<>(slots);
        for (int at : places) out.set(at, new NeiBridge.Slot(slots.get(at).x(), slots.get(at).y(), List.copyOf(stacks)));
        return out;
    }

    /** The slot's stack when it holds that one and nothing else. */
    private static ItemStack single(NeiBridge.Slot s) {
        return s.stacks().size() == 1 && s.fluids().isEmpty() && !s.stacks().get(0).isEmpty() ? s.stacks().get(0) : null;
    }

    private static int meta(ItemStack stack) {
        return stack.getOrDefault(CompatComponents.legacyMeta(), 0);
    }

    /** A recipe taken apart once: what each slot has and what the handler keeps, to be compared without the slots that differ. */
    private static final class Parts {
        private final List<Object> rest = new ArrayList<>();
        private final List<Object> places = new ArrayList<>();
        private final List<Object> inputs = new ArrayList<>(), outputs = new ArrayList<>();
        private final List<Integer> counts = new ArrayList<>();

        Parts(NeiBridge.Recipe r) {
            int shift = NeiBridge.pageShift(r);
            rest.add(NeiBridge.keyName(r.handler()));
            List<Object> others = new ArrayList<>();
            read(r.inputs(), shift, inputs);
            read(r.outputs(), shift, outputs);
            read(r.others(), shift, others);
            for (NeiBridge.Slot s : r.inputs()) counts.add(s.stacks().isEmpty() ? 0 : s.stacks().get(0).getCount());
            rest.add(others);
            kept(rest, r);
        }

        private void read(List<NeiBridge.Slot> slots, int shift, List<Object> contents) {
            places.add(slots.size());
            for (NeiBridge.Slot s : slots) {
                places.add(s.x());
                places.add(s.y() - shift);
                contents.add(content(s));
            }
        }

        /** All of the recipe but what the given slots hold: equal for recipes that may share a page. */
        List<Object> without(List<Integer> in, int out) {
            List<Object> key = new ArrayList<>(8);
            key.add(rest);
            key.add(places);
            key.add(List.copyOf(in));
            key.add(out);
            key.add(counts.get(in.get(0)));
            List<Object> left = new ArrayList<>(inputs);
            for (int at : in) left.set(at, "differs");
            key.add(left);
            left = new ArrayList<>(outputs);
            if (out >= 0) left.set(out, "differs");
            key.add(left);
            return key;
        }
    }

    private static List<Object> content(NeiBridge.Slot s) {
        List<Object> out = new ArrayList<>();
        for (ItemStack st : s.stacks()) {
            out.add(st.getItem());
            out.add(st.getCount());
            out.add(st.getComponentsPatch());
        }
        out.add(s.stacks().size());
        for (var f : s.fluids()) {
            out.add(f.getFluid());
            out.add(f.getAmount());
            out.add(f.getComponentsPatch());
        }
        return out;
    }

    /** What the result's data has that the item's had not, and what it lost. A legacy tag counts by its entries: an item may come with a tag of its own. */
    static Map<Object, Object> added(ItemStack taken, ItemStack made) {
        Map<Object, Object> out = new HashMap<>();
        DataComponentPatch before = taken.getComponentsPatch(), after = made.getComponentsPatch();
        if (before.equals(after)) return out;
        for (var e : after.entrySet()) {
            if (e.getKey() == DataComponents.CUSTOM_DATA || e.getValue().equals(before.getPatch(e.getKey()))) continue;
            out.put(e.getKey(), e.getValue());
        }
        for (var e : before.entrySet()) if (e.getKey() != DataComponents.CUSTOM_DATA && after.getPatch(e.getKey()) == null) out.put(e.getKey(), "lost");
        CompoundTag had = tag(taken), has = tag(made);
        for (String name : has.keySet()) {
            Tag value = has.get(name);
            if (!value.equals(had.get(name))) out.put("tag " + name, value);
        }
        for (String name : had.keySet()) if (!has.contains(name)) out.put("tag " + name, "lost");
        return out;
    }

    @SuppressWarnings("deprecation") // read only, never changed
    private static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).tag;
    }

    private static final ClassValue<List<Field>> FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = type; c != null && c != TemplateRecipeHandler.CachedRecipe.class && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        out.add(f);
                    } catch (RuntimeException e) {
                        // a field that cannot be read does not tell recipes apart
                    }
                }
            }
            return out;
        }
    };

    /**
     * What the handler's own object of the recipe says beyond its stacks, as far as it can be told: its class, its numbers, texts and choices (an
     * energy cost, a time), also in lists, and the classes of what it refers to. The item itself and its class are left out; they are what differs.
     */
    private static void kept(List<Object> key, NeiBridge.Recipe r) {
        Object cached;
        try {
            cached = r.handler().arecipes.get(r.index());
        } catch (RuntimeException | LinkageError e) {
            return; // a handler that keeps its recipes elsewhere
        }
        if (cached == null) return;
        key.add(cached.getClass());
        for (Field f : FIELDS.get(cached.getClass())) {
            Object value;
            try {
                value = f.get(cached);
            } catch (ReflectiveOperationException | RuntimeException e) {
                continue;
            }
            key.add(f.getName());
            key.add(told(value, 2));
        }
    }

    /** Longer lists count by their length: they are kept data, not something a page says. */
    private static final int LIST_MAX = 64;

    private static Object told(Object value, int depth) {
        if (value == null) return "null";
        if (value instanceof TemplateRecipeHandler || value instanceof PositionedStack || value instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack
                || value instanceof legacyconnector.v1_7_10.net.minecraft.item.Item || value instanceof legacyconnector.v1_7_10.net.minecraft.block.Block) return "item";
        if (value instanceof Number || value instanceof String || value instanceof Boolean || value instanceof Character || value instanceof Enum<?>) return value;
        try {
            if (value.getClass().isArray()) {
                int n = java.lang.reflect.Array.getLength(value);
                if (n > LIST_MAX || depth == 0) return n;
                List<Object> out = new ArrayList<>(n);
                for (int i = 0; i < n; i++) out.add(told(java.lang.reflect.Array.get(value, i), depth - 1));
                return out;
            }
            if (value instanceof java.util.Collection<?> c) {
                if (c.size() > LIST_MAX || depth == 0) return c.size();
                List<Object> out = new ArrayList<>(c.size());
                for (Object o : c) out.add(told(o, depth - 1));
                return out;
            }
            if (value instanceof Map<?, ?> m) {
                if (m.size() > LIST_MAX || depth == 0) return m.size();
                List<Object> out = new ArrayList<>(m.size());
                for (Map.Entry<?, ?> e : m.entrySet()) out.add(List.of(told(e.getKey(), depth - 1), told(e.getValue(), depth - 1)));
                return out;
            }
        } catch (RuntimeException | LinkageError e) {
            // a list of the mod's own that cannot be read: its class
        }
        return value.getClass();
    }
}
