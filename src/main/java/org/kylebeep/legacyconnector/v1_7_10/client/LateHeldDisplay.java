package org.kylebeep.legacyconnector.v1_7_10.client;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BuiltInModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * How an item with an {@code IItemRenderer} is held depends on whether that renderer draws the hand, and 1.7.10 asked that when it drew one. A
 * renderer may load its whole model for the answer, so asking for every item while the pack is generated loaded all models of a mod, on each
 * resource reload anew. The model file is written as if the renderer drew both views; the first draw that needs the answer asks for it.
 */
public final class LateHeldDisplay {
    /** The {@code display} of an item's model for each answer. Equal looks share their parsed transforms. */
    public interface Look {
        JsonObject display(boolean drawsFirst, boolean drawsThird);
    }

    /** Whether the item's renderer draws it in the first or the third person. */
    public interface Renderer {
        boolean draws(boolean first);
    }

    private record Item(Look look, Renderer renderer) {}

    private static final Map<ResourceLocation, Item> ITEMS = new ConcurrentHashMap<>();

    private LateHeldDisplay() {}

    public static void note(ResourceLocation item, Look look, Renderer renderer) {
        if (item != null) ITEMS.put(item, new Item(look, renderer));
    }

    /** The item's model is written anew: its file says all until {@link #note}. */
    public static void forget(ResourceLocation item) {
        if (item != null) ITEMS.remove(item);
    }

    static void onModifyBaking(ModelEvent.ModifyBakingResult event) {
        apply(event.getModels());
    }

    public static void apply(Map<ModelResourceLocation, BakedModel> models) {
        Map<Look, ItemTransforms[]> parsed = new java.util.HashMap<>();
        for (var e : ITEMS.entrySet()) {
            var location = ModelResourceLocation.inventory(e.getKey());
            var model = models.get(location);
            if (model == null || model.getClass() != BuiltInModel.class) continue;
            var shown = parsed.computeIfAbsent(e.getValue().look(), LateHeldDisplay::parse);
            // a resource pack's own model of the item keeps its display
            if (!same(model.getTransforms(), shown[3])) continue;
            models.put(location, new BuiltInModel(new Transforms(shown, e.getValue().renderer()), model.getOverrides(), model.getParticleIcon(),
                    model.usesBlockLight()));
        }
    }

    /** By answer: 2 for the first person, 1 for the third. */
    private static ItemTransforms[] parse(Look look) {
        var out = new ItemTransforms[4];
        for (int i = 0; i < 4; i++) {
            var file = new JsonObject();
            file.add("display", look.display((i & 2) != 0, (i & 1) != 0));
            out[i] = BlockModel.fromString(file.toString()).getTransforms();
        }
        return out;
    }

    private static boolean same(ItemTransforms a, ItemTransforms b) {
        for (var context : ItemDisplayContext.values()) {
            if (!same(a, b, context)) return false;
        }
        return true;
    }

    private static boolean same(ItemTransforms a, ItemTransforms b, ItemDisplayContext context) {
        return a.getTransform(context).equals(b.getTransform(context));
    }

    private static final class Transforms extends ItemTransforms {
        private final ItemTransforms[] shown;
        private final Renderer renderer;
        private final Map<ItemDisplayContext, ItemTransform> known = new ConcurrentHashMap<>();
        private Boolean first, third;

        Transforms(ItemTransforms[] shown, Renderer renderer) {
            super(shown[3]);
            this.shown = shown;
            this.renderer = renderer;
        }

        @Override
        public ItemTransform getTransform(ItemDisplayContext context) {
            var found = known.get(context);
            if (found != null) return found;
            found = find(context);
            known.put(context, found);
            return found;
        }

        /** Asks only what makes a difference for this context: a slot, a drop or a frame never asks. */
        private ItemTransform find(ItemDisplayContext context) {
            int i = 0;
            if ((!same(shown[0], shown[2], context) || !same(shown[1], shown[3], context)) && first()) i = 2;
            if (!same(shown[i], shown[i | 1], context) && third()) i |= 1;
            return shown[i].getTransform(context);
        }

        private boolean first() {
            if (first == null) first = renderer.draws(true);
            return first;
        }

        private boolean third() {
            if (third == null) third = renderer.draws(false);
            return third;
        }
    }
}
