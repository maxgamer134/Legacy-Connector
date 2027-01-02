package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.degraded.FailedCalls;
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

    /**
     * A predicate a mod reads, from 1.20.1's keys ({@code tag}, {@code nbt}, {@code biome}...) as well: the codec ignores a key it does not know, and a
     * predicate that lost its tag matches everything. The loader's converter does it, reached by name as {@link ConventionTags1201} reaches its tag table.
     */
    static <T> T decodeOld(String kind, Codec<T> codec, JsonElement json) {
        if (json == null || json.isJsonNull()) return null;
        if (Converter.LEGACY_PREDICATE != null) {
            try {
                json = com.google.gson.JsonParser.parseString((String) Converter.LEGACY_PREDICATE.invokeExact(kind, json.toString()));
            } catch (Throwable t) {
                LOG.warn("Cannot convert the {} predicate {}: {}", kind, json, t.toString());
            }
        }
        // without a decode in progress a tag may not be known yet (loot tables are read before the tags are bound): it is made, as the game's own loot reader does
        DynamicOps<?> ops = CURRENT.get();
        if (ops == null) ops = RegistryOps.create(JsonOps.INSTANCE, LootTableRegistries.tagAdding(MigrateContext.registries()));
        return decodeWith(codec, json, ops);
    }

    private static final class Converter {
        static final java.lang.invoke.MethodHandle LEGACY_PREDICATE = find();

        private static java.lang.invoke.MethodHandle find() {
            try {
                Class<?> c = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201", true, CritCompat.class.getClassLoader());
                return java.lang.invoke.MethodHandles.publicLookup().findStatic(c, "legacyPredicate",
                        java.lang.invoke.MethodType.methodType(String.class, String.class, String.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                return null;
            }
        }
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
        // a mod's class that implements the interface itself writes its conditions itself
        OwnMethods1201.Own own = instance == null ? null : OwnMethods1201.nearest(instance.getClass(), OwnMethods1201::belowTheGame, "serializeToJson",
                com.google.gson.JsonObject.class, LegacySerializationContext.class);
        if (own != null) return (com.google.gson.JsonObject) OwnMethods1201.invoke(own.handle(), instance, context);
        net.minecraft.resources.ResourceLocation id = Round6Compat.criterionId(instance);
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
        ContextAwarePredicate p = json.has(name) ? decodeOld("entity", EntityPredicate.ADVANCEMENT_CODEC, json.get(name)) : null;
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

    /** 1.20.1 had one constant of each, which mods compare with {@code ==}. */
    private static final class Any {
        static final EntityPredicate ENTITY = EntityPredicate.Builder.entity().build();
        static final LocationPredicate LOCATION = LocationPredicate.Builder.location().build();
    }

    public static EntityPredicate anyEntity() {
        return Any.ENTITY;
    }

    // ---- the entity parts a mod reads from json of its own (FREX's material maps), 1.16 to 1.20.1 -------------------------------------------------

    /** {@code EntityEquipmentPredicate.fromJson(json)}: read as the equipment of an entity predicate, whose items are converted like any other. */
    public static net.minecraft.advancements.critereon.EntityEquipmentPredicate equipmentFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return RemovedCalls1201.anyEquipment();
        JsonObject entity = new JsonObject();
        entity.add("equipment", json);
        return entityPredicateFromJson(entity).equipment().orElseGet(RemovedCalls1201::anyEquipment);
    }

    /** {@code FishingHookPredicate.fromJson(json)}. */
    public static net.minecraft.advancements.critereon.FishingHookPredicate fishingHookFromJson(JsonElement json) {
        if (json == null || json.isJsonNull() || !json.getAsJsonObject().has("in_open_water")) {
            return net.minecraft.advancements.critereon.FishingHookPredicate.ANY;
        }
        return net.minecraft.advancements.critereon.FishingHookPredicate.inOpenWater(json.getAsJsonObject().get("in_open_water").getAsBoolean());
    }

    /** {@code PlayerPredicate.ANY}. */
    public static net.minecraft.advancements.critereon.PlayerPredicate anyPlayerPredicate() {
        return net.minecraft.advancements.critereon.PlayerPredicate.Builder.player().build();
    }

    /** {@code PlayerPredicate.fromJson(json)}: read with the codec, whose keys are the old ones. */
    public static net.minecraft.advancements.critereon.PlayerPredicate playerFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return anyPlayerPredicate();
        return net.minecraft.advancements.critereon.PlayerPredicate.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
    }

    /** 1.16 to 1.18 {@code FishingHookPredicate.matches(entity)}. */
    public static boolean fishingHookMatches(net.minecraft.advancements.critereon.FishingHookPredicate predicate, net.minecraft.world.entity.Entity entity) {
        return predicate.matches(entity, null, null);
    }

    /** 1.16 to 1.18 {@code PlayerPredicate.matches(entity)}. */
    public static boolean playerMatches(net.minecraft.advancements.critereon.PlayerPredicate predicate, net.minecraft.world.entity.Entity entity) {
        return entity != null && predicate.matches(entity, entity.level() instanceof net.minecraft.server.level.ServerLevel level ? level : null, null);
    }

    // ---- the other predicates that read and wrote their JSON themselves, up to 1.20.1 -------------------------------------------------------------

    /** {@code EnchantmentPredicate.fromJson(json)}; nothing is the predicate without a condition. */
    public static net.minecraft.advancements.critereon.EnchantmentPredicate enchantmentFromJson(JsonElement json) {
        var p = decodeOld("enchantment", net.minecraft.advancements.critereon.EnchantmentPredicate.CODEC, json);
        return p != null ? p : new net.minecraft.advancements.critereon.EnchantmentPredicate(java.util.Optional.empty(),
                net.minecraft.advancements.critereon.MinMaxBounds.Ints.ANY);
    }

    public static JsonElement enchantmentToJson(net.minecraft.advancements.critereon.EnchantmentPredicate predicate) {
        return encode(net.minecraft.advancements.critereon.EnchantmentPredicate.CODEC, predicate);
    }

    /** {@code EntityTypePredicate.fromJson(json)}; null, which matches any entity type, without one. */
    public static net.minecraft.advancements.critereon.EntityTypePredicate entityTypeFromJson(JsonElement json) {
        return decodeOld("entity_type", net.minecraft.advancements.critereon.EntityTypePredicate.CODEC, json);
    }

    public static JsonElement entityTypeToJson(net.minecraft.advancements.critereon.EntityTypePredicate predicate) {
        return predicate == null ? com.google.gson.JsonNull.INSTANCE : encode(net.minecraft.advancements.critereon.EntityTypePredicate.CODEC, predicate);
    }

    public static net.minecraft.advancements.critereon.FluidPredicate fluidFromJson(JsonElement json) {
        var p = decodeOld("fluid", net.minecraft.advancements.critereon.FluidPredicate.CODEC, json);
        return p != null ? p : net.minecraft.advancements.critereon.FluidPredicate.Builder.fluid().build();
    }

    public static JsonElement fluidToJson(net.minecraft.advancements.critereon.FluidPredicate predicate) {
        return encode(net.minecraft.advancements.critereon.FluidPredicate.CODEC, predicate);
    }

    public static net.minecraft.advancements.critereon.LightPredicate lightFromJson(JsonElement json) {
        var p = decodeOld("light", net.minecraft.advancements.critereon.LightPredicate.CODEC, json);
        return p != null ? p : new net.minecraft.advancements.critereon.LightPredicate(net.minecraft.advancements.critereon.MinMaxBounds.Ints.ANY);
    }

    public static JsonElement lightToJson(net.minecraft.advancements.critereon.LightPredicate predicate) {
        return encode(net.minecraft.advancements.critereon.LightPredicate.CODEC, predicate);
    }

    public static JsonElement equipmentToJson(net.minecraft.advancements.critereon.EntityEquipmentPredicate predicate) {
        return encode(net.minecraft.advancements.critereon.EntityEquipmentPredicate.CODEC, predicate);
    }

    public static JsonElement playerToJson(net.minecraft.advancements.critereon.PlayerPredicate predicate) {
        return encode(net.minecraft.advancements.critereon.PlayerPredicate.CODEC.codec(), predicate);
    }

    /** {@code EnchantmentPredicate.containedIn(enchantments and levels)}: 1.21.1 asks the component of the stack. */
    public static boolean enchantmentContainedIn(net.minecraft.advancements.critereon.EnchantmentPredicate predicate,
            java.util.Map<net.minecraft.world.item.enchantment.Enchantment, Integer> levels) {
        var registry = MigrateContext.registries().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var enchantments = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        levels.forEach((enchantment, level) -> enchantments.set(registry.wrapAsHolder(enchantment), level));
        return predicate.containedIn(enchantments.toImmutable());
    }

    /** {@code ContextAwarePredicate.fromJsonArray(json, name, context)}, 1.18.2's {@code EntityPredicate.Composite.fromJsonArray}. */
    public static ContextAwarePredicate[] contextsFromJsonArray(JsonObject json, String name, LegacyDeserializationContext context) {
        JsonElement element = json.get(name);
        if (element == null || element.isJsonNull()) return new ContextAwarePredicate[0];
        JsonArray array = net.minecraft.util.GsonHelper.convertToJsonArray(element, name);
        ContextAwarePredicate[] out = new ContextAwarePredicate[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = fromElement(name + "[" + i + "]", context, array.get(i), net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ADVANCEMENT_ENTITY);
        }
        return out;
    }

    public static JsonElement contextsToJson(ContextAwarePredicate[] predicates, LegacySerializationContext context) {
        if (predicates.length == 0) return com.google.gson.JsonNull.INSTANCE;
        JsonArray array = new JsonArray();
        for (ContextAwarePredicate predicate : predicates) array.add(contextToJson(predicate, context));
        return array;
    }

    public static LocationPredicate anyLocation() {
        return Any.LOCATION;
    }

    /** 1.20.1's {@code ItemPredicate.register(id, factory)}: custom predicate types, read from a {@code "type"} key of the JSON before the vanilla fields. */
    private static final java.util.Map<net.minecraft.resources.ResourceLocation, java.util.function.Function<com.google.gson.JsonObject, ItemPredicate>> CUSTOM_ITEM_PREDICATES =
            new java.util.concurrent.ConcurrentHashMap<>();

    public static void registerItemPredicate(net.minecraft.resources.ResourceLocation id, java.util.function.Function<com.google.gson.JsonObject, ItemPredicate> factory) {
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
        net.minecraft.resources.ResourceLocation type = net.minecraft.resources.ResourceLocation.tryParse(name);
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
            net.minecraft.resources.ResourceLocation type = net.minecraft.resources.ResourceLocation.tryParse(json.getAsJsonObject().get("type").getAsString());
            var factory = type == null ? null : CUSTOM_ITEM_PREDICATES.get(type);
            if (factory != null) return factory.apply(json.getAsJsonObject());
        }
        ItemPredicate p = decodeOld("item", ItemPredicate.CODEC, json);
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
        EntityPredicate p = decodeOld("entity", EntityPredicate.CODEC, json);
        return p == null ? anyEntity() : p;
    }

    public static JsonElement entityPredicateToJson(EntityPredicate predicate) {
        return encode(EntityPredicate.CODEC, predicate);
    }

    /** {@code DamageSourcePredicate.fromJson(JsonElement)} (1.20.1): a predicate that is codec-decoded in 1.21.1; absent or malformed JSON is the match-anything predicate. */
    public static net.minecraft.advancements.critereon.DamageSourcePredicate damageSourceFromJson(JsonElement json) {
        net.minecraft.advancements.critereon.DamageSourcePredicate p = decodeOld("damage", net.minecraft.advancements.critereon.DamageSourcePredicate.CODEC, json);
        return p == null ? new net.minecraft.advancements.critereon.DamageSourcePredicate(java.util.List.of(), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty()) : p;
    }

    public static LocationPredicate locationFromJson(JsonElement json) {
        LocationPredicate p = decodeOld("location", LocationPredicate.CODEC, json);
        return p == null ? anyLocation() : p;
    }

    public static JsonElement locationToJson(LocationPredicate predicate) {
        return encode(LocationPredicate.CODEC, predicate);
    }

    /** {@code DistancePredicate.fromJson(JsonElement)}: nothing or JSON null is the predicate without a condition. */
    public static net.minecraft.advancements.critereon.DistancePredicate distanceFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return RemovedMembers1201.distanceAny();
        JsonObject o = net.minecraft.util.GsonHelper.convertToJsonObject(json, "distance");
        return new net.minecraft.advancements.critereon.DistancePredicate(RoundCompat.doublesFromJson(o.get("x")), RoundCompat.doublesFromJson(o.get("y")),
                RoundCompat.doublesFromJson(o.get("z")), RoundCompat.doublesFromJson(o.get("horizontal")), RoundCompat.doublesFromJson(o.get("absolute")));
    }

    /** {@code DistancePredicate.serializeToJson()}: JSON null without a condition (1.20.1's ANY), else all five ranges, an open one as JSON null. */
    public static JsonElement distanceToJson(net.minecraft.advancements.critereon.DistancePredicate predicate) {
        if (predicate.equals(RemovedMembers1201.distanceAny())) return com.google.gson.JsonNull.INSTANCE;
        JsonObject o = new JsonObject();
        o.add("x", Round11Compat.doublesToJson(predicate.x()));
        o.add("y", Round11Compat.doublesToJson(predicate.y()));
        o.add("z", Round11Compat.doublesToJson(predicate.z()));
        o.add("horizontal", Round11Compat.doublesToJson(predicate.horizontal()));
        o.add("absolute", Round11Compat.doublesToJson(predicate.absolute()));
        return o;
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
        // the class of a trigger need not be public: the game called it through the interface, whose methods 1.21.1 dropped (Declared opens them)
        net.minecraft.resources.ResourceLocation asked = null;
        Throwable failure = null;
        try {
            asked = (net.minecraft.resources.ResourceLocation) Declared.publicMethod(trigger.getClass(), "getId").invoke(trigger);
            if (asked == null) failure = new IllegalStateException("getId() answered null");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failure = FailedCalls.reason(e);
        }
        if (failure != null) FailedCalls.report(trigger.getClass(), "the advancement trigger could not tell its id, its conditions cannot be read", failure);
        final net.minecraft.resources.ResourceLocation id = asked;
        final Throwable noId = failure;
        final String name = id != null ? id.toString() : trigger.getClass().getName(); // for messages only
        return new Codec<Object>() {
            @Override
            public <U> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<Object, U>> decode(DynamicOps<U> ops, U input) {
                if (createFinal == null) return com.mojang.serialization.DataResult.error(() -> "Trigger " + name + " has no createInstance");
                DynamicOps<?> before = CURRENT.get();
                CURRENT.set(ops);
                try {
                    JsonObject json = asObject(ops.convertTo(JsonOps.INSTANCE, input));
                    // 1.14 and 1.15 handed the plain Gson context in, 1.16 its own (the predicates' context)
                    boolean plain = createFinal.getParameterTypes()[1] == com.google.gson.JsonDeserializationContext.class;
                    if (!plain && id == null) {
                        return com.mojang.serialization.DataResult.error(() -> "Cannot read the conditions of trigger " + name + " of mod "
                                + FailedCalls.modOf(trigger.getClass()) + ": it could not tell its id: " + noId);
                    }
                    Object context = plain ? PLAIN_CONTEXT : new LegacyDeserializationContext(id);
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
                } catch (ReflectiveOperationException | RuntimeException | NoClassDefFoundError e) {
                    return com.mojang.serialization.DataResult.error(() -> "Cannot write the conditions of trigger " + name + ": " + FailedCalls.reason(e));
                }
            }
        };
    }
}
