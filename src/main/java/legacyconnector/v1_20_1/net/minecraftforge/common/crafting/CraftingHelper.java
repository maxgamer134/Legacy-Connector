package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.conditions.IConditionSerializer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;

/**
 * Forge 1.20.1's recipe JSON helpers, over NeoForge 1.21.1 (which reads recipes through codecs). A mod's own recipe type keeps its 1.20.1 JSON format
 * (the data converter leaves it alone) and its serializer parses it with these.
 */
public final class CraftingHelper {
    private static final Map<Identifier, IIngredientSerializer<?>> INGREDIENTS = new ConcurrentHashMap<>();
    private static final Map<Identifier, IConditionSerializer<?>> CONDITIONS = new ConcurrentHashMap<>();
    // Forge's field names: libraries read the maps reflectively (SuperMartijn642's Core Lib asks for "conditions"); the same map objects
    private static final Map<Identifier, IIngredientSerializer<?>> ingredients = INGREDIENTS;
    private static final Map<Identifier, IConditionSerializer<?>> conditions = CONDITIONS;

    private CraftingHelper() {
    }

    public static <T extends net.minecraft.world.item.crafting.Ingredient> IIngredientSerializer<T> register(Identifier key, IIngredientSerializer<T> serializer) {
        INGREDIENTS.put(key, serializer);
        registerType(key, typeFor(serializer));
        return serializer;
    }

    // ---- custom ingredient types (AbstractIngredient subclasses) ----------------------------------------------------------------

    private static final Map<IIngredientSerializer<?>, net.neoforged.neoforge.common.crafting.IngredientType<AbstractIngredient.Bridge>> TYPES = new ConcurrentHashMap<>();
    private static final Map<Identifier, net.neoforged.neoforge.common.crafting.IngredientType<?>> PENDING_TYPES = new ConcurrentHashMap<>();

