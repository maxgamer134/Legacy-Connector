package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockModelShaper;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TwinOres1122;

/**
 * The deepslate variants of ores that a mod draws with models it makes in ModelBakeEvent (IC2 Classic ships no model file at all): the variant's files are
 * made from the ore's files, which show nothing there. Such a variant draws what the ore draws.
 */
final class TwinOreModels1122 {
    private final Map<ModelResourceLocation, BakedModel> models;
    /** The variant's location and the ore's, per variant: states, then items. */
    private final Map<TwinOres1122.Twin, Map<ModelResourceLocation, ModelResourceLocation>> states = new LinkedHashMap<>(), items = new LinkedHashMap<>();
    private final Map<ModelResourceLocation, BakedModel> before = new HashMap<>();

    /** Before ModelBakeEvent: what the ores draw by their files. */
    TwinOreModels1122(Map<ModelResourceLocation, BakedModel> models) {
        this.models = models;
        for (var twin : TwinOres1122.all()) {
            Map<ModelResourceLocation, ModelResourceLocation> s = new LinkedHashMap<>(), i = new LinkedHashMap<>();
            for (var state : twin.block().getStateDefinition().getPossibleStates()) {
                var ore = twin.base().defaultBlockState().setValue(Legacy1122Block.META, state.getValue(Legacy1122Block.META));
                s.put(BlockModelShaper.stateToModelLocation(state), BlockModelShaper.stateToModelLocation(ore));
            }
            for (var item : twin.items().values()) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                i.put(ModelResourceLocation.inventory(id), ModelResourceLocation.inventory(id.withPath(p -> p.substring(0, p.length() - "_deepslate".length()))));
            }
            states.put(twin, s);
            items.put(twin, i);
            for (var ore : s.values()) before.put(ore, models.get(ore));
            for (var ore : i.values()) before.put(ore, models.get(ore));
        }
    }

    /** Right after the event: the blocks, and which variants' items follow once the item meshes are in place. */
    void shareBlocks() {
        items.entrySet().removeIf(e -> {
            boolean drawnByCode = share(states.get(e.getKey()), before, models);
            for (var ore : e.getValue().values()) drawnByCode |= models.get(ore) != before.get(ore);
            return !drawnByCode;
        });
    }

    void shareItems() {
        for (var locations : items.values()) {
            locations.forEach((twin, ore) -> {
                var model = models.get(ore);
                if (model != null) models.put(twin, model);
            });
        }
    }

    /** Gives each variant whose ore has another model than before that model. @return whether one had */
    static <K, M> boolean share(Map<K, K> locations, Map<K, M> before, Map<K, M> models) {
        boolean any = false;
        for (var e : locations.entrySet()) {
            M now = models.get(e.getValue());
            if (now == null || now == before.get(e.getValue())) continue;
            models.put(e.getKey(), now);
            any = true;
        }
        return any;
    }
}
