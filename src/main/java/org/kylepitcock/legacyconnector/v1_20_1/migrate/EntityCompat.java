package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import java.lang.reflect.InvocationTargetException;
import java.util.UUID;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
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
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Entity, item and block signature changes of 1.21.1 that need a helper (called by code the loader rewrote, see {@code mc-calls.tsv}). */
public final class EntityCompat {
    private EntityCompat() {}

    // ------------------------------------------------------------------ entities

    /** {@code entity.maxUpStep} (field read): the step height, an attribute since 1.20.5. */
    public static float maxUpStep(Entity entity) {
        return entity.maxUpStep();
    }

    /** {@code Entity.setMaxUpStep(float)}: the step height is an attribute of living entities now. */
    public static void setMaxUpStep(Entity entity, float height) {
        if (entity instanceof LivingEntity living) {
            var attribute = living.getAttribute(Attributes.STEP_HEIGHT);
            if (attribute != null) attribute.setBaseValue(height);
        }
    }

    /** {@code LivingEntity.dropExperience()}: the orbs a death drops. */
    public static void dropExperience(LivingEntity entity) {
        if (entity.level() instanceof ServerLevel level) ExperienceOrb.award(level, entity.position(), entity.getExperienceReward(level, null));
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

    /**
     * 1.20.1 arrows carried their own knockback strength (Punch, or a mod's value); 1.21.1 takes it from the weapon's enchantments. A mod
     * that sets it and reads it back in its own hit code ({@code getKnockback()}) keeps its value here, per arrow (identity keys: entity
     * equality is by id, shared by the client and server twins).
     */
    private static final java.util.Map<AbstractArrow, Integer> ARROW_KNOCKBACK = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    public static void arrowSetKnockback(AbstractArrow arrow, int knockback) {
        if (arrow == null) return;
        if (knockback == 0) ARROW_KNOCKBACK.remove(arrow);
        else ARROW_KNOCKBACK.put(arrow, knockback);
    }

    /** {@code AbstractArrow.getKnockback()}: what the mod set (0 when it never did). */
    public static int arrowGetKnockback(AbstractArrow arrow) {
        if (arrow == null) return 0;
        Integer k = ARROW_KNOCKBACK.get(arrow);
        return k == null ? 0 : k;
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

    public static UUID uuidFromString(String s) {
        return UUID.fromString(s.length() == 32 ? s.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5") : s);
    }

    // ------------------------------------------------------------------ items

    /** {@code Tier.getLevel()}: the mining level, derived from the tag of blocks the tier cannot drop. */
    public static int tierLevel(Tier tier) {
        var tag = tier.getIncorrectBlocksForDrops();
        if (tag.equals(BlockTags.INCORRECT_FOR_WOODEN_TOOL) || tag.equals(BlockTags.INCORRECT_FOR_GOLD_TOOL)) return 0;
        if (tag.equals(BlockTags.INCORRECT_FOR_STONE_TOOL)) return 1;
        if (tag.equals(BlockTags.INCORRECT_FOR_IRON_TOOL)) return 2;
        if (tag.equals(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)) return 3;
        if (tag.equals(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)) return 4;
        return 2;
    }

    /** {@code ItemStack.hurt(int, RandomSource, ServerPlayer)}: damages the stack, true when it broke. */
    public static boolean stackHurt(ItemStack stack, int amount, RandomSource random, ServerPlayer player) {
        if (!stack.isDamageableItem() || amount <= 0) return false;
        int damage = stack.getDamageValue() + amount;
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

    public static UUID baseAttackDamageUuid() {
        return UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    }

    public static UUID baseAttackSpeedUuid() {
        return UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");
    }

    public static void readShareTag(Item item, ItemStack stack, CompoundTag tag) {
        ItemStackNbt.setTag(stack, tag);
    }

    /** {@code ItemAttributeModifierEvent.addModifier(Attribute, AttributeModifier)} (the event is per stack now, the modifier goes to the main hand). */
    public static boolean attrEventAdd(ItemAttributeModifierEvent event, Attribute attribute, AttributeModifier modifier) {
        event.addModifier(HolderCompat.holder(attribute), modifier, net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND);
        return true;
    }

    /** {@code ItemAttributeModifierEvent.getModifiers()}: the modifiers that apply in the event's slot (the main hand, see {@link #attrEventSlot}), read-only as in 1.20.1. */
    public static com.google.common.collect.Multimap<Attribute, AttributeModifier> attrEventModifiers(ItemAttributeModifierEvent event) {
        com.google.common.collect.ImmutableMultimap.Builder<Attribute, AttributeModifier> out = com.google.common.collect.ImmutableMultimap.builder();
        for (var entry : event.getModifiers()) {
            if (entry.slot().test(attrEventSlot(event))) out.put(entry.attribute().value(), entry.modifier());
        }
        return out.build();
    }

    /** {@code ItemAttributeModifierEvent.removeModifier(Attribute, AttributeModifier)}: modifiers are keyed by their id now. */
    public static boolean attrEventRemove(ItemAttributeModifierEvent event, Attribute attribute, AttributeModifier modifier) {
        return modifier != null && event.removeModifier(HolderCompat.holder(attribute), modifier.id());
    }

    /** {@code ItemAttributeModifierEvent.removeAttribute(Attribute)}: answers the removed modifiers of the event's slot, as 1.20.1 did. */
    public static java.util.Collection<AttributeModifier> attrEventRemoveAll(ItemAttributeModifierEvent event, Attribute attribute) {
        java.util.Collection<AttributeModifier> removed = java.util.List.copyOf(attrEventModifiers(event).get(attribute));
        event.removeAllModifiersFor(HolderCompat.holder(attribute));
        return removed;
    }

    public static EquipmentSlot attrEventSlot(ItemAttributeModifierEvent event) {
        return EquipmentSlot.MAINHAND;
    }

    public static CompoundTag handlerSerialize(ItemStackHandler handler) {
        return handler.serializeNBT(MigrateContext.provider());
    }

    public static void handlerDeserialize(ItemStackHandler handler, CompoundTag tag) {
        handler.deserializeNBT(MigrateContext.provider(), tag);
    }

    @SuppressWarnings("unchecked")
    public static LazyOptional<net.neoforged.neoforge.items.IItemHandlerModifiable>[] sidedWrappers(WorldlyContainer container, Direction... sides) {
        LazyOptional<net.neoforged.neoforge.items.IItemHandlerModifiable>[] out = new LazyOptional[sides.length];
        for (int i = 0; i < sides.length; i++) {
            Direction side = sides[i];
            out[i] = LazyOptional.of(() -> new SidedInvWrapper(container, side));
        }
        return out;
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
        return fluid.get();
    }

    /** The effect of a {@code FlowerBlock}: a registry object is already a holder and stays lazy. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Holder<MobEffect> effectHolder(Supplier<MobEffect> effect) {
        if (effect instanceof Holder holder) return holder;
        return HolderCompat.holder(effect.get());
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

    public static DeferredHolder<Attribute, Attribute> stepHeightAddition() {
        return attribute(Attributes.STEP_HEIGHT);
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
        return codec.fieldOf("value");
    }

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
        return equipable != null ? equipable.getEquipmentSlot() : net.minecraft.world.entity.EquipmentSlot.MAINHAND;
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
