package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import java.lang.reflect.InvocationTargetException;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Entity, item and block signature changes of 1.21.1 that need a helper (called by code the loader rewrote, see {@code mc-calls.tsv}). */
public final class EntityCompat {
    private EntityCompat() {}

    // ------------------------------------------------------------------ entities

    /** {@code entity.maxUpStep} (field read): the step height, an attribute since 1.20.5. */
    public static float maxUpStep(Entity entity) {
        return entity.maxUpStep();
    }

    /** Forge's {@code entity.getStepHeight()}. */
    public static float stepHeight(Entity entity) {
        return ForgeStepHeight1201.of(entity);
    }

    /** {@code Entity.setMaxUpStep(float)}: the step height is an attribute of living entities now; other entities keep it in the layer. */
    public static void setMaxUpStep(Entity entity, float height) {
        if (entity instanceof LivingEntity living) {
            var attribute = living.getAttribute(Attributes.STEP_HEIGHT);
            if (attribute != null) org.kylebeep.legacyconnector.core.ModBaseValues.set(attribute, height);
        } else {
            org.kylebeep.legacyconnector.core.LegacyStepHeight.set(entity, height);
        }
    }

    /** {@code LivingEntity.dropExperience()}: 1.21.1 takes the killer, for its enchantments; the rules around it (who hit it, the game rule) are the game's. */
    public static void dropExperience(LivingEntity entity) {
        entity.dropExperience(null);
    }

    /** The killer 1.20.1's {@code super.dropExperience()} did not name. */
    @javax.annotation.Nullable
    public static Entity noKiller() {
        return null;
    }

    /** What 1.20.1's {@code Mob.populateDefaultEquipmentEnchantments} passed as the chance. */
    public static float specialMultiplier(net.minecraft.world.DifficultyInstance difficulty) {
        return difficulty.getSpecialMultiplier();
    }

    /** The random 1.20.1's {@code SpawnerRenderer} and {@code BaseSpawner} passed: the level's. */
    public static net.minecraft.util.RandomSource levelRandom(net.minecraft.world.level.Level level) {
        return level.getRandom();
    }

    /** {@code LivingEntity.getExperienceReward()}. */
    public static int xpReward(LivingEntity entity) {
        return entity.level() instanceof ServerLevel level ? entity.getExperienceReward(level, null) : 0;
    }

    /** {@code Entity.getPassengersRidingOffset()}: where a rider sat (the passenger attachment point replaced it). */
    public static double passengersRidingOffset(Entity entity) {
        return entity instanceof LegacyPassengerOffsetSource source ? source.getPassengersRidingOffset() : superPassengersRidingOffset(entity);
    }

    /** {@code super.getPassengersRidingOffset()} in a mod override: the 1.20.1 default (the override itself must not run again). */
    public static double superPassengersRidingOffset(Entity entity) {
        return entity.getBbHeight() * 0.75D;
    }

    /** {@code arrow.setKnockback(n)} ({@link ArrowKnockback1201}). */
    public static void arrowSetKnockback(AbstractArrow arrow, int knockback) {
        ArrowKnockback1201.set(arrow, knockback);
    }

    /** {@code super.setKnockback(n)} of an arrow's own setter, and a write of the field. */
    public static void arrowStoreKnockback(AbstractArrow arrow, int knockback) {
        ArrowKnockback1201.store(arrow, knockback);
    }

    /** {@code arrow.getKnockback()}. */
    public static int arrowGetKnockback(AbstractArrow arrow) {
        return ArrowKnockback1201.get(arrow);
    }

    public static ItemStack noStack(EntityType<?> type) {
        return ItemStack.EMPTY;
    }

    public static ItemStack nullStack(EntityType<?> type) {
        return null;
    }

    public static boolean hasAttribute(AttributeMap map, Attribute attribute) {
        return map.hasAttribute(HolderCompat.holder(attribute));
    }

    public static int spawnX(LevelData data) {
        return data.getSpawnPos().getX();
    }

    public static int spawnY(LevelData data) {
        return data.getSpawnPos().getY();
    }

    public static int spawnZ(LevelData data) {
        return data.getSpawnPos().getZ();
    }

    public static ImmutableMap<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> stateValues(BlockState state) {
        return ImmutableMap.copyOf(state.getValues());
    }

