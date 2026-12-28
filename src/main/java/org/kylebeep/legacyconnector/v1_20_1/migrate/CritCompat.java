package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.LocationPredicate;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Advancement trigger and predicate calls of 1.20.1: the JSON readers and writers ({@code ItemPredicate.fromJson}, {@code ContextAwarePredicate.toJson}...) became
 * codecs in 1.21.1. The helpers run a codec over JSON with the ops of the decode in progress ({@link LegacySimpleCriterionTrigger} sets them), else the running
 * server's registries, else plain JSON.
 */
@SuppressWarnings({"unchecked", "rawtypes"})
public final class CritCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/triggers");
    static final ThreadLocal<DynamicOps<?>> CURRENT = new ThreadLocal<>();

    private CritCompat() {}

    static DynamicOps<?> ops() {
        DynamicOps<?> ops = CURRENT.get();
        if (ops != null) return ops;
        // the running server's or client's registries, else the built-in ones (a mod reading trigger JSON while it loads)
        return RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
    }

    public static <T> T decode(Codec<T> codec, JsonElement json) {
        if (json == null || json.isJsonNull()) return null;
        return decodeWith(codec, json, ops());
    }

    private static <T, U> T decodeWith(Codec<T> codec, JsonElement json, DynamicOps<U> ops) {
        U converted = JsonOps.INSTANCE.convertTo(ops, json);
        var result = codec.parse(ops, converted);
        if (result.error().isPresent()) {
            LOG.warn("Cannot read advancement JSON {}: {}", json, result.error().get().message());
            return null;
        }
        return result.result().orElse(null);
    }

    public static <T> JsonElement encode(Codec<T> codec, T value) {
        return encodeWith(codec, value, ops());
    }

    private static <T, U> JsonElement encodeWith(Codec<T> codec, T value, DynamicOps<U> ops) {
        var result = codec.encodeStart(ops, value);
        if (result.error().isPresent()) return null;
        U out = result.result().orElse(null);
        return out == null ? null : ops.convertTo(JsonOps.INSTANCE, out);
    }

    public static JsonElement toJson(ContextAwarePredicate predicate) {
        return encode(ContextAwarePredicate.CODEC, predicate);
    }

    /**
     * {@code CriterionTriggerInstance.serializeToJson(context)}: the condition's JSON object (what an advancement file holds under "conditions").
     * 1.21.1 conditions have no JSON method: a legacy one keeps its own, any other is written by its trigger's codec (the trigger found as for
     * {@code new Criterion(instance)}). An empty object when the trigger is unknown or the codec refuses.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.google.gson.JsonObject conditionsToJson(net.minecraft.advancements.CriterionTriggerInstance instance, LegacySerializationContext context) {
        if (instance instanceof LegacyCriterionInstance legacy) return legacy.serializeToJson(context);
        net.minecraft.resources.Identifier id = Round6Compat.criterionId(instance);
        net.minecraft.advancements.CriterionTrigger trigger = id == null ? null
                : org.kylebeep.legacyconnector.core.host.HostRegistries.get(net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES, id);
        JsonElement json = trigger == null ? null : encode((Codec) trigger.codec(), instance);
        if (json != null && json.isJsonObject()) return json.getAsJsonObject();
        LOG.warn("Cannot write advancement condition {} as JSON (trigger {})", instance, id);
        return new com.google.gson.JsonObject();
    }

    // ---- ContextAwarePredicate

    public static ContextAwarePredicate anyPlayer() {
        return ContextAwarePredicate.create();
    }

    public static JsonElement contextToJson(ContextAwarePredicate predicate, LegacySerializationContext context) {
        JsonElement e = toJson(predicate);
        return e == null ? new JsonArray() : e;
    }

    /** {@code EntityPredicate.fromJson(json, name, context)}: a list of loot conditions, or one entity predicate (what most files have). */
    public static ContextAwarePredicate entityFromJson(JsonObject json, String name, LegacyDeserializationContext context) {
        ContextAwarePredicate p = json.has(name) ? decode(EntityPredicate.ADVANCEMENT_CODEC, json.get(name)) : null;
        return p == null ? anyPlayer() : p;
    }

    public static ContextAwarePredicate fromElement(String name, LegacyDeserializationContext context, JsonElement element, net.minecraft.world.level.storage.loot.parameters.LootContextParamSet params) {
        ContextAwarePredicate p = decode(ContextAwarePredicate.CODEC, element);
        return p == null ? anyPlayer() : p;
    }

    // ---- ItemPredicate, EntityPredicate, LocationPredicate: "ANY" and JSON

    public static ItemPredicate anyItem() {
        return ItemPredicate.Builder.item().build();
    }

    public static EntityPredicate anyEntity() {
        return EntityPredicate.Builder.entity().build();
    }

    public static LocationPredicate anyLocation() {
        return LocationPredicate.Builder.location().build();
    }

    /** 1.20.1's {@code ItemPredicate.register(id, factory)}: custom predicate types, read from a {@code "type"} key of the JSON before the vanilla fields. */
    private static final java.util.Map<net.minecraft.resources.Identifier, java.util.function.Function<com.google.gson.JsonObject, ItemPredicate>> CUSTOM_ITEM_PREDICATES =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static void registerItemPredicate(net.minecraft.resources.Identifier id, java.util.function.Function<com.google.gson.JsonObject, ItemPredicate> factory) {
        CUSTOM_ITEM_PREDICATES.put(id, factory);
    }

    /** Built predicates of {@link #registeredItemPredicate}, by their JSON (a factory that failed is remembered as empty). */
    private static final java.util.Map<JsonElement, java.util.Optional<ItemPredicate>> BUILT_CUSTOM = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> FAILED_TYPES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The predicate a mod's registered factory makes of {@code json} (whose {@code "type"} names it), built once per JSON; null when no factory of that type
     * is registered (yet) or it failed (logged once per type). Used by the data of legacy jars ({@link LegacyItemSubPredicate}).
     */
    public static ItemPredicate registeredItemPredicate(JsonElement json) {
        if (json == null || !json.isJsonObject() || !json.getAsJsonObject().has("type") || !json.getAsJsonObject().get("type").isJsonPrimitive()) return null;
        java.util.Optional<ItemPredicate> built = BUILT_CUSTOM.get(json);
        if (built != null) return built.orElse(null);
        String name = json.getAsJsonObject().get("type").getAsString();
        net.minecraft.resources.Identifier type = net.minecraft.resources.Identifier.tryParse(name);
        var factory = type == null ? null : CUSTOM_ITEM_PREDICATES.get(type);
        if (factory == null) return null;
        ItemPredicate p;
        try {
            p = factory.apply(json.getAsJsonObject().deepCopy());
        } catch (RuntimeException | LinkageError e) {
            if (FAILED_TYPES.add(name)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/ItemPredicates").warn("Item predicate type {} failed on {}: {}", name, json, e.toString());
            p = null;
        }
        BUILT_CUSTOM.put(json, java.util.Optional.ofNullable(p));
        return p;
    }

    public static ItemPredicate itemFromJson(JsonElement json) {
        if (json != null && json.isJsonObject() && json.getAsJsonObject().has("type") && json.getAsJsonObject().get("type").isJsonPrimitive()) {
            net.minecraft.resources.Identifier type = net.minecraft.resources.Identifier.tryParse(json.getAsJsonObject().get("type").getAsString());
            var factory = type == null ? null : CUSTOM_ITEM_PREDICATES.get(type);
            if (factory != null) return factory.apply(json.getAsJsonObject());
        }
        ItemPredicate p = decode(ItemPredicate.CODEC, json);
        return p == null ? anyItem() : p;
    }

    public static JsonElement itemToJson(ItemPredicate predicate) {
        return encode(ItemPredicate.CODEC, predicate);
    }

    public static ItemPredicate[] itemsFromJsonArray(JsonElement json) {
        if (json == null || json.isJsonNull()) return new ItemPredicate[0];
        JsonArray array = json.getAsJsonArray();
        ItemPredicate[] out = new ItemPredicate[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = itemFromJson(array.get(i));
        return out;
    }

    public static EntityPredicate entityPredicateFromJson(JsonElement json) {
        EntityPredicate p = decode(EntityPredicate.CODEC, json);
        return p == null ? anyEntity() : p;
    }

    public static JsonElement entityPredicateToJson(EntityPredicate predicate) {
        return encode(EntityPredicate.CODEC, predicate);
    }

    /** {@code DamageSourcePredicate.fromJson(JsonElement)} (1.20.1): a predicate that is codec-decoded in 1.21.1; absent or malformed JSON is the match-anything predicate. */
    public static net.minecraft.advancements.criterion.DamageSourcePredicate damageSourceFromJson(JsonElement json) {
        net.minecraft.advancements.criterion.DamageSourcePredicate p = decode(net.minecraft.advancements.criterion.DamageSourcePredicate.CODEC, json);
        return p == null ? new net.minecraft.advancements.criterion.DamageSourcePredicate(java.util.List.of(), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty()) : p;
    }

    public static LocationPredicate locationFromJson(JsonElement json) {
        LocationPredicate p = decode(LocationPredicate.CODEC, json);
        return p == null ? anyLocation() : p;
    }

    public static JsonElement locationToJson(LocationPredicate predicate) {
        return encode(LocationPredicate.CODEC, predicate);
    }

    public static boolean matches(ItemPredicate predicate, ItemStack stack) {
        return predicate.test(stack);
    }

    /** Used by {@link LegacySimpleCriterionTrigger}'s codec: the plain JSON object of an instance written in 1.21.1 ops. */
    static JsonObject asObject(JsonElement e) {
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    private static final com.google.gson.Gson PLAIN = new com.google.gson.Gson();

    /** What 1.14's and 1.15's {@code createInstance(JsonObject, JsonDeserializationContext)} got besides the conditions. */
    private static final com.google.gson.JsonDeserializationContext PLAIN_CONTEXT = new com.google.gson.JsonDeserializationContext() {
        @Override
        public <T> T deserialize(JsonElement json, java.lang.reflect.Type type) {
            return PLAIN.fromJson(json, type);
        }
    };

    /**
     * {@code codec()} of a trigger that implements {@code CriterionTrigger} directly (1.20.1 had {@code createInstance(JsonObject, DeserializationContext)}
     * and {@code getId()} on the interface): reads the conditions as JSON and calls the mod's method.
     */
    public static Codec directCodec(Object trigger) {
        java.lang.reflect.Method create = null;
        java.lang.reflect.Method bridge = null;
        for (java.lang.reflect.Method m : Declared.publicMethods(trigger.getClass())) {
            if (!m.getName().equals("createInstance") || m.getParameterCount() != 2 || !JsonObject.class.isAssignableFrom(m.getParameterTypes()[0])) continue;
            if (!m.isBridge() && !m.isSynthetic()) create = m;
            else bridge = m;
        }
        // a mod whose own method kept another name (1.16 jars built against other mappings): only the compiler's bridge carries the interface name,
        // and it calls the mod's method
        if (create == null) create = bridge;
        final java.lang.reflect.Method createFinal = create;
        String id;
        try {
            id = String.valueOf(Declared.publicMethod(trigger.getClass(), "getId").invoke(trigger));
        } catch (ReflectiveOperationException | RuntimeException e) {
            id = trigger.getClass().getName();
        }
        final String name = id;
        return new Codec<Object>() {
            @Override
            public <U> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<Object, U>> decode(DynamicOps<U> ops, U input) {
                if (createFinal == null) return com.mojang.serialization.DataResult.error(() -> "Trigger " + name + " has no createInstance");
                DynamicOps<?> before = CURRENT.get();
                CURRENT.set(ops);
                try {
                    JsonObject json = asObject(ops.convertTo(JsonOps.INSTANCE, input));
                    // 1.14 and 1.15 handed the plain Gson context in, 1.16 its own (the predicates' context)
                    Object context = createFinal.getParameterTypes()[1] == com.google.gson.JsonDeserializationContext.class ? PLAIN_CONTEXT
                            : new LegacyDeserializationContext(net.minecraft.resources.Identifier.parse(name));
                    Object instance = createFinal.invoke(trigger, json, context);
                    return com.mojang.serialization.DataResult.success(com.mojang.datafixers.util.Pair.of(instance, ops.empty()));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    // the trigger's own exception, not the reflective wrapper around it
                    Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                    return com.mojang.serialization.DataResult.error(() -> "Cannot read the conditions of trigger " + name + ": " + cause
                            + (cause.getStackTrace().length > 0 ? " at " + cause.getStackTrace()[0] : ""));
                } finally {
                    CURRENT.set(before);
                    if (before == null) CURRENT.remove();
                }
            }

            @Override
            public <U> com.mojang.serialization.DataResult<U> encode(Object instance, DynamicOps<U> ops, U prefix) {
                try {
                    JsonObject json = (JsonObject) Declared.publicMethod(instance.getClass(), "serializeToJson", LegacySerializationContext.class).invoke(instance, LegacySerializationContext.INSTANCE);
                    return com.mojang.serialization.DataResult.success(JsonOps.INSTANCE.convertTo(ops, (JsonElement) json));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return com.mojang.serialization.DataResult.error(() -> "Cannot write the conditions of trigger " + name + ": " + e);
                }
            }
        };
    }
}