    /** The NeoForge ingredient type of a 1.20.1 serializer: its JSON and network forms, read and written by the serializer. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.neoforged.neoforge.common.crafting.IngredientType<AbstractIngredient.Bridge> typeFor(IIngredientSerializer<?> serializer) {
        return TYPES.computeIfAbsent(serializer, s -> {
            com.mojang.serialization.MapCodec<AbstractIngredient.Bridge> codec = new com.mojang.serialization.MapCodec<>() {
                @Override
                public <T> java.util.stream.Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops) {
                    return java.util.stream.Stream.empty();
                }

                @Override
                public <T> com.mojang.serialization.DataResult<AbstractIngredient.Bridge> decode(com.mojang.serialization.DynamicOps<T> ops,
                        com.mojang.serialization.MapLike<T> input) {
                    try {
                        JsonObject obj = new JsonObject();
                        input.entries().forEach(p -> {
                            String k = ops.getStringValue(p.getFirst()).result().orElse(null);
                            if (k != null) obj.add(k, ops.convertTo(JsonOps.INSTANCE, p.getSecond()));
                        });
                        Object parsed = s.parse(obj);
                        if (parsed instanceof AbstractIngredient a) return com.mojang.serialization.DataResult.success((AbstractIngredient.Bridge) a.getCustomIngredient());
                        if (parsed instanceof net.minecraft.world.item.crafting.Ingredient i) return com.mojang.serialization.DataResult.success(AbstractIngredient.Bridge.adopt(i, s));
                        return com.mojang.serialization.DataResult.error(() -> "The ingredient serializer did not return an ingredient");
                    } catch (RuntimeException e) {
                        // an exception without a message said only "null": name it and where it came from
                        StackTraceElement top = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
                        return com.mojang.serialization.DataResult.error(() -> e.getMessage() != null ? e.getMessage() : e + (top == null ? "" : " at " + top));
                    }
                }

                @Override
                public <T> com.mojang.serialization.RecordBuilder<T> encode(AbstractIngredient.Bridge input, com.mojang.serialization.DynamicOps<T> ops,
                        com.mojang.serialization.RecordBuilder<T> prefix) {
                    JsonElement json = input.toJson();
                    if (json instanceof JsonObject obj) {
                        for (var e : obj.entrySet()) {
                            if (!e.getKey().equals("type")) prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                        }
                    }
                    return prefix;
                }
            };
            net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, AbstractIngredient.Bridge> stream = new net.minecraft.network.codec.StreamCodec<>() {
                @Override
                public AbstractIngredient.Bridge decode(net.minecraft.network.RegistryFriendlyByteBuf buf) {
                    Object parsed = ((IIngredientSerializer) s).parse(buf);
                    return parsed instanceof AbstractIngredient a ? (AbstractIngredient.Bridge) a.getCustomIngredient()
                            : AbstractIngredient.Bridge.adopt((net.minecraft.world.item.crafting.Ingredient) parsed, s);
                }

                @Override
                public void encode(net.minecraft.network.RegistryFriendlyByteBuf buf, AbstractIngredient.Bridge value) {
                    ((IIngredientSerializer) s).write(buf, value.owner());
                }
            };
            return new net.neoforged.neoforge.common.crafting.IngredientType<>(codec, stream);
        });
    }

    /**
     * Forge 1.20.1's ingredient serializers were a plain map, so mods registered them whenever they liked, often in common setup (after NeoForge froze
     * its registries). A plain {@code Registry.register} then threw, the type was parked for a register event that had already passed, and every
     * ingredient of that type became an unbound holder ("Unregistered holder in ... neoforge:ingredient_serializer" when a recipe was written, "Unknown
     * registry key" when read). {@code registerLate} registers into a frozen registry, like the condition codecs.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerType(Identifier key, net.neoforged.neoforge.common.crafting.IngredientType<?> type) {
        registerType((net.minecraft.core.Registry) net.neoforged.neoforge.registries.NeoForgeRegistries.INGREDIENT_TYPES, key, type);
    }

    static <V> void registerType(net.minecraft.core.Registry<V> registry, Identifier key, V type) {
        try {
            if (registry.containsKey(key)) {
                PENDING_TYPES.remove(key);
                return; // the same id again (Forge's map let a mod overwrite it; the registry refuses a duplicate): the first type stays
            }
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(registry, key, type);
            PENDING_TYPES.remove(key); // registered now: an earlier attempt parked for the flush must not register it again
        } catch (RuntimeException e) {
            PENDING_TYPES.put(key, (net.neoforged.neoforge.common.crafting.IngredientType<?>) type); // not registrable now; the layer's register event retries
        }
    }

    /** Called when NeoForge opens the ingredient type registry: types a mod registered earlier than that. */
    public static void flushTypes(java.util.function.BiConsumer<Identifier, net.neoforged.neoforge.common.crafting.IngredientType<?>> sink) {
        flush(PENDING_TYPES, net.neoforged.neoforge.registries.NeoForgeRegistries.INGREDIENT_TYPES::containsKey, sink);
    }

    /**
     * Registers what was parked, except ids the registry already holds: a mod that registers a type early (parked) and again once the registry is open (its
     * own register event handler, which may run before the layer's) registered the same id twice ("Adding duplicate key", the game stops at registry init).
     */
    static <V> void flush(Map<Identifier, V> pending, java.util.function.Predicate<Identifier> registered,
            java.util.function.BiConsumer<Identifier, V> sink) {
        pending.forEach((key, value) -> {
            if (!registered.test(key)) sink.accept(key, value);
        });
        pending.clear();
    }

    /** Forge 1.20.1's key of its vanilla ingredient serializer ({@code VanillaIngredientSerializer} was registered as {@code minecraft:item}). */
    static final Identifier VANILLA = Identifier.withDefaultNamespace("item");

    /**
     * {@code CraftingHelper.write(buffer, ingredient)}, in Forge 1.20.1's form: {@code -1}, the serializer's key, then what the serializer writes. Mods read
     * it back with {@code Ingredient.fromNetwork} or, after reading the marker and key themselves, {@link #getIngredient(Identifier,
     * net.minecraft.network.FriendlyByteBuf)}. A plain ingredient goes under {@code minecraft:item} as its matching items (the layer's
     * {@code Ingredient.toNetwork} form).
     */
    public static void write(net.minecraft.network.FriendlyByteBuf buffer, net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (writeLegacy(buffer, ingredient)) return;
        buffer.writeVarInt(-1);
        buffer.writeIdentifier(VANILLA);
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.ingredientItemsToNetwork(ingredient, buffer);
    }

