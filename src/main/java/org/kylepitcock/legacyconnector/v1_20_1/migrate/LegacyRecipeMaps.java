package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ArrayListMultimap;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * The recipe manager's maps as legacy code saw them: {@code RecipeManager.recipes} (recipes by type, then by id) and {@code RecipeManager.byName}
 * (recipes by id), holding bare recipes. 1.21.1 keeps holders in immutable maps; legacy mods (a recipe library adding its recipes after each reload)
 * wrote into the maps. These views read the manager and write through to it: a put adds or replaces that recipe in the manager, whose maps become
 * mutable copies on the first write. Removing through a view is not supported (no legacy caller seen).
 */
public final class LegacyRecipeMaps {
    private LegacyRecipeMaps() {}

    private static final Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** {@code RecipeManager.recipes} (field read). */
    public static Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> recipes(RecipeManager manager) {
        return new ByType(manager);
    }

    /** {@code RecipeManager.byName} (field read). */
    public static Map<ResourceLocation, Recipe<?>> byName(RecipeManager manager) {
        return new ById(manager, null);
    }

    /**
     * {@code RecipeManager.byName = map} (a mod's accessor setter): the 1.20.1 map held recipes, the 1.21.1 field holds recipe holders, so each value is
     * wrapped under its key (a holder already given stays as it is). Without this the raw recipes end up in the field and every reader of
     * {@code getRecipes()} fails on them.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setByName(RecipeManager manager, Map map) {
        Map<ResourceLocation, RecipeHolder<?>> out = new LinkedHashMap<>();
        if (map != null) {
            for (Object o : map.entrySet()) {
                Map.Entry e = (Map.Entry) o;
                if (!(e.getKey() instanceof ResourceLocation id) || e.getValue() == null) continue;
                Object v = e.getValue();
                if (v instanceof RecipeHolder<?> h) out.put(id, h);
                else if (v instanceof Recipe<?> r) out.put(id, new RecipeHolder<>(id, r));
            }
        }
        synchronized (manager) {
            manager.byName = out;
        }
    }

    /**
     * The recipe manager storing its by-name map at the end of a reload: values a legacy mod put in as plain recipes (it captured the builder) are wrapped
     * into holders, and those holders are added to the by-type list (the mod never reached that one). A map of holders only is stored as it is.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void storeByName(RecipeManager manager, Map<?, ?> byName, java.util.function.Consumer<Map<?, ?>> store) {
        boolean raw = false;
        for (Object v : byName.values()) if (!(v instanceof RecipeHolder<?>)) { raw = true; break; }
        if (!raw) {
            store.accept(byName);
            return;
        }
        Map<ResourceLocation, RecipeHolder<?>> out = new LinkedHashMap<>();
        java.util.List<RecipeHolder<?>> added = new java.util.ArrayList<>();
        for (Map.Entry<?, ?> e : byName.entrySet()) {
            if (!(e.getKey() instanceof ResourceLocation id)) continue;
            if (e.getValue() instanceof RecipeHolder<?> h) out.put(id, h);
            else if (e.getValue() instanceof Recipe<?> r) {
                RecipeHolder<?> h = new RecipeHolder<>(id, r);
                out.put(id, h);
                added.add(h);
            }
        }
        store.accept(out);
        synchronized (manager) {
            if (!(manager.byType instanceof ArrayListMultimap)) manager.byType = ArrayListMultimap.create(manager.byType);
            for (RecipeHolder<?> h : added) manager.byType.put(h.value().getType(), h);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes").info("{} recipe(s) a legacy mod added to the recipe manager as plain recipes were stored as holders", added.size());
    }

    /** Adds {@code recipe} as {@code id} to the manager, replacing a recipe of that id. */
    static void add(RecipeManager manager, ResourceLocation id, Recipe<?> recipe) {
        if (id == null || recipe == null) {
            if (WARNED.add(recipe == null ? "null" : recipe.getClass().getName())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes").warn("A legacy mod put a recipe without an id into the recipe manager ({}); left out",
                        recipe == null ? "null" : recipe.getClass().getName());
            }
            return;
        }
        synchronized (manager) {
            if (!(manager.byType instanceof ArrayListMultimap)) manager.byType = ArrayListMultimap.create(manager.byType);
            if (!(manager.byName instanceof HashMap)) manager.byName = new LinkedHashMap<>(manager.byName);
            RecipeHolder<?> old = manager.byName.get(id);
            // by identity: a holder's equals reads its id
            if (old != null) manager.byType.get(old.value().getType()).removeIf(h -> h == old);
            RecipeHolder<?> holder = new RecipeHolder<>(id, recipe);
            manager.byName.put(id, holder);
            manager.byType.put(recipe.getType(), holder);
        }
    }

    private static Map<ResourceLocation, Recipe<?>> snapshot(RecipeManager manager, RecipeType<?> type) {
        Map<ResourceLocation, Recipe<?>> out = new LinkedHashMap<>();
        for (RecipeHolder<?> h : type == null ? manager.byName.values() : manager.byType.get(type)) {
            out.put(h.id(), h.value());
            // a mod that rebuilds the manager from these maps reads each recipe's id back while the server is not current yet (the first data load)
            RecipeCompat.rememberId(h.value(), h.id());
        }
        return out;
    }

    /** Recipes of one type (or all, {@code type == null}) by id. */
    private static final class ById extends AbstractMap<ResourceLocation, Recipe<?>> {
        private final RecipeManager manager;
        private final RecipeType<?> type;

        ById(RecipeManager manager, RecipeType<?> type) {
            this.manager = manager;
            this.type = type;
        }

        @Override
        public Recipe<?> get(Object key) {
            RecipeHolder<?> h = key instanceof ResourceLocation id ? manager.byName.get(id) : null;
            if (h == null || (type != null && h.value().getType() != type)) return null;
            RecipeCompat.rememberId(h.value(), h.id());
            return h.value();
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Recipe<?> put(ResourceLocation id, Recipe<?> recipe) {
            Recipe<?> old = get(id);
            add(manager, id, recipe);
            return old;
        }

        @Override
        public Set<Entry<ResourceLocation, Recipe<?>>> entrySet() {
            return java.util.Collections.unmodifiableMap(snapshot(manager, type)).entrySet();
        }
    }

    /** Recipes by type: each value a {@link ById} view of that type. */
    private static final class ByType extends AbstractMap<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> {
        private final RecipeManager manager;

        ByType(RecipeManager manager) {
            this.manager = manager;
        }

        @Override
        public Map<ResourceLocation, Recipe<?>> get(Object key) {
            return key instanceof RecipeType<?> type && manager.byType.containsKey(type) ? new ById(manager, type) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Map<ResourceLocation, Recipe<?>> computeIfAbsent(RecipeType<?> type,
                Function<? super RecipeType<?>, ? extends Map<ResourceLocation, Recipe<?>>> mapping) {
            // the mod's new map would be detached from the manager: the view of the type takes its place, empty until a recipe is put
            return new ById(manager, type);
        }

        @Override
        public Map<ResourceLocation, Recipe<?>> put(RecipeType<?> type, Map<ResourceLocation, Recipe<?>> recipes) {
            Map<ResourceLocation, Recipe<?>> old = get(type);
            recipes.forEach((id, recipe) -> add(manager, id, recipe));
            return old;
        }

        @Override
        public Set<Entry<RecipeType<?>, Map<ResourceLocation, Recipe<?>>>> entrySet() {
            Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> now = new LinkedHashMap<>();
            for (RecipeType<?> type : manager.byType.keySet()) now.put(type, new ById(manager, type));
            return now.entrySet();
        }
    }
}
