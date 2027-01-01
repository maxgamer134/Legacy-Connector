package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelState;
import net.neoforged.neoforge.client.model.CompositeModel;
import net.neoforged.neoforge.client.model.SeparateTransformsModel;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import org.kylebeep.legacyconnector.v1_16_5.client.BlockRender1165;

/**
 * Forge 36-40's {@code "transform"} key of a model file could hold one transformation per display context ({@code "thirdperson_righthand": {...},
 * "gui": {...}}) beside or instead of the root transformation ({@code ModelLoaderRegistry.deserializeTransform}): the model's custom state was then a
 * {@code SimpleModelTransform} of those parts, read by a geometry through {@code IModelConfiguration.getCombinedTransform()} (IE's OBJ items, through
 * {@code PerspectiveMapWrapper}). NeoForge reads {@code "transform"} as the root transformation only and refuses such a file, so the model is missing.
 * <p>Here the parts are read as Forge read them ({@code thirdperson}/{@code firstperson} for the right hand), the rest is the root transformation, and
 * the parts are kept with the model for {@link #combined}. Origins: Forge 36's TRSR reader moved a transformation by {@code origin - center}, NeoForge's
 * by {@code origin}; Forge then put each part {@code blockCenterToCorner} (by {@code +center}), so a part is exactly NeoForge's reading, and a root
 * beside parts (left as read) is NeoForge's reading moved by {@code -center}.</p>
 * <p>A geometry that asks nothing (an OBJ model, plain elements, a flat item) had the parts put round it by the last step of Forge's baking
 * ({@code ModelLoaderRegistry.bakeHelper}): {@link #withParts}.</p>
 */
public final class PerspectiveTransforms1165 {
    private PerspectiveTransforms1165() {}

    /** Forge 36's keys in its order: a later key of the same context wins ({@code thirdperson_righthand} over {@code thirdperson}). */
    private static final String[] KEYS = {"thirdperson", "thirdperson_righthand", "thirdperson_lefthand", "firstperson", "firstperson_righthand",
            "firstperson_lefthand", "head", "gui", "ground", "fixed"};
    private static final ItemDisplayContext[] CONTEXTS = {ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
            ItemDisplayContext.THIRD_PERSON_LEFT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            ItemDisplayContext.FIRST_PERSON_LEFT_HAND, ItemDisplayContext.HEAD, ItemDisplayContext.GUI, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED};

    private static final Map<BlockModel, ImmutableMap<ItemDisplayContext, Transformation>> PARTS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * The root transformation of a model's {@code "transform"} value; a value with display context keys keeps those parts with {@code model}.
     * {@code root} reads a plain transformation (NeoForge's deserializer).
     */
    public static Transformation read(JsonElement value, BlockModel model, BiFunction<JsonElement, JsonDeserializationContext, Transformation> root,
            JsonDeserializationContext context) {
        if (!value.isJsonObject() || !hasPart(value.getAsJsonObject())) {
            Transformation plain = root.apply(value, context);
            if (model != null) PARTS.put(model, ImmutableMap.of()); // a state of its own: the parent's parts do not count
            return plain;
        }
        JsonObject rest = value.getAsJsonObject().deepCopy();
        Map<ItemDisplayContext, Transformation> parts = new EnumMap<>(ItemDisplayContext.class);
        for (int i = 0; i < KEYS.length; i++) {
            JsonElement part = rest.remove(KEYS[i]);
            if (part != null) parts.put(CONTEXTS[i], root.apply(part, context));
        }
        Transformation base = rest.entrySet().isEmpty() ? Transformation.identity() : root.apply(rest, context).applyOrigin(new org.joml.Vector3f(-0.5F));
        if (model != null) PARTS.put(model, ImmutableMap.copyOf(parts));
        return base;
    }

    static boolean hasPart(JsonObject value) {
        for (String key : KEYS) {
            if (value.has(key)) return true;
        }
        return false;
    }

    /** The parts of {@code model}'s {@code "transform"}, or of the nearest parent that has one ({@code getCustomModelState}); empty when none has parts. */
    public static ImmutableMap<ItemDisplayContext, Transformation> parts(BlockModel model) {
        for (BlockModel m = model; m != null; m = m.parent) {
            ImmutableMap<ItemDisplayContext, Transformation> parts = PARTS.get(m);
            if (parts != null) return parts;
        }
        return ImmutableMap.of();
    }

    /**
     * Forge 36's {@code IModelConfiguration.getCombinedTransform()}: the root transformation, with the parts of the model's file, and the {@code "display"}
     * of the model for every context they do not name ({@code PerspectiveMapWrapper.getTransformsWithFallback}).
     */
    public static ModelState combined(IGeometryBakingContext context) {
        var parts = withDisplay(context instanceof BlockGeometryBakingContext block ? parts(block.owner) : ImmutableMap.of(), context.getTransforms());
        return parts.isEmpty() ? new SimpleModelState(context.getRootTransform()) : new SimpleModelTransform1165(parts, context.getRootTransform());
    }

    private static ImmutableMap<ItemDisplayContext, Transformation> withDisplay(ImmutableMap<ItemDisplayContext, Transformation> parts, ItemTransforms display) {
        Map<ItemDisplayContext, Transformation> all = new EnumMap<>(ItemDisplayContext.class);
        if (display != null) all.putAll(PerspectiveMapWrapper1165.getTransforms(display));
        parts.forEach((context, part) -> {
            if (!part.isIdentity()) all.put(context, part);
        });
        return ImmutableMap.copyOf(all);
    }

    /**
     * The end of Forge 36's {@code ModelLoaderRegistry.bakeHelper}: a model whose file has parts is drawn with them, unless it handles the display
     * contexts itself. Forge's own composite, layer and bucket models did so with {@link #combined}; NeoForge's know the {@code "display"} only.
     *
     * @param file the model that was baked; a flat item's is made anew for the baking and knows nothing of the file, {@code owner} is the file's then
     */
    public static BakedModel withParts(BakedModel baked, BlockModel file, BlockModel owner) {
        if (baked == null || file == null || PARTS.isEmpty()) return baked;
        ImmutableMap<ItemDisplayContext, Transformation> parts = parts(file);
        if (parts.isEmpty() && owner != file && !PARTS.containsKey(file)) parts = parts(owner);
        if (parts.isEmpty() || BlockRender1165.doesHandlePerspectives(baked) || baked instanceof SeparateTransformsModel.Baked) return baked;
        if (baked instanceof CompositeModel.Baked) parts = withDisplay(parts, file.getTransforms());
        return new PerspectiveMapWrapper1165(baked, parts);
    }
}