    /** {@code StateHolder.getValues()} (any state, fluid states too): an {@code ImmutableMap} in 1.20.1. */
    public static ImmutableMap<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> holderValues(
            net.minecraft.world.level.block.state.StateHolder<?, ?> state) {
        return ImmutableMap.copyOf(state.getValues());
    }

    /** A mod's mixin that writes {@code StateHolder.values}: the state keeps its (now final) map, which gets the new content. */
    public static void setHolderValues(net.minecraft.world.level.block.state.StateHolder<?, ?> state,
            ImmutableMap<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> values) {
        java.util.Map<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> own = state.getValues();
        own.keySet().retainAll(values.keySet());
        own.putAll(values);
    }

    public static UUID uuidFromString(String s) {
        return UUID.fromString(s.length() == 32 ? s.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5") : s);
    }

    // ------------------------------------------------------------------ items

    /** The {@code getLevel()} a legacy mod's tier class has. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> TIER_LEVEL = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            org.kylebeep.legacyconnector.util.OwnMethods.Found found = org.kylebeep.legacyconnector.util.OwnMethods.find(type, "getLevel", java.lang.invoke.MethodType.methodType(int.class));
            return found == null ? java.util.Optional.empty() : java.util.Optional.of(found.handle());
        }
    };

    /** The level of a vanilla tier in 1.20.1 or the one a legacy tier answers itself (any number, -1 too); empty for a tier that has none. */
    public static java.util.OptionalInt declaredTierLevel(Tier tier) {
        if (tier instanceof net.minecraft.world.item.Tiers vanilla) {
            return java.util.OptionalInt.of(switch (vanilla) {
                case WOOD, GOLD -> 0;
                case STONE -> 1;
                case IRON -> 2;
                case DIAMOND -> 3;
                case NETHERITE -> 4;
            });
        }
        java.lang.invoke.MethodHandle own = tier == null ? null : TIER_LEVEL.get(tier.getClass()).orElse(null);
        return own == null ? java.util.OptionalInt.empty() : java.util.OptionalInt.of((Integer) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, tier));
    }

    /** {@code Tier.getLevel()}: the mining level; that of a 1.21.1 mod's tier is derived from the tag of blocks the tier cannot drop. */
    public static int tierLevel(Tier tier) {
        java.util.OptionalInt declared = declaredTierLevel(tier);
        if (declared.isPresent()) return declared.getAsInt();
        var tag = tier.getIncorrectBlocksForDrops();
        if (tag.equals(BlockTags.INCORRECT_FOR_WOODEN_TOOL) || tag.equals(BlockTags.INCORRECT_FOR_GOLD_TOOL)) return 0;
        if (tag.equals(BlockTags.INCORRECT_FOR_STONE_TOOL)) return 1;
        if (tag.equals(BlockTags.INCORRECT_FOR_IRON_TOOL)) return 2;
        if (tag.equals(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)) return 3;
        if (tag.equals(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)) return 4;
        return 2;
    }