    /**
     * Forge 1.20.1's {@code Ingredient.toNetwork} for an ingredient that is not vanilla ({@code isVanilla()}: its serializer is not the vanilla one): writes
     * {@code -1}, the serializer's key and the serializer's own form, and answers true; false (nothing written) for any other ingredient. A mod's
     * {@code fromNetwork} casts what {@code Ingredient.fromNetwork} reads back to its own class (PneumaticCraft's {@code FluidIngredient}): sent as its
     * matching items it came back a plain ingredient and the recipe list failed to decode (ATM9 pack run).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean writeLegacy(net.minecraft.network.FriendlyByteBuf buffer, net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (ingredient == null) return false;
        AbstractIngredient.Bridge bridge = ingredient.getCustomIngredient() instanceof AbstractIngredient.Bridge b ? b : null;
        net.minecraft.world.item.crafting.Ingredient owner = bridge != null && bridge.owner() != null ? bridge.owner() : ingredient;
        IIngredientSerializer serializer = bridge != null && bridge.serializer != null ? bridge.serializer : serializerOf(owner);
        if (serializer == null || serializer instanceof VanillaIngredientSerializer) return false;
        Identifier key = getID(serializer);
        if (key == null) return false;
        buffer.writeVarInt(-1);
        buffer.writeIdentifier(key);
        serializer.write(buffer, owner);
        return true;
    }

    /** Ingredients whose own {@code toJson} is running ({@link #toLegacyJson}): a subclass calling {@code super.toJson()} must not land in itself again. */
    private static final ThreadLocal<java.util.Set<net.minecraft.world.item.crafting.Ingredient>> WRITING_JSON =
            ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * Forge 1.20.1's {@code Ingredient.toJson()} for an ingredient that is not vanilla (its serializer is not the vanilla one): the subclass's own
     * {@code toJson}, which writes its {@code type} and its own fields; null for any other ingredient (the caller encodes it with the 1.21.1 codec). An
     * ingredient class that extends {@code Ingredient} directly and is built in code (GregTech's sized ingredient in its recipe builder) is not custom on
     * 1.21.1, so the codec saw an empty vanilla ingredient and wrote {@code []}: the recipe it was written into loaded with an empty input and never matched.
     */
    @SuppressWarnings("rawtypes")
    public static JsonElement toLegacyJson(net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (ingredient == null) return null;
        AbstractIngredient.Bridge bridge = ingredient.getCustomIngredient() instanceof AbstractIngredient.Bridge b ? b : null;
        net.minecraft.world.item.crafting.Ingredient owner = bridge != null && bridge.owner() != null ? bridge.owner() : ingredient;
        if (owner.getClass() == net.minecraft.world.item.crafting.Ingredient.class) return null;
        IIngredientSerializer serializer = bridge != null && bridge.serializer != null ? bridge.serializer : serializerOf(owner);
        if (serializer == null || serializer instanceof VanillaIngredientSerializer) return null;
        java.util.Set<net.minecraft.world.item.crafting.Ingredient> active = WRITING_JSON.get();
        if (!active.add(owner)) return null;
        try {
            if (owner instanceof AbstractIngredient a) return a.toJson();
            java.lang.invoke.MethodHandle own = own(owner.getClass(), "toJson", JsonElement.class);
            return own == null ? null : (JsonElement) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, owner);
        } finally {
            active.remove(owner);
        }
    }

    private static final Map<Class<?>, java.util.Optional<java.lang.invoke.MethodHandle>> SERIALIZER_GETTERS = new ConcurrentHashMap<>();

