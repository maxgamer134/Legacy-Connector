package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blueprint 7 (1.20.1) to Blueprint 8 (1.21.1), the library most Abnormals mods and their add-ons build on. Blueprint is bridged (its 1.21.1 build is
 * loaded, wiki Bridges): the 1.20.1 classes it dropped are stood in for here ({@code lib-classes.tsv}), and the calls whose shape changed go through the
 * helpers here ({@code lib-calls.tsv}). Nothing here names a Blueprint type: the classes that stayed are reached through the call rows and, for the tracked
 * data builder, through reflection.
 */
public final class BlueprintCompat {
    private BlueprintCompat() {}

    // ------------------------------------------------------------------ registry helpers

    /**
     * The item register a {@code ItemSubRegistryHelper} subclass hands to its super constructor: in 1.20.1 any {@code DeferredRegister}, in 1.21.1 a
     * {@code DeferredRegister.Items}. Mods pass the parent's own item register, which is one.
     */
    public static DeferredRegister.Items itemRegister(DeferredRegister<?> register) {
        if (register instanceof DeferredRegister.Items items) return items;
        throw new IllegalArgumentException("An item sub-registry helper was given a register of " + (register == null ? "nothing" : register.getRegistryName())
                + "; Blueprint 8 needs the item register (DeferredRegister.Items)");
    }

    /** The registry key of a Forge registry: Blueprint 8 keys its sub-registry helpers ({@code putSubHelper}, {@code getSubHelper}) by key. */
    public static ResourceKey<?> registryKey(legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> registry) {
        return registry.getRegistryKey();
    }

    /**
     * {@code DataUtil.addParrotFood(items...)} of 1.20.1 (gone in Blueprint 8, parrot food is the {@code minecraft:parrot_food} item tag in 1.21.1): the
     * items join the layer's parrot food set ({@link AnimalFood1201#parrotTame}, with the same approximation as a mod writing {@code Parrot.TAME_FOOD}).
     */
    public static void addParrotFood(Item... items) {
        if (items == null) return;
        for (Item item : items) if (item != null) AnimalFood1201.parrotTame().add(item);
    }

    /**
     * {@code DataUtil.registerParrotImitation(type, sound)} of 1.20.1 (gone in Blueprint 8): the parrot imitates mobs of {@code type} with {@code sound}.
     * 1.21.1 still keeps that table in {@code Parrot.MOB_SOUND_MAP}, a package-private mutable map, reached reflectively as Blueprint 7 did.
     */
    @SuppressWarnings("unchecked")
    public static synchronized void registerParrotImitation(net.minecraft.world.entity.EntityType<?> type, SoundEvent sound) {
        if (type == null || sound == null) return;
        try {
            Field f = net.minecraft.world.entity.animal.parrot.Parrot.class.getDeclaredField("MOB_SOUND_MAP");
            f.setAccessible(true);
            ((Map<net.minecraft.world.entity.EntityType<?>, SoundEvent>) f.get(null)).put(type, sound);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("Could not register the parrot imitation of " + type, e);
        }
    }