    /** {@code ItemStack.hurt(int, RandomSource, ServerPlayer)}: damages the stack (Unbreaking spares it, a negative amount mends it), true when it broke. */
    public static boolean stackHurt(ItemStack stack, int amount, RandomSource random, ServerPlayer player) {
        ServerLevel level = player != null ? player.serverLevel() : null;
        if (level == null) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null && server.isSameThread()) level = server.overworld();
        }
        ServerLevel at = level;
        return stackHurt(stack, amount, player,
                worn -> at == null ? worn : WearRandom1201.with(random, () -> net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(at, stack, worn)));
    }

    static boolean stackHurt(ItemStack stack, int amount, ServerPlayer player, java.util.function.IntUnaryOperator enchantments) {
        if (!stack.isDamageableItem()) return false;
        if (amount > 0) {
            amount = enchantments.applyAsInt(amount);
            if (amount <= 0) return false;
        }
        int damage = stack.getDamageValue() + amount;
        if (player != null && amount != 0) net.minecraft.advancements.CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(player, stack, damage);
        stack.setDamageValue(damage);
        return damage >= stack.getMaxDamage();
    }

    /** {@code Item.getDefaultAttributeModifiers(slot)}: the attribute modifiers the item carries in its components for that slot. */
    public static Multimap<Attribute, AttributeModifier> defaultAttributeModifiers(Item item, EquipmentSlot slot) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> out = ImmutableMultimap.builder();
        var fromComponent = item.components().getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS,
                net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        for (var entry : fromComponent.modifiers()) {
            if (entry.slot().test(slot)) out.put(entry.attribute().value(), entry.modifier());
        }
        // An armor item keeps its defense in the item's own default modifiers (ArmorItem.defaultModifiers), not in the prototype components; a mod's
        // super.getDefaultAttributeModifiers(slot) call must see them (Saint's Dragons reads the armor modifier's id from it).
        var own = item.getDefaultAttributeModifiers();
        if (own != fromComponent) {
            for (var entry : own.modifiers()) {
                if (entry.slot().test(slot)) out.put(entry.attribute().value(), entry.modifier());
            }
        }
        return out.build();
    }

    private static final UUID BASE_ATTACK_DAMAGE = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    private static final UUID BASE_ATTACK_SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");

    public static UUID baseAttackDamageUuid() {
        return BASE_ATTACK_DAMAGE;
    }

    public static UUID baseAttackSpeedUuid() {
        return BASE_ATTACK_SPEED;
    }

    public static void readShareTag(Item item, ItemStack stack, CompoundTag tag) {
        ShareTags1201.readShareTag(item, stack, tag);
    }

    public static boolean addBrewingRecipe(Object recipe) {
        return LegacyBrewing.addRecipe(recipe); // replayed into RegisterBrewingRecipesEvent
    }

    // ------------------------------------------------------------------ blocks and fluids

    /** {@code new StairBlock(() -> base.defaultBlockState(), props)}: the base state now, falling back to stone while the base block is not registered yet. */
    public static BlockState stairBase(Supplier<BlockState> base) {
        try {
            BlockState state = base.get();
            if (state != null) return state;
        } catch (RuntimeException e) {
            // base block registered later
        }
        return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
    }

    public static FlowingFluid fluidOf(Supplier<? extends FlowingFluid> fluid) {
        return LiquidBlocks1201.fluidOf(fluid); // a fluid not registered yet (1.18.2: blocks first) is written in later
    }

    public static Fluid bucketFluid(Supplier<? extends Fluid> fluid) {
        return LiquidBlocks1201.bucketFluid(fluid); // Forge asked it when the bucket was used: one not registered yet is written in later
    }

    /**
     * The effect of a {@code FlowerBlock}: a registry object is already a holder and stays lazy. A plain supplier may still answer null here (blocks are
     * registered before effects, and Forge 1.20.1 asked it only when a stew was made): that one is asked again at each use.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Holder<MobEffect> effectHolder(Supplier<MobEffect> effect) {
        if (effect instanceof Holder holder) return holder;
        // not asked while the mod's effect event is still to come (a memoizing supplier would keep the null)
        if (org.kylebeep.legacyconnector.v1_18_2.Registry1182.legacyEventPending(net.minecraft.core.registries.Registries.MOB_EFFECT)) {
            return new LateHolder<>(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT, effect);
        }
        MobEffect now = effect.get();
        return now == null ? new LateHolder<>(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT, effect) : HolderCompat.holder(now);
    }

    // ------------------------------------------------------------------ attributes that moved from NeoForge to vanilla

    private static DeferredHolder<Attribute, Attribute> attribute(Holder<Attribute> holder) {
        return DeferredHolder.create(Registries.ATTRIBUTE, holder.unwrapKey().orElseThrow().location());
    }

    public static DeferredHolder<Attribute, Attribute> blockReach() {
        return attribute(Attributes.BLOCK_INTERACTION_RANGE);
    }

    public static DeferredHolder<Attribute, Attribute> entityReach() {
        return attribute(Attributes.ENTITY_INTERACTION_RANGE);
    }

    public static DeferredHolder<Attribute, Attribute> entityGravity() {
        return attribute(Attributes.GRAVITY);
    }

    /** Forge's own attribute ({@link StepHeightAddition1201}): 0 and added to the step height, which the game's is the whole of. */
    public static DeferredHolder<Attribute, Attribute> stepHeightAddition() {
        return StepHeightAddition1201.holder();
    }

    public static DeferredHolder<Attribute, Attribute> nametagDistance() {
        return attribute(net.neoforged.neoforge.common.NeoForgeMod.NAMETAG_DISTANCE);
    }

    public static DeferredHolder<Attribute, Attribute> swimSpeed() {
        return attribute(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED);
    }

    private static java.lang.reflect.Method spawnRegister;

    static void ignoreDuplicateSpawnPlacement(InvocationTargetException e) {
        Throwable cause = e.getCause();
        // Keep the native rule if another registration wins the check below. NeoForge's
        // register method uses Map.put before throwing, so this is only a race fallback.
        if (cause instanceof IllegalStateException && cause.getMessage() != null
                && cause.getMessage().startsWith("Duplicate registration for type ")) return;
        throw new IllegalStateException("SpawnPlacements.register failed", cause);
    }

    /** {@code SpawnPlacements.register(..)}: private in 1.21.1 (NeoForge's {@code RegisterSpawnPlacementsEvent} is the public way); called through reflection. */
    public static <T extends net.minecraft.world.entity.Mob> void registerSpawnPlacement(EntityType<T> type, net.minecraft.world.entity.SpawnPlacementType placement,
            net.minecraft.world.level.levelgen.Heightmap.Types heightmap, net.minecraft.world.entity.SpawnPlacements.SpawnPredicate<T> predicate) {
        try {
            if (spawnRegister == null) {
                spawnRegister = net.minecraft.world.entity.SpawnPlacements.class.getDeclaredMethod("register", EntityType.class,
                        net.minecraft.world.entity.SpawnPlacementType.class, net.minecraft.world.level.levelgen.Heightmap.Types.class,
                        net.minecraft.world.entity.SpawnPlacements.SpawnPredicate.class);
                spawnRegister.setAccessible(true);
            }
            // NeoForge's register method replaces the existing map entry before it
            // throws for a duplicate. Do not invoke it when the legacy rule is already
            // present; preserving the first rule is the old API's effective behavior.
            if (!net.minecraft.world.entity.SpawnPlacements.hasPlacement(type)) {
                spawnRegister.invoke(null, type, placement, heightmap, predicate);
            }
        } catch (InvocationTargetException e) {
            ignoreDuplicateSpawnPlacement(e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SpawnPlacements.register failed", e);
        }
    }

    /** The map codec behind a record codec (1.21.1's {@code IGlobalLootModifier.codec()} is a {@code MapCodec}). */
    public static com.mojang.serialization.MapCodec<?> toMapCodec(com.mojang.serialization.Codec<?> codec) {
        if (codec instanceof com.mojang.serialization.MapCodec.MapCodecCodec<?> m) return m.codec();
        // the same map codec for the same codec: a registry finds a type by its map codec, so the registration and a later codec() must agree
        synchronized (FIELD_CODECS) {
            return FIELD_CODECS.computeIfAbsent(codec, EntityCompat::valueCodec);
        }
    }

    /**
     * A codec that is no record's, as 1.20.1's type dispatch read it: the fields under {@code value}. The data converter puts the fields of the game's own
     * number providers next to the type, as 1.21.1 reads those, and a mod may have a provider of its own under one of their ids (an int provider
     * {@code minecraft:trapezoid}, where the game has a float provider of that name). So without a {@code value} the fields are read from the object itself.
     */
    private static <A> com.mojang.serialization.MapCodec<A> valueCodec(com.mojang.serialization.Codec<A> codec) {
        com.mojang.serialization.MapCodec<A> nested = codec.fieldOf("value");
        return new com.mojang.serialization.MapCodec<A>() {
            @Override
            public <T> java.util.stream.Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops) {
                return nested.keys(ops);
            }

            @Override
            public <T> com.mojang.serialization.DataResult<A> decode(com.mojang.serialization.DynamicOps<T> ops, com.mojang.serialization.MapLike<T> input) {
                return input.get("value") != null ? nested.decode(ops, input) : codec.parse(ops, ops.createMap(input.entries()));
            }

            @Override
            public <T> com.mojang.serialization.RecordBuilder<T> encode(A value, com.mojang.serialization.DynamicOps<T> ops,
                    com.mojang.serialization.RecordBuilder<T> prefix) {
                return nested.encode(value, ops, prefix);
            }

            @Override
            public String toString() {
                return nested.toString();
            }
        };
    }

    private static final java.util.Map<com.mojang.serialization.Codec<?>, com.mojang.serialization.MapCodec<?>> FIELD_CODECS = new java.util.WeakHashMap<>();

    /**
     * A 1.20.1 {@code () -> CODEC} lambda for a type interface (StructureType, PlacementModifierType, ...) whose {@code codec()} is a {@code MapCodec} now:
     * a proxy of that interface converting the supplied codec on each call.
     */
    public static Object codecTypeLambda(Class<?> type, java.util.function.Supplier<?> codec) {
        return java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            if (method.getName().equals("codec") && method.getParameterCount() == 0) return toMapCodec((com.mojang.serialization.Codec<?>) codec.get());
            if (method.getName().equals("toString")) return type.getSimpleName() + "$LegacyLambda";
            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            if (method.getName().equals("equals")) return proxy == args[0];
            throw new UnsupportedOperationException(method.getName());
        });
    }

    /**
     * 1.20.1 {@code LivingEntity.getEquipmentSlotForItem(stack)}, a static method then (1.20.5 made it an instance method of the entity, which a static
     * call failed to link to: IncompatibleClassChangeError). Forge 1.20.1's order: the stack's own slot, then the item's {@code Equipable} slot, else
     * the main hand.
     */
    public static net.minecraft.world.entity.EquipmentSlot equipmentSlotForItem(net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.entity.EquipmentSlot slot = stack.getEquipmentSlot();
        if (slot != null) return slot;
        net.minecraft.world.item.Equipable equipable = net.minecraft.world.item.Equipable.get(stack);
        return equipable != null ? Round6Compat.legacyEquipmentSlot(equipable) : net.minecraft.world.entity.EquipmentSlot.MAINHAND;
    }

    /**
     * 1.20.1 {@code BiomeSource.codec()} / {@code ChunkGenerator.codec()} answered a {@code Codec}; 1.20.5 made them {@code MapCodec}. A mod calling the old
     * form (a mixin's {@code @Invoker}, which then stands in for it) gets the map codec as a codec. The methods are protected and overridden as protected,
     * so they are reached by reflection (an access transformer would break the subclasses).
     */
    public static com.mojang.serialization.Codec<?> biomeSourceCodec(net.minecraft.world.level.biome.BiomeSource source) {
        return codecOf(mapCodecOf(BIOME_SOURCE_CODEC, source));
    }

    public static com.mojang.serialization.Codec<?> chunkGeneratorCodec(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return codecOf(mapCodecOf(CHUNK_GENERATOR_CODEC, generator));
    }

    /**
     * One codec per map codec, remembered both ways: a mod looks the codec up in the registry that held codecs in 1.20.1 ({@code BIOME_SOURCE},
     * {@code CHUNK_GENERATOR}; map codecs in 1.21.1) and gets the map codec's key (MappedRegistryCodecKeyMixin).
     */
    private static final java.util.Map<com.mojang.serialization.MapCodec<?>, com.mojang.serialization.Codec<?>> CODECS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<com.mojang.serialization.Codec<?>, com.mojang.serialization.MapCodec<?>> MAP_CODECS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@code (Codec) SERIALIZER.get()}: registries that held codecs in 1.20.1 hold map codecs in 1.21.1, so a mod's own {@code codec()} (biome modifiers)
     * failed on the cast as soon as something wrote the object. The map codec as a codec; {@link #toMapCodec} leads back to the registered one.
     */
    public static com.mojang.serialization.Codec<?> asCodec(Object value) {
        return value instanceof com.mojang.serialization.MapCodec<?> m ? codecOf(m) : (com.mojang.serialization.Codec<?>) value;
    }

    private static com.mojang.serialization.Codec<?> codecOf(com.mojang.serialization.MapCodec<?> mapCodec) {
        return CODECS.computeIfAbsent(mapCodec, m -> {
            com.mojang.serialization.Codec<?> codec = m.codec();
            MAP_CODECS.put(codec, m);
            return codec;
        });
    }

    /** The map codec a codec of {@link #biomeSourceCodec} / {@link #chunkGeneratorCodec} stands for, or null. */
    public static Object mapCodecFor(Object codec) {
        return codec instanceof com.mojang.serialization.Codec<?> c ? MAP_CODECS.get(c) : null;
    }

    private static com.mojang.serialization.MapCodec<?> mapCodecOf(java.lang.reflect.Method codec, Object on) {
        try {
            return (com.mojang.serialization.MapCodec<?>) codec.invoke(on);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    private static final java.lang.reflect.Method BIOME_SOURCE_CODEC = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(
            net.minecraft.world.level.biome.BiomeSource.class, "codec");
    private static final java.lang.reflect.Method CHUNK_GENERATOR_CODEC = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(
            net.minecraft.world.level.chunk.ChunkGenerator.class, "codec");
}
