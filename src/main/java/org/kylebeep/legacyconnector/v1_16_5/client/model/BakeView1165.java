package org.kylebeep.legacyconnector.v1_16_5.client.model;

import java.util.Map;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat;

/**
 * The baked models of the bake whose {@code ModifyBakingResult} (Forge 36's {@code ModelBakeEvent}) runs on this thread
 * ({@code ModelManagerBakeView1165Mixin}): Forge 36's manager held them, and the new missing model, while the event ran.
 */
public final class BakeView1165 {
    private static final ThreadLocal<Map<ModelResourceLocation, BakedModel>> BAKING = new ThreadLocal<>();

    private BakeView1165() {}

    public static void during(Map<ModelResourceLocation, BakedModel> models, Runnable event) {
        Map<ModelResourceLocation, BakedModel> outer = BAKING.get();
        BAKING.set(models);
        try {
            event.run();
        } finally {
            if (outer == null) BAKING.remove();
            else BAKING.set(outer);
        }
    }

    /**
     * Makes {@code answered} the models of the bake that runs here: its entries replace the bakery's when a hook answered another map. The hook's map has
     * the old kind of keys when it is the bakery's as the mod sees it ({@code ModelLocationCompat.bakedTopLevelModels}) or a copy of that: each entry goes
     * where {@code LegacyModelMap.put} would write it.
     */
    public static void take(Map<?, BakedModel> answered) {
        Map<ModelResourceLocation, BakedModel> models = BAKING.get();
        if (models == null || answered == null || answered == models) return;
        Map<ModelResourceLocation, BakedModel> copy = new java.util.LinkedHashMap<>(); // the answer may be a view of the bakery's
        java.util.Set<Object> known = new java.util.HashSet<>();
        // the bakery's records first: two of them can have one old key (an item's model and the same one a mod asked for by name), under which a copy of the
        // bakery's map holds the model of one: each keeps its own then
        Map<Object, BakedModel> first = new java.util.HashMap<>();
        Map<Object, java.util.List<BakedModel>> shared = new java.util.HashMap<>(); // the few old keys of several records
        models.forEach((record, model) -> {
            Object old = ModelLocationCompat.legacy(record);
            BakedModel other = first.putIfAbsent(old, model);
            if (other == null) return;
            java.util.List<BakedModel> all = shared.computeIfAbsent(old, k -> new java.util.ArrayList<>());
            if (all.isEmpty()) all.add(other);
            all.add(model);
        });
        for (Map.Entry<ModelResourceLocation, BakedModel> e : models.entrySet()) {
            ModelResourceLocation record = e.getKey();
            Object old = ModelLocationCompat.legacy(record), key = answered.containsKey(record) ? record : old;
            if (!answered.containsKey(key)) continue;
            known.add(record);
            known.add(old);
            BakedModel now = answered.get(key);
            copy.put(record, key == old && shared.containsKey(old) && shared.get(old).stream().anyMatch(m -> m == now) ? e.getValue() : now);
        }
        for (Map.Entry<?, BakedModel> e : answered.entrySet()) {
            ModelResourceLocation key = known.contains(e.getKey()) ? null : ModelLocationCompat.written(models, e.getKey());
            if (key != null) copy.put(key, e.getValue());
        }
        models.clear();
        models.putAll(copy);
    }

    /** The bake's missing model while its event runs here, else null. */
    public static BakedModel missing() {
        Map<ModelResourceLocation, BakedModel> models = BAKING.get();
        return models == null ? null : models.get(ModelBakery.MISSING_MODEL_VARIANT);
    }

    /** The bake's model for {@code location} (or its missing model) while its event runs here, else null. */
    public static BakedModel model(ModelResourceLocation location) {
        Map<ModelResourceLocation, BakedModel> models = BAKING.get();
        if (models == null) return null;
        BakedModel model = location == null ? null : models.get(location);
        return model != null ? model : models.get(ModelBakery.MISSING_MODEL_VARIANT);
    }
}