    /**
     * A method without parameters a mod's class has, looked up by itself: a class of which another method names a type of an absent mod keeps this one. Said
     * when the class has it and it cannot be reached either, as the ingredient or condition is then written as one without it.
     */
    static java.lang.invoke.MethodHandle own(Class<?> type, String name, Class<?> answer) {
        var found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, name, java.lang.invoke.MethodType.methodType(answer));
        if (found != null) return found.handle();
        if (org.kylebeep.legacyconnector.util.OwnMethods.declares(type, name)) com.mojang.logging.LogUtils.getLogger().warn("{}.{}() cannot be called", type.getName(), name);
        return null;
    }

    /**
     * The 1.20.1 {@code getSerializer()} of an ingredient class (declared on {@code Ingredient} in 1.20.1, so subclasses that extend it directly have it). A
     * class that does not declare one gets {@code Ingredient}'s own, put back with what mods' injections into it answer (a library's ingredient classes).
     */
    static IIngredientSerializer<?> serializerOf(net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (ingredient instanceof AbstractIngredient a) return a.getSerializer();
        if (ingredient.getClass() == net.minecraft.world.item.crafting.Ingredient.class) return null;
        java.lang.invoke.MethodHandle m = SERIALIZER_GETTERS.computeIfAbsent(ingredient.getClass(),
                c -> java.util.Optional.ofNullable(own(c, "getSerializer", IIngredientSerializer.class))).orElse(null);
        if (m == null) {
            return org.kylebeep.legacyconnector.v1_20_1.LegacyQueries1201.ingredientSerializer(ingredient) instanceof IIngredientSerializer<?> s ? s : null;
        }
        try {
            return (IIngredientSerializer<?>) org.kylebeep.legacyconnector.util.OwnMethods.invoke(m, ingredient);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code CraftingHelper.getIngredient(type, buffer)}: the network form a serializer wrote, read by the serializer registered under {@code type}
     * ({@code minecraft:item}: the plain form {@link #write} sends).
     */
    public static net.minecraft.world.item.crafting.Ingredient getIngredient(Identifier type, net.minecraft.network.FriendlyByteBuf buffer) {
        IIngredientSerializer<?> serializer = INGREDIENTS.get(type);
        if (serializer == null || serializer instanceof VanillaIngredientSerializer) {
            if (VANILLA.equals(type)) return org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.ingredientFromNetwork(buffer);
            throw new IllegalArgumentException("Can not deserialize unknown Ingredient type: " + type);
        }
        return serializer.parse(buffer);
    }

    /** The 1.20.1 serializer a mod registered under {@code key}, or null (layer use: {@code MiscCompat.ingredientFromJson}). */
    public static IIngredientSerializer<?> mcc$serializer(Identifier key) {
        return key == null ? null : INGREDIENTS.get(key);
    }

    public static Identifier getID(IIngredientSerializer<?> serializer) {
        // Forge's nested Serializer of its own ingredient (PartialNBTIngredient.Serializer.INSTANCE): the id of the serializer it answers through
        if (serializer instanceof ForwardingIngredientSerializer<?> f) serializer = f.delegate();
        for (var e : INGREDIENTS.entrySet()) if (e.getValue() == serializer) return e.getKey();
        return null;
    }

    private static final Map<Identifier, com.mojang.serialization.MapCodec<? extends ICondition>> PENDING_CONDITIONS = new ConcurrentHashMap<>();

    public static <T extends ICondition> IConditionSerializer<T> register(IConditionSerializer<T> serializer) {
        CONDITIONS.put(serializer.getID(), serializer);
        registerConditionCodec(serializer.getID(), conditionCodec(serializer));
        return serializer;
    }

    /** Registers a condition codec under an id now, or when NeoForge opens the condition serializer registry (a library bridge uses it too). */
    public static void registerConditionCodec(Identifier id, com.mojang.serialization.MapCodec<? extends ICondition> codec) {
        try {
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate((net.minecraft.core.Registry) net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS, id, (Object) codec);
            PENDING_CONDITIONS.remove(id);
        } catch (RuntimeException e) {
            PENDING_CONDITIONS.put(id, codec); // the registry is not open yet; the layer's register event retries
        }
    }

    /** Called when NeoForge opens the condition serializer registry: serializers a mod registered earlier than that. */
    public static void flushConditions(java.util.function.BiConsumer<Identifier, com.mojang.serialization.MapCodec<? extends ICondition>> sink) {
        flush(PENDING_CONDITIONS, net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS::containsKey, sink);
    }

    /** The MapCodec of a 1.20.1 condition serializer: the JSON members of the condition object go through {@code read}/{@code write}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static com.mojang.serialization.MapCodec<? extends ICondition> conditionCodec(IConditionSerializer serializer) {
        return new com.mojang.serialization.MapCodec<ICondition>() {
            @Override
            public <U> java.util.stream.Stream<U> keys(com.mojang.serialization.DynamicOps<U> ops) {
                return java.util.stream.Stream.empty();
            }

            @Override
            public <U> com.mojang.serialization.DataResult<ICondition> decode(com.mojang.serialization.DynamicOps<U> ops, com.mojang.serialization.MapLike<U> input) {
                try {
                    JsonObject json = new JsonObject();
                    input.entries().forEach(p -> {
                        String key = ops.getStringValue(p.getFirst()).result().orElse(null);
                        if (key != null) json.add(key, ops.convertTo(JsonOps.INSTANCE, p.getSecond()));
                    });
                    return com.mojang.serialization.DataResult.success((ICondition) serializer.read(json));
                } catch (RuntimeException e) {
                    return com.mojang.serialization.DataResult.error(() -> "Cannot read condition " + serializer.getID() + ": " + e);
                }
            }

            @Override
            public <U> com.mojang.serialization.RecordBuilder<U> encode(ICondition input, com.mojang.serialization.DynamicOps<U> ops, com.mojang.serialization.RecordBuilder<U> prefix) {
                try {
                    JsonObject json = new JsonObject();
                    serializer.write(json, input);
                    for (var e : json.entrySet()) if (!e.getKey().equals("type")) prefix.add(e.getKey(), JsonOps.INSTANCE.convertTo(ops, e.getValue()));
                } catch (RuntimeException e) {
                    return prefix.withErrorsFrom(com.mojang.serialization.DataResult.error(() -> "Cannot write condition " + serializer.getID() + ": " + e));
                }
                return prefix;
            }
        };
    }

    /** {@code codec()} of a 1.20.1 {@code ICondition} implementation: the codec of the serializer registered under its id. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.serialization.MapCodec conditionCodecOf(Identifier id) {
        IConditionSerializer s = CONDITIONS.get(id);
        if (s == null) throw new IllegalStateException("No condition serializer registered for " + id);
        return conditionCodec(s);
    }

    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> CONDITION_ID = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            return java.util.Optional.ofNullable(own(type, "getID", Identifier.class));
        }
    };

    /**
     * {@code codec()} of a 1.20.1 condition whose class leaves {@code getID()} to its subclasses (an abstract condition base: 1.20.1's {@code ICondition}
     * declared it, 1.21.1's has none, so the class cannot call it by name): the id comes from the condition's own class, as Forge's virtual call did.
     */
    @SuppressWarnings("rawtypes")
    public static com.mojang.serialization.MapCodec conditionCodecOfCondition(Object condition) {
        java.lang.invoke.MethodHandle getId = CONDITION_ID.get(condition.getClass()).orElse(null);
        if (getId == null) throw new IllegalStateException("Condition " + condition.getClass().getName() + " has no getID()");
        Identifier id;
        try {
            id = (Identifier) org.kylebeep.legacyconnector.util.OwnMethods.invoke(getId, condition);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Condition " + condition.getClass().getName() + ": getID() failed", e);
        }
        return conditionCodecOf(id);
    }

    /** {@code getItem(name, disallowsAirInRecipe)}: the item of a recipe's item name; an unknown name (or air, when not allowed) is a syntax error. */
    public static Item getItem(String itemName, boolean disallowsAirInRecipe) {
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(itemName)).orElseThrow(() -> new JsonSyntaxException("Unknown item '" + itemName + "'"));
        if (disallowsAirInRecipe && item == Items.AIR) throw new JsonSyntaxException("Invalid item: " + itemName);
        return item;
    }

    /** A 1.20.1 item stack object: {@code {"item": "ns:id", "count": 2, "nbt": {..} or "{snbt}"}}. */
    public static ItemStack getItemStack(JsonObject json, boolean readNBT) {
        return getItemStack(json, readNBT, false);
    }

    public static ItemStack getItemStack(JsonObject json, boolean readNBT, boolean disallowsAirInRecipe) {
        // the data converter writes the 1.21 stack form ({id, count, components}) for the shaped-recipe shape of a mod's own recipe type: both forms are read
        String itemName = net.minecraft.util.GsonHelper.getAsString(json, json.has("item") ? "item" : "id");
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(itemName)).orElseThrow(() -> new JsonSyntaxException("Unknown item '" + itemName + "'"));
        if (disallowsAirInRecipe && item == Items.AIR) throw new JsonSyntaxException("Invalid item: " + itemName);
        ItemStack stack = new ItemStack(item, net.minecraft.util.GsonHelper.getAsInt(json, "count", 1));
        if (readNBT && json.has("nbt")) ItemStackNbt.setTag(stack, getNBT(json.get("nbt")));
        if (json.has("components")) {
            stack.applyComponents(net.minecraft.core.component.DataComponentPatch.CODEC.parse(JsonOps.INSTANCE, json.get("components")).getOrThrow(JsonSyntaxException::new));
        }
        return stack;
    }

    /** NBT given as an SNBT string or as a JSON object. */
    public static CompoundTag getNBT(JsonElement element) {
        try {
            // Forge parsed a JSON object as SNBT text too: a number without a suffix is an int (through NbtOps it became the smallest type, a
            // byte, and an NBT ingredient or result never matched what the mod stores)
            if (element.isJsonObject()) return TagParser.parseCompoundFully(element.toString());
            return TagParser.parseCompoundFully(net.minecraft.util.GsonHelper.convertToString(element, "nbt"));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new JsonSyntaxException("Invalid NBT Entry: " + e);
        }
    }

    /**
     * 1.20.1 recipes carried {@code conditions}; the data converter writes them as {@code neoforge:conditions}, which this evaluates. Forge's condition
     * type names ({@code forge:mod_loaded}, the {@code conditions} that legacy readers of recipe files see) are read as NeoForge's. A reader that has
     * no context (one it took from a member 1.21.1 dropped) tests against the running data reload's.
     */
    public static boolean processConditions(JsonObject json, String memberName, ICondition.IContext context) {
        String member = json.has(memberName) ? memberName : json.has("neoforge:conditions") ? "neoforge:conditions" : null;
        if (member == null) return true;
        ICondition.IContext ctx = context != null ? context : reloadContextOrEmpty();
        JsonElement conditions = org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.modernConditions(json.get(member).deepCopy());
        // in order, as Forge did: a type of an absent mod behind a mod_loaded that does not hold is never read
        for (JsonElement e : conditions instanceof com.google.gson.JsonArray list ? list : new com.google.gson.JsonArray()) {
            var condition = ICondition.CODEC.parse(JsonOps.INSTANCE, e).result();
            if (condition.isEmpty()) return true;
            if (!condition.get().test(ctx)) return false;
        }
        return true;
    }

    private static ICondition.IContext reloadContextOrEmpty() {
        ICondition.IContext reload = org.kylebeep.legacyconnector.core.event.GuardedReloadListeners.reloadContext();
        return reload != null ? reload : ICondition.IContext.EMPTY;
    }

    public static JsonObject serialize(ICondition condition) {
        return ICondition.CODEC.encodeStart(JsonOps.INSTANCE, condition).result().map(JsonElement::getAsJsonObject).orElseGet(JsonObject::new);
    }

    /** A condition from its JSON object ({"type": ...}). */
    public static ICondition getCondition(JsonObject json) {
        JsonElement modern = org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.modernConditions(json.deepCopy());
        return ICondition.CODEC.parse(JsonOps.INSTANCE, modern).getOrThrow(JsonSyntaxException::new);
    }

    public static boolean processConditions(com.google.gson.JsonArray conditions, ICondition.IContext context) {
        ICondition.IContext ctx = context != null ? context : reloadContextOrEmpty();
        for (JsonElement e : conditions) {
            if (!getCondition(e.getAsJsonObject()).test(ctx)) return false;
        }
        return true;
    }

    public static com.google.gson.JsonArray serialize(ICondition[] conditions) {
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (ICondition c : conditions) array.add(serialize(c));
        return array;
    }

    /** An ingredient from JSON (an item, a tag or an array of them); {@code array} said whether an array was allowed. */
    public static net.minecraft.world.item.crafting.Ingredient getIngredient(JsonElement json, boolean array) {
        if (json == null || json.isJsonNull()) throw new JsonSyntaxException("Json cannot be null");
        // Forge's NBT ingredients are no 1.21.1 type: MiscCompat reads them as data component ingredients
        return org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.parseIngredient(json, net.minecraft.world.item.crafting.Ingredient.CODEC);
    }
}