    /**
     * {@code DataUtil.registerConfigCondition(modId, configObjects...)} of 1.20.1 (gone in Blueprint 8): collects the {@code @ConfigKey} values of the config
     * objects, registers the recipe condition {@code <modId>:config} and answers the loot condition type mods register under that name. Blueprint 8 has the
     * pieces (its {@code getConfigValues}, the condition codec and {@code ConfigLootCondition.ConfigSerializer.asType}); they are reached reflectively, the
     * layer does not compile against the library.
     */
    public static LootItemConditionType registerConfigCondition(String modId, Object... configObjects) {
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            Class<?> dataUtil = Class.forName("com.teamabnormals.blueprint.core.util.DataUtil", true, cl);
            Map<?, ?> values = (Map<?, ?>) dataUtil.getMethod("getConfigValues", Object[].class).invoke(null, (Object) configObjects);
            Object codec = Class.forName("com.teamabnormals.blueprint.core.api.conditions.ConfigValueCondition$Serializer", true, cl)
                    .getConstructor(Map.class).newInstance(values);
            legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.registerConditionCodec(
                    Identifier.fromNamespaceAndPath(modId, "config"), (MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>) codec);
            return (LootItemConditionType) Class.forName("com.teamabnormals.blueprint.core.api.conditions.loot.ConfigLootCondition$ConfigSerializer", true, cl)
                    .getMethod("asType", Map.class).invoke(null, values);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Blueprint's config condition of " + modId + " could not be created (Blueprint 8 changed?)", e);
        }
    }

    /**
     * The registry name the two-argument {@code createTrappedChestBlock(name, properties)} of 1.20.1 gave the block ({@code <name>_trapped_chest}). The 1.21.1
     * method of the same shape names it {@code trapped_<name>_chest} (what {@code createTrappedChestBlockNamed} did), so the call goes to the three-argument
     * form with the old name: the mod's recipes, loot tables and tags keep matching.
     */
    public static String trappedChestName(String name) {
        return name + "_trapped_chest";
    }

    // ------------------------------------------------------------------ tracked data

    /** {@code IDataProcessor}: writes a value to a compound and reads it back. Blueprint 8 builds tracked data from a {@code StreamCodec} and a {@code MapCodec}. */
    public interface DataProcessor<T> {
        CompoundTag write(T value);

        T read(CompoundTag tag);
    }

    /** {@code DataProcessors}: the 1.20.1 processors, with the same compound keys. */
    public static final class DataProcessors {
        private DataProcessors() {}

        public static final DataProcessor<Boolean> BOOLEAN = of("Boolean", (t, k, v) -> t.putBoolean(k, v), CompoundTag::getBoolean);
        public static final DataProcessor<Byte> BYTE = of("Byte", (t, k, v) -> t.putByte(k, v), CompoundTag::getByte);
        public static final DataProcessor<Short> SHORT = of("Short", (t, k, v) -> t.putShort(k, v), CompoundTag::getShort);
        public static final DataProcessor<Integer> INT = of("Integer", (t, k, v) -> t.putInt(k, v), CompoundTag::getInt);
        public static final DataProcessor<Long> LONG = of("Long", (t, k, v) -> t.putLong(k, v), CompoundTag::getLong);
        public static final DataProcessor<Float> FLOAT = of("Float", (t, k, v) -> t.putFloat(k, v), CompoundTag::getFloat);
        public static final DataProcessor<Double> DOUBLE = of("Double", (t, k, v) -> t.putDouble(k, v), CompoundTag::getDouble);
        public static final DataProcessor<String> STRING = of("String", (t, k, v) -> t.putString(k, v), CompoundTag::getString);
        public static final DataProcessor<BlockPos> POS = of("Pos", (t, k, v) -> t.putLong(k, v.asLong()), (t, k) -> BlockPos.of(t.getLongOr(k, 0L)));
        public static final DataProcessor<java.util.UUID> UUID = of("UUID", (t, k, v) -> org.kylebeep.legacyconnector.core.OldNbt.putUuid(t, k, v), CompoundTag::getUUID);
        public static final DataProcessor<CompoundTag> COMPOUND = new DataProcessor<>() {
            @Override
            public CompoundTag write(CompoundTag value) {
                return value;
            }

            @Override
            public CompoundTag read(CompoundTag tag) {
                return tag;
            }
        };
        /** Item stacks need the registries in 1.21.1: those of the running game. */
        public static final DataProcessor<ItemStack> STACK = new DataProcessor<>() {
            @Override
            public CompoundTag write(ItemStack value) {
                return value.isEmpty() ? new CompoundTag() : (CompoundTag) org.kylebeep.legacyconnector.core.OldStacks.save(value, MigrateContext.provider(), new CompoundTag());
            }

            @Override
            public ItemStack read(CompoundTag tag) {
                return org.kylebeep.legacyconnector.core.OldStacks.parseOptional(MigrateContext.provider(), tag);
            }
        };
        public static final DataProcessor<Identifier> RESOURCE_LOCATION = of("ResourceLocation", (t, k, v) -> t.putString(k, v.toString()),
                (t, k) -> Identifier.parse(t.getStringOr(k, "")));

        interface Put<T> {
            void put(CompoundTag tag, String key, T value);
        }

        interface Get<T> {
            T get(CompoundTag tag, String key);
        }

        private static <T> DataProcessor<T> of(String key, Put<T> put, Get<T> get) {
            return new DataProcessor<>() {
                @Override
                public CompoundTag write(T value) {
                    CompoundTag tag = new CompoundTag();
                    put.put(tag, key, value);
                    return tag;
                }

                @Override
                public T read(CompoundTag tag) {
                    return get.get(tag, key);
                }
            };
        }
    }

    /** The stream codec of a processor (a compound on the wire); it keeps the processor so {@link #savingCodec} can find it again. */
    static final class ProcessorStreamCodec<T> implements StreamCodec<ByteBuf, T> {
        final DataProcessor<T> processor;

        ProcessorStreamCodec(DataProcessor<T> processor) {
            this.processor = processor;
        }

        @Override
        public T decode(ByteBuf buf) {
            return processor.read(ByteBufCodecs.COMPOUND_TAG.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, T value) {
            ByteBufCodecs.COMPOUND_TAG.encode(buf, processor.write(value));
        }
    }

    /** {@code TrackedData.Builder.create(IDataProcessor, Supplier)}: Blueprint 8 takes a stream codec where the processor was. */
    public static StreamCodec<ByteBuf, ?> streamCodec(DataProcessor<?> processor) {
        if (processor == null) throw new NullPointerException("tracked data processor");
        return new ProcessorStreamCodec<>(processor);
    }

    private static volatile Field builderCodec;

    /**
     * {@code TrackedData.Builder.enableSaving()}: Blueprint 8 wants the map codec the value is saved with. The builder was made from a processor
     * ({@link #streamCodec}), whose compound becomes the saved value. The processor is read back from the builder's stream codec field.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static MapCodec savingCodec(Object builder) {
        Object codec = streamCodecOf(builder);
        if (!(codec instanceof ProcessorStreamCodec<?> p))
            throw new IllegalStateException("enableSaving() on tracked data that was not built from a 1.20.1 data processor (" + builder.getClass().getName() + ")");
        DataProcessor processor = p.processor;
        return CompoundTag.CODEC.xmap(processor::read, processor::write).fieldOf("Value");
    }

    private static Object streamCodecOf(Object builder) {
        Field f = builderCodec;
        if (f == null || f.getDeclaringClass() != builder.getClass()) {
            f = null;
            for (Class<?> c = builder.getClass(); c != null && f == null; c = c.getSuperclass()) {
                for (Field each : c.getDeclaredFields()) {
                    if (StreamCodec.class.isAssignableFrom(each.getType()) && !java.lang.reflect.Modifier.isStatic(each.getModifiers())) {
                        f = each;
                        break;
                    }
                }
            }
            if (f == null) throw new IllegalStateException("No stream codec field in " + builder.getClass().getName());
            f.setAccessible(true);
            builderCodec = f;
        }
        try {
            return f.get(builder);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read the stream codec of " + builder.getClass().getName(), e);
        }
    }

    // ------------------------------------------------------------------ dropped classes

    /** {@code EmptyTrigger}: an advancement trigger without conditions, fired by the mod's code. */
    public static class EmptyTrigger extends LegacySimpleCriterionTrigger<EmptyTrigger.Instance> {
        private final Identifier id;

        public EmptyTrigger(Identifier id) {
            this.id = id;
        }

        @Override
        public Identifier getId() {
            return id;
        }

        public void trigger(ServerPlayer player) {
            trigger(player, instance -> true);
        }

        public Instance createInstance() {
            return new Instance(id);
        }

        @Override
        protected Instance createInstance(JsonObject json, ContextAwarePredicate player, LegacyDeserializationContext context) {
            return new Instance(id, player);
        }

        public static class Instance extends LegacyCriterionInstance {
            public Instance(Identifier id) {
                this(id, null);
            }

            Instance(Identifier id, ContextAwarePredicate player) {
                super(id, player);
            }
        }
    }

    /**
     * {@code BlueprintCauldronInteraction}: a named cauldron interaction map, so other mods can add an item's behaviour to every cauldron kind. The vanilla
     * kinds wrap vanilla's maps, a mod's kind the map it registers.
     */
    public static final class CauldronInteraction {
        private static final Set<CauldronInteraction> VALUES = new LinkedHashSet<>();

        public static final CauldronInteraction EMPTY = register(Identifier.withDefaultNamespace("empty"), net.minecraft.core.cauldron.CauldronInteraction.EMPTY.map());
        public static final CauldronInteraction WATER = register(Identifier.withDefaultNamespace("water"), net.minecraft.core.cauldron.CauldronInteraction.WATER.map());
        public static final CauldronInteraction LAVA = register(Identifier.withDefaultNamespace("lava"), net.minecraft.core.cauldron.CauldronInteraction.LAVA.map());
        public static final CauldronInteraction POWDER_SNOW = register(Identifier.withDefaultNamespace("powder_snow"),
                net.minecraft.core.cauldron.CauldronInteraction.POWDER_SNOW.map());

        private final Identifier name;
        private final Map<Item, net.minecraft.core.cauldron.CauldronInteraction> map;

        public CauldronInteraction(Identifier name, Map<Item, net.minecraft.core.cauldron.CauldronInteraction> map) {
            this.name = name;
            this.map = map;
        }

        public Identifier name() {
            return name;
        }

        public Map<Item, net.minecraft.core.cauldron.CauldronInteraction> map() {
            return map;
        }

        public static synchronized CauldronInteraction register(CauldronInteraction type) {
            VALUES.add(type);
            return type;
        }

        public static CauldronInteraction register(Identifier name, Map<Item, net.minecraft.core.cauldron.CauldronInteraction> map) {
            return register(new CauldronInteraction(name, map));
        }

        /** Adds the item's interaction to every kind registered so far. */
        public static void addMoreDefaultInteractions(Item item, net.minecraft.core.cauldron.CauldronInteraction interaction) {
            for (CauldronInteraction type : values()) type.map().put(item, interaction);
        }

        public static synchronized ImmutableList<CauldronInteraction> values() {
            return ImmutableList.copyOf(VALUES);
        }

        public static CauldronInteraction getTypeFromLocation(Identifier name) {
            for (CauldronInteraction type : values()) if (type.name().equals(name)) return type;
            return null;
        }
    }

    /** {@code BlueprintArmorMaterial}: an armour material from its numbers (1.21.1 builds the registered material from it, {@link ArmorCompat}). */
    public static class ArmorMaterial implements LegacyArmorMaterial {
        private static final int[] HEALTH_PER_SLOT = {13, 15, 16, 11};
        private final Identifier name;
        private final int durabilityMultiplier;
        private final int[] slotProtections;
        private final int enchantability;
        private final Supplier<SoundEvent> soundEvent;
        private final float toughness;
        private final float knockbackResistance;
        private final Supplier<Ingredient> repairMaterial;

        public ArmorMaterial(Identifier name, int durabilityMultiplier, int[] slotProtections, int enchantability, Supplier<SoundEvent> soundEvent,
                             float toughness, float knockbackResistance, Supplier<Ingredient> repairMaterial) {
            this.name = name;
            this.durabilityMultiplier = durabilityMultiplier;
            this.slotProtections = slotProtections;
            this.enchantability = enchantability;
            this.soundEvent = soundEvent;
            this.toughness = toughness;
            this.knockbackResistance = knockbackResistance;
            this.repairMaterial = repairMaterial;
        }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return HEALTH_PER_SLOT[type.getSlot().getIndex()] * durabilityMultiplier;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return slotProtections[type.getSlot().getIndex()];
        }

        @Override
        public int getEnchantmentValue() {
            return enchantability;
        }

        @Override
        public SoundEvent getEquipSound() {
            return soundEvent.get();
        }

        @Override
        public Ingredient getRepairIngredient() {
            return repairMaterial.get();
        }

        @Override
        public String getName() {
            return name.toString();
        }

        @Override
        public float getToughness() {
            return toughness;
        }

        @Override
        public float getKnockbackResistance() {
            return knockbackResistance;
        }
    }

    /**
     * {@code BEWLRBlockItem}: a block item drawn by a block entity without level renderer (chests, skulls). The renderer is made on the client, the first
     * time the item is drawn ({@link BlueprintClientCompat#bewlrExtensions}); NeoForge 1.21.1 still asks the item's {@code initializeClient} for it.
     */
    public static class BewlrBlockItem extends BlockItem {
        private final Supplier<Callable<LazyBEWLR>> bewlr;

        public BewlrBlockItem(Block block, Item.Properties properties, Supplier<Callable<LazyBEWLR>> bewlr) {
            super(block, properties);
            this.bewlr = bewlr;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes", "deprecation"})
        public void initializeClient(java.util.function.Consumer consumer) {
            consumer.accept(BlueprintClientCompat.bewlrExtensions(bewlr));
        }

        /** {@code BEWLRBlockItem.LazyBEWLR}: makes the renderer from the dispatcher and the entity models, once. Typed loosely: the types are client classes. */
        public static final class LazyBEWLR {
            private final BiFunction<Object, Object, Object> cacheFunction;
            private Object value;

            @SuppressWarnings("unchecked")
            public LazyBEWLR(BiFunction<?, ?, ?> cacheFunction) {
                this.cacheFunction = (BiFunction<Object, Object, Object>) cacheFunction;
            }

            public synchronized Object cache(Object dispatcher, Object models) {
                if (value == null) value = cacheFunction.apply(dispatcher, models);
                return value;
            }
        }
    }

    /**
     * {@code BlockSubRegistryHelper.createBlockWithBEWLR(name, block, bewlr)}: the 1.20.1 build took a supplier of a {@code Callable<LazyBEWLR>}, the 1.21.1
     * build takes a supplier of its {@code MemoizedBEWLR.Factory} (made only on the client). The factory asks the mod's lazy renderer, which makes it once.
     */
    public static Supplier<Object> bewlrFactory(Supplier<Callable<BewlrBlockItem.LazyBEWLR>> legacy) {
        return () -> {
            try {
                Class<?> factory = Class.forName("com.teamabnormals.blueprint.client.MemoizedBEWLR$Factory", true, BlueprintCompat.class.getClassLoader());
                BewlrBlockItem.LazyBEWLR lazy = legacy.get().call();
                return java.lang.reflect.Proxy.newProxyInstance(factory.getClassLoader(), new Class<?>[] {factory}, (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "legacy BEWLR factory";
                        };
                    }
                    return lazy.cache(args[0], args[1]);
                });
            } catch (Exception e) {
                throw new IllegalStateException("Legacy Connector: could not make the block entity item renderer factory", e);
            }
        };
    }

    /**
     * {@code CreativeModeTabContentsPopulator.Entry.addItemsAlphabetically(predicate, items)}: the 1.21.1 build also takes a pattern it removes from the
     * item names before sorting them; the 1.20.1 one sorted the plain names, which a pattern that matches nothing keeps.
     */
    public static String plainNameSort(java.util.function.Predicate<?> predicate) {
        return "(?!)";
    }
}
