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
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;

/**
 * Forge 36-40's {@code "transform"} key of a model file could hold one transformation per display context ({@code "thirdperson_righthand": {...},
 * "gui": {...}}) beside or instead of the root transformation ({@code ModelLoaderRegistry.deserializeTransform}): the model's custom state was then a
 * {@code SimpleModelTransform} of those parts, read by a geometry through {@code IModelConfiguration.getCombinedTransform()} (IE's OBJ items, through
 * {@code PerspectiveMapWrapper}). NeoForge reads {@code "transform"} as the root transformation only and refuses such a file, so the model is missing.
 * <p>Here the parts are read as Forge read them ({@code thirdperson}/{@code firstperson} for the right hand), the rest is the root transformation, and
 * the parts are kept with the model for {@link #combined}. Origins: Forge 36's TRSR reader moved a transformation by {@code origin - center}, NeoForge's
 * by {@code origin}; Forge then put each part {@code blockCenterToCorner} (by {@code +center}), so a part is exactly NeoForge's reading, and a root
 * beside parts (left as read) is NeoForge's reading moved by {@code -center}.</p>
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
        if (!value.isJsonObject() || !hasPart(value.getAsJsonObject())) return root.apply(value, context);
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

    /** The parts read for {@code model}'s {@code "transform"}, empty when it had none. */
    public static ImmutableMap<ItemDisplayContext, Transformation> parts(BlockModel model) {
        ImmutableMap<ItemDisplayContext, Transformation> parts = model == null ? null : PARTS.get(model);
        return parts != null ? parts : ImmutableMap.of();
    }

    /** Forge 36's {@code IModelConfiguration.getCombinedTransform()}: the root transformation, with the parts of the model's file. */
    public static ModelState combined(IGeometryBakingContext context) {
        ImmutableMap<ItemDisplayContext, Transformation> parts = context instanceof BlockGeometryBakingContext block ? parts(block.owner) : ImmutableMap.of();
        return parts.isEmpty() ? new SimpleModelState(context.getRootTransform()) : new SimpleModelTransform1165(parts, context.getRootTransform());
    }
}
