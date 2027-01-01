package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.Multimap;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Signature changes of Minecraft 1.20.1 to 1.21.1 in the middle and tail of the ATM 9 ranking: item and stack data that became components, enchantment queries
 * that became registry lookups, entity and block entity methods that gained a provider or lost a parameter (see {@code mc-calls.tsv}).
 */
public final class MiddleCompat {
    /** The max stack size of the air item, so of every empty stack before 1.20.5. */
    private static final int EMPTY_STACK_SIZE = 64;

    private MiddleCompat() {}

    // ------------------------------------------------------------------ item stacks

    /** {@code ItemStack.getBaseRepairCost()}: the repair cost component. */
    public static int getBaseRepairCost(ItemStack stack) {
        return stack.getOrDefault(DataComponents.REPAIR_COST, 0);
    }

    /** {@code ItemStack.setRepairCost(int)}. */
    public static void setRepairCost(ItemStack stack, int cost) {
        stack.set(DataComponents.REPAIR_COST, cost);
    }


    /** {@code new ItemStack(ItemLike, int, CompoundTag capabilities)}: the capability tag has no meaning any more. */
    public static ItemStack newStack(net.minecraft.world.level.ItemLike item, int count, CompoundTag capNbt) {
        return newStack(item, count);
    }

    /**
     * {@code new ItemStack(ItemLike)} and {@code (ItemLike, int)}: 1.20.1 took a null item (a registry field not filled yet, an optional compat item)
     * and made an empty stack ({@code isEmpty()} was true for a null item); 1.21.1 throws. The empty stack keeps the mod going as it did.
     */
    public static ItemStack newStack(net.minecraft.world.level.ItemLike item) {
        return newStack(item, 1);
    }

    public static ItemStack newStack(net.minecraft.world.level.ItemLike item, int count) {
        if (item == null || item.asItem() == null) return ItemStack.EMPTY;
        return new ItemStack(item, count);
    }

    /**
     * {@code Ingredient.of(ItemLike...)}: 1.20.1 made each item's stack with the constructor above, so a null item (a registry field read before the mod
     * filled it, as a tool or armour material's repair item made at class load) was an empty stack the ingredient left out; 1.21.1's throws, and the
     * failure takes the class that made it (and whatever registers through it) with it.
     */
    public static net.minecraft.world.item.crafting.Ingredient ingredientOf(net.minecraft.world.level.ItemLike... items) {
        if (items == null) return net.minecraft.world.item.crafting.Ingredient.EMPTY;
        return net.minecraft.world.item.crafting.Ingredient.of(java.util.Arrays.stream(items).map(MiddleCompat::newStack));
    }

    /** {@code ItemStack.getAllEnchantments()}. */
    public static java.util.Map<LegacyEnchantment, Integer> getAllEnchantments(ItemStack stack) {
        // the gameplay enchantments, as the 1.20.1 method asked the item's hook (a tool adding levels through it); the stored ones without registries
        net.minecraft.core.HolderLookup.RegistryLookup<net.minecraft.world.item.enchantment.Enchantment> lookup;
        try {
            lookup = MigrateContext.provider().lookup(net.minecraft.core.registries.Registries.ENCHANTMENT).orElse(null);
        } catch (RuntimeException noRegistries) {
            lookup = null;
        }
        if (lookup == null) return HolderCompat.getEnchantments(stack);
        java.util.Map<LegacyEnchantment, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : stack.getAllEnchantments(lookup).entrySet()) out.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return out;
    }



    /** {@code ItemStack.getShareTag()}: the item's share tag of the stack. */
    public static CompoundTag stackShareTag(ItemStack stack) {
        return stack.isEmpty() ? ItemStackNbt.getTag(stack) : ShareTags1201.getShareTag(stack.getItem(), stack);
    }

    /** {@code Item.getShareTag(ItemStack)}: the item's own override, else the whole NBT-shaped data of the stack. */
    public static CompoundTag getShareTag(Item item, ItemStack stack) {
        return ShareTags1201.getShareTag(item, stack);
    }

    /** {@code super.getShareTag(stack)} that reaches the game's class. */
    public static CompoundTag superGetShareTag(Item item, ItemStack stack) {
        return ItemStackNbt.getTag(stack);
    }

    /** {@code ItemStack.readShareTag(CompoundTag)}. */
    public static void readShareTag(ItemStack stack, CompoundTag tag) {
        if (stack.isEmpty()) ItemStackNbt.setTag(stack, tag);
        else ShareTags1201.readShareTag(stack.getItem(), stack, tag);
    }

    /** {@code super.readShareTag(stack, tag)} that reaches the game's class. */
    public static void superReadShareTag(Item item, ItemStack stack, CompoundTag tag) {
        ItemStackNbt.setTag(stack, tag);
    }

    /** {@code ItemStack.areShareTagsEqual(ItemStack)}; the fluid of an item tank was in the tag, as was what modern mods keep in components. */
    public static boolean areShareTagsEqual(ItemStack a, ItemStack b) {
        return Objects.equals(stackShareTag(a), stackShareTag(b)) && StrictNbtIngredient1201.modern(a).equals(StrictNbtIngredient1201.modern(b));
    }

    /** {@code Item.shouldOverrideMultiplayerNbt()}: the data components always travel. */
    public static boolean shouldOverrideMultiplayerNbt(Item item) {
        return true;
    }

    /** {@code item.verifyTagAfterLoad(tag)}: the item's own ({@link LegacyTagVerify}). */
    public static void verifyTagAfterLoad(Item item, CompoundTag tag) {
        if ((Object) item instanceof LegacyTagVerify own) own.verifyTagAfterLoad(tag);
    }

    /** {@code super.verifyTagAfterLoad(tag)}: the game's body was empty. */
    public static void superVerifyTagAfterLoad(Item item, CompoundTag tag) {}

    /** {@code Item.getDefaultTooltipHideFlags(ItemStack)}: the item's own, else none. */
    public static int getDefaultTooltipHideFlags(Item item, ItemStack stack) {
        return TooltipHideFlags1201.getDefaultTooltipHideFlags(item, stack);
    }

    /** {@code super.getDefaultTooltipHideFlags(stack)} that reaches the game's class. */
    public static int superGetDefaultTooltipHideFlags(Item item, ItemStack stack) {
        return 0;
    }

    /**
     * {@code Item.canBeDepleted()}: a mod's own answer first (a tool whose durability is in its stack says true without a durability in its properties;
     * its damage hooks ask this through an {@code Item} reference).
     */
    public static boolean canBeDepleted(Item item) {
        return item instanceof LegacyDepletable own ? own.canBeDepleted() : superCanBeDepleted(item);
    }

    /** {@code super.canBeDepleted()}: a durability in the item's properties. */
    public static boolean superCanBeDepleted(Item item) {
        return MiscCompat.getMaxDamage(item) > 0;
    }

    /** {@code Item.getMaxStackSize()}. */
    public static int itemMaxStackSize(Item item) {
        return item.getDefaultMaxStackSize();
    }

    /** {@code ItemStack.getMaxStackSize()}: an empty stack answers 64, as before item components (1.21.1 answers 1). */
    public static int stackMaxStackSize(ItemStack stack) {
        return stack.isEmpty() ? EMPTY_STACK_SIZE : stack.getMaxStackSize();
    }

    /** {@code ItemStack.isStackable()}: true for an empty stack, as before item components. */
    public static boolean stackStackable(ItemStack stack) {
        return stack.isEmpty() || stack.isStackable();
    }

    /** {@code Item.getMaxStackSize(ItemStack)}, which mods ask for the stack in a slot: the air item of an empty one stacked to 64. */
    public static int itemStackMaxStackSize(Item item, ItemStack stack) {
        return stack.isEmpty() && item == Items.AIR ? EMPTY_STACK_SIZE : item.getMaxStackSize(stack);
    }

    /** {@code Item.getRarity(ItemStack)}. */
    public static Rarity getRarity(Item item, ItemStack stack) {
        return stack.getRarity();
    }

    /** {@code Item.isFireResistant()}. */
    public static boolean isFireResistant(Item item) {
        return item.components().has(DataComponents.FIRE_RESISTANT);
    }

    /** {@code Item.getUseDuration(ItemStack)} lost nothing but gained the user. */
    public static int getUseDuration(Item item, ItemStack stack) {
        return item.getUseDuration(stack, null);
    }

    /** {@code Item.isCorrectToolForDrops(BlockState)}. */
    public static boolean isCorrectToolForDrops(Item item, BlockState state) {
        return item.isCorrectToolForDrops(new ItemStack(item), state);
    }

    /**
     * {@code super.isCorrectToolForDrops(state)} in a mod item (typically inside its own {@code isCorrectToolForDrops(stack, state)} override): Minecraft's
     * implementation without virtual dispatch, which would come back to the override and recurse. 1.21.1 decides by the item's tool component (1.20.1's
     * {@code Item}: false; its tiered tools' rule is that component now).
     */
    public static boolean superIsCorrectToolForDrops(Item item, BlockState state) {
        net.minecraft.world.item.component.Tool tool = item.components().get(net.minecraft.core.component.DataComponents.TOOL);
        return tool != null && tool.isCorrectForDrops(state);
    }

    /** {@code Item.canEquip(ItemStack, EquipmentSlot, Entity)}. */
    public static boolean canEquip(Item item, ItemStack stack, EquipmentSlot slot, Entity entity) {
        return entity instanceof LivingEntity living ? item.canEquip(stack, slot, living) : false;
    }

    /** {@code ItemStack.canEquip(EquipmentSlot, Entity)}. */
    public static boolean stackCanEquip(ItemStack stack, EquipmentSlot slot, Entity entity) {
        return canEquip(stack.getItem(), stack, slot, entity);
    }

    /** {@code Item.getAttributeModifiers(EquipmentSlot, ItemStack)}: dispatch the mod override without posting the stack's attribute event again. */
    public static Multimap<Attribute, AttributeModifier> getAttributeModifiers(Item item, EquipmentSlot slot, ItemStack stack) {
        return item instanceof LegacyStackAttributeSource source ? source.getAttributeModifiers(slot, stack) : superAttributeModifiers(item, slot, stack);
    }

    /** Forge's default stack hook delegates to the slot-only hook; a super call must not enter the stack override or its event. */
    public static Multimap<Attribute, AttributeModifier> superAttributeModifiers(Item item, EquipmentSlot slot, ItemStack stack) {
        return item instanceof LegacyAttributeSource source ? source.getDefaultAttributeModifiers(slot) : EntityCompat.defaultAttributeModifiers(item, slot);
    }

    // ------------------------------------------------------------------ enchantment queries (registry lookups now)

    private static Holder<Enchantment> enchantment(ResourceKey<Enchantment> key) {
        return MigrateContext.registries().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static int level(LivingEntity entity, ResourceKey<Enchantment> key) {
        return EnchantmentHelper.getEnchantmentLevel(enchantment(key), entity);
    }

    private static int level(ItemStack stack, ResourceKey<Enchantment> key) {
        return stack.getEnchantmentLevel(enchantment(key));
    }

    public static int getFireAspect(LivingEntity entity) {
        return level(entity, Enchantments.FIRE_ASPECT);
    }

    public static int getKnockbackBonus(LivingEntity entity) {
        return level(entity, Enchantments.KNOCKBACK);
    }

    public static boolean hasFrostWalker(LivingEntity entity) {
        return level(entity, Enchantments.FROST_WALKER) > 0;
    }

    public static boolean hasAquaAffinity(LivingEntity entity) {
        return level(entity, Enchantments.AQUA_AFFINITY) > 0;
    }

    public static int getBlockEfficiency(LivingEntity entity) {
        return level(entity, Enchantments.EFFICIENCY);
    }

    /** 1.19 to 1.20.1: 0.15 of the walking speed per level of Swift Sneak. */
    public static float getSneakingSpeedBonus(LivingEntity entity) {
        return level(entity, Enchantments.SWIFT_SNEAK) * 0.15F;
    }

    public static float getSweepingDamageRatio(LivingEntity entity) {
        int level = level(entity, Enchantments.SWEEPING_EDGE);
        return level > 0 ? 1.0F - 1.0F / (float) (level + 1) : 0.0F;
    }

    public static boolean hasBindingCurse(ItemStack stack) {
        return level(stack, Enchantments.BINDING_CURSE) > 0;
    }

    public static boolean hasVanishingCurse(ItemStack stack) {
        return level(stack, Enchantments.VANISHING_CURSE) > 0;
    }

    public static int getLoyalty(ItemStack stack) {
        return level(stack, Enchantments.LOYALTY);
    }

    public static int getFishingLuckBonus(ItemStack stack) {
        return level(stack, Enchantments.LUCK_OF_THE_SEA);
    }

    public static int getFishingSpeedBonus(ItemStack stack) {
        return level(stack, Enchantments.LURE);
    }

    /**
     * The last argument of {@code new FishingHook(player, level, luck, lureLevel)}: up to 1.20.1 the bobber took the level and shortened the wait by
     * 20 * 5 ticks for each; 1.21.1's takes those ticks.
     */
    public static int lureTicks(int lureLevel) {
        return lureLevel * 20 * 5;
    }

    /** {@code EnchantmentHelper.getTagEnchantmentLevel(Enchantment, ItemStack)}. */
    public static int getTagEnchantmentLevel(LegacyEnchantment e, ItemStack stack) {
        return EnchantmentHelper.getTagEnchantmentLevel(HolderCompat.holder(e), stack);
    }

    /** {@code EnchantmentHelper.enchantItem(RandomSource, ItemStack, int level, boolean allowTreasure)}. */
    public static ItemStack enchantItem(net.minecraft.util.RandomSource random, ItemStack stack, int level, boolean allowTreasure) {
        return MiscCompat.enchantItem(random, stack, level, allowTreasure);
    }

    // ------------------------------------------------------------------ entities

    /** {@code Entity.serializeNBT()} (the Forge INBTSerializable form): the entity's save data with its id. */
    public static CompoundTag serializeNBT(Entity entity) {
        CompoundTag tag = new CompoundTag();
        String id = entity.getEncodeId();
        if (id != null) tag.putString("id", id);
        return OldItemKeys1201.saveWithoutId(entity, tag);
    }

    /** {@code Entity.deserializeNBT(CompoundTag)}. */
    public static void deserializeNBT(Entity entity, CompoundTag tag) {
        OldItemKeys1201.load(entity, tag);
    }

    /** {@code Entity.ignoreExplosion()}. */
    public static boolean ignoreExplosion(Entity entity) {
        return entity.ignoreExplosion(null);
    }

    /** {@code Entity.getHandSlots()}: only living entities hold items. */
    public static Iterable<ItemStack> getHandSlots(Entity entity) {
        return entity instanceof LivingEntity living ? living.getHandSlots() : List.of();
    }

    /** {@code Entity.getArmorSlots()}. */
    public static Iterable<ItemStack> getArmorSlots(Entity entity) {
        return entity instanceof LivingEntity living ? living.getArmorSlots() : List.of();
    }

    /** {@code Entity.setItemSlot(EquipmentSlot, ItemStack)}. */
    public static void setItemSlot(Entity entity, EquipmentSlot slot, ItemStack stack) {
        if (entity instanceof LivingEntity living) living.setItemSlot(slot, stack);
    }

    /** {@code Entity.getFeetBlockState()}. */
    public static BlockState getFeetBlockState(Entity entity) {
        return entity.getInBlockState();
    }

    /** {@code LivingEntity.removeEffectNoUpdate(MobEffect)}. */
    public static net.minecraft.world.effect.MobEffectInstance removeEffectNoUpdate(LivingEntity entity, net.minecraft.world.effect.MobEffect effect) {
        return entity.removeEffectNoUpdate(HolderCompat.holder(effect));
    }

    /** {@code Player.disableShield(boolean)}: the cooldown is applied to the shield in use. */
    public static void disableShield(Player player, boolean sprinting) {
        player.disableShield();
    }

    /** {@code Player.startAutoSpinAttack(int)}: the riptide spin with a trident's damage and the item in use. */
    public static void startAutoSpinAttack(Player player, int ticks) {
        player.startAutoSpinAttack(ticks, 8.0F, player.getUseItem());
    }

    /** {@code Player.canReach(BlockPos, double)}. */
    public static boolean canReach(Player player, BlockPos pos, double padding) {
        return ForgeReach1201.of(player).canReach(pos, padding);
    }

    /** {@code Player.canReach(Entity, double)}. */
    public static boolean canReach(Player player, Entity entity, double padding) {
        return ForgeReach1201.of(player).canReach(entity, padding);
    }

    // ------------------------------------------------------------------ block entities

    private static net.minecraft.core.HolderLookup.Provider provider(BlockEntity be) {
        Level level = be.getLevel();
        return level != null ? level.registryAccess() : MigrateContext.provider();
    }

    /** {@code BlockEntity.getUpdateTag()}. */
    public static CompoundTag getUpdateTag(BlockEntity be) {
        return OldItemKeys1201.shown(be.getUpdateTag(provider(be)));
    }

    /** The registries {@code super.getUpdateTag()} hands to the parent's method, which takes them since 1.20.5. */
    public static net.minecraft.core.HolderLookup.Provider providerOf(BlockEntity be) {
        return provider(be);
    }

    /**
     * {@code super.getUpdateTag()} of a mod's block entity: what its parent class answers, without coming back to the mod's override. The game's base class
     * answers an empty tag (not the saved data, which would send what a mod keeps to itself to every client).
     */
    public static CompoundTag getUpdateTagSuper(BlockEntity be) {
        String caller = SuperCalls.superCaller(be, "getUpdateTag()Lnet/minecraft/nbt/CompoundTag;");
        try {
            return (CompoundTag) SuperCalls.superMethod(be, caller, "getUpdateTag",
                    java.lang.invoke.MethodType.methodType(CompoundTag.class, net.minecraft.core.HolderLookup.Provider.class)).invoke(provider(be));
        } catch (Throwable t) {
            throw SuperCalls.unchecked(t);
        }
    }

    /** {@code BlockEntity.saveWithId()}. */
    public static CompoundTag saveWithId(BlockEntity be) {
        return OldItemKeys1201.shown(be.saveWithId(provider(be)));
    }

    /** {@code BlockEntity.serializeNBT()} (Forge): the full save data. */
    public static CompoundTag serializeNBT(BlockEntity be) {
        return OldItemKeys1201.shown(be.saveWithFullMetadata(provider(be)));
    }

    /** {@code BlockEntity.deserializeNBT(CompoundTag)}. */
    public static void deserializeNBT(BlockEntity be, CompoundTag tag) {
        be.loadWithComponents(OldItemKeys1201.present(tag), provider(be));
    }

    /** {@code BlockEntity.loadStatic(BlockPos, BlockState, CompoundTag)}. */
    public static BlockEntity loadStatic(BlockPos pos, BlockState state, CompoundTag tag) {
        return BlockEntity.loadStatic(pos, state, OldItemKeys1201.present(tag), MigrateContext.provider());
    }

    /** {@code BlockEntity.saveToItem(ItemStack)}. */
    public static void saveToItem(BlockEntity be, ItemStack stack) {
        be.saveToItem(stack, provider(be));
    }


    // ------------------------------------------------------------------ small statics and registries

    /** {@code GsonHelper.getAsItem(JsonObject, String)} answered the item itself. */
    public static Item getAsItem(com.google.gson.JsonObject object, String key) {
        return net.minecraft.util.GsonHelper.getAsItem(object, key).value();
    }

    /** {@code StringUtil.formatTickDuration(int)}: at the normal 20 ticks per second. */
    public static String formatTickDuration(int ticks) {
        return net.minecraft.util.StringUtil.formatTickDuration(ticks, 20.0F);
    }

    /** {@code new MobEffectInstance(MobEffect)}: a zero-length effect, as in 1.20.1. */
    public static net.minecraft.world.effect.MobEffectInstance newEffect(net.minecraft.world.effect.MobEffect effect) {
        return HolderCompat.newEffect(effect, 0);
    }

    /** {@code MobEffect.addAttributeModifier(Attribute, String uuid, double, Operation)}. */
    public static net.minecraft.world.effect.MobEffect addAttributeModifier(net.minecraft.world.effect.MobEffect effect, Attribute attribute, String uuid,
            double amount, AttributeModifier.Operation operation) {
        return effect.addAttributeModifier(HolderCompat.holder(attribute), HolderCompat.modifierId(java.util.UUID.fromString(uuid)), amount, operation);
    }

    /** {@code MobEffect.byId(int)}: 1.20.1 numbered the effects from 1 (speed), 1.21.1's registry counts from 0; ids in code and in item tags are 1.20.1's. */
    public static net.minecraft.world.effect.MobEffect effectById(int id) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.byId(id - 1);
    }

    /** {@code MobEffect.getId(MobEffect)}. */
    public static int effectGetId(net.minecraft.world.effect.MobEffect effect) {
        return ItemTagKeys.legacyId(effect);
    }

    /** {@code AttributeModifier.getId()}: the UUID a 1.20.1 modifier was built from (a fresh stable one for modifiers made natively). */
    public static java.util.UUID modifierUuid(AttributeModifier modifier) {
        if (modifier.id().equals(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID)) return EntityCompat.baseAttackDamageUuid();
        if (modifier.id().equals(net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID)) return EntityCompat.baseAttackSpeedUuid();
        String path = modifier.id().getPath();
        if (path.startsWith("modifier/")) {
            try {
                return java.util.UUID.fromString(path.substring("modifier/".length()));
            } catch (IllegalArgumentException e) {
                // not one of ours
            }
        }
        java.util.UUID old = org.kylebeep.legacyconnector.core.OldModifierIds.uuid(modifier.id());
        if (old != null) return old;
        return java.util.UUID.nameUUIDFromBytes(modifier.id().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** {@code BlockItem.getBlockEntityData(ItemStack)}: the block entity data component as a tag (null without). */
    public static CompoundTag getBlockEntityData(ItemStack stack) {
        // a container item's contents are its container component in 1.21.1: they read as the 1.20.1 Items list (ItemStackNbt.blockEntityTag)
        return ItemStackNbt.blockEntityTag(stack);
    }

    /** {@code EntityType.getDefaultLootTable()}. */
    public static net.minecraft.resources.ResourceLocation getDefaultLootTable(net.minecraft.world.entity.EntityType<?> type) {
        return type.getDefaultLootTable().location();
    }

    /** {@code EntityType.getAABB(double, double, double)}. */
    public static net.minecraft.world.phys.AABB getAABB(net.minecraft.world.entity.EntityType<?> type, double x, double y, double z) {
        return type.getDimensions().makeBoundingBox(x, y, z);
    }

    /** {@code Util.getOrThrow(DataResult, Function<String, E>)}. */
    public static <T, E extends Exception> T getOrThrow(com.mojang.serialization.DataResult<T> result, java.util.function.Function<String, E> onError) throws E {
        java.util.Optional<T> value = result.result();
        if (value.isPresent()) return value.get();
        throw onError.apply(result.error().map(com.mojang.serialization.DataResult.Error::message).orElse("error"));
    }

    /** {@code Util.identityStrategy()}. */
    public static <T> it.unimi.dsi.fastutil.Hash.Strategy<T> identityStrategy() {
        return new it.unimi.dsi.fastutil.Hash.Strategy<T>() {
            @Override
            public int hashCode(T o) {
                return System.identityHashCode(o);
            }

            @Override
            public boolean equals(T a, T b) {
                return a == b;
            }
        };
    }

    // ------------------------------------------------------------------ constructors with a new parameter, codecs, potions

    /** The experience range 1.20.1's one-argument {@code DropExperienceBlock} constructor stood for: none. */
    public static net.minecraft.util.valueproviders.IntProvider zeroXp(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return net.minecraft.util.valueproviders.ConstantInt.of(0);
    }

    /** The pickup stack of {@code new Arrow(level, ...)}: an arrow. */
    public static ItemStack arrowStack(Level level) {
        return new ItemStack(net.minecraft.world.item.Items.ARROW);
    }

    /** The weapon that fired a {@code new Arrow(level, ...)}: none known. */
    public static ItemStack noWeapon(Level level) {
        return null;
    }

    /** The client settings of a server player made without any ({@code new ServerPlayer(server, level, profile)}). */
    public static net.minecraft.server.level.ClientInformation clientInfo(net.minecraft.server.MinecraftServer server) {
        return net.minecraft.server.level.ClientInformation.createDefault();
    }

    /** {@code KeyDispatchDataCodec.codec()}: a Codec in 1.20.1, a MapCodec in 1.21.1 (the record component). */
    public static <A> com.mojang.serialization.Codec<A> keyDispatchCodec(net.minecraft.util.KeyDispatchDataCodec<A> k) {
        return k.codec().codec();
    }

    /** {@code KeyDispatchDataCodec.of(Codec)}: 1.21.1 takes a {@code MapCodec}. */
    public static <A> net.minecraft.util.KeyDispatchDataCodec<A> keyDispatchOf(com.mojang.serialization.Codec<A> codec) {
        com.mojang.serialization.MapCodec<A> map = codec instanceof com.mojang.serialization.MapCodec.MapCodecCodec<A> m
                ? m.codec() : com.mojang.serialization.MapCodec.assumeMapUnsafe(codec);
        return net.minecraft.util.KeyDispatchDataCodec.of(map);
    }

    /** {@code ExtraCodecs.lazyInitializedCodec(Supplier)}. */
    public static <A> com.mojang.serialization.Codec<A> lazyInitializedCodec(java.util.function.Supplier<com.mojang.serialization.Codec<A>> supplier) {
        return com.mojang.serialization.Codec.lazyInitialized(supplier);
    }

    /** {@code ExtraCodecs.validate(Codec, Function)}. */
    public static <A> com.mojang.serialization.Codec<A> validate(com.mojang.serialization.Codec<A> codec,
            java.util.function.Function<A, com.mojang.serialization.DataResult<A>> check) {
        return codec.validate(check);
    }

    /** {@code ExtraCodecs.validate(MapCodec, Function)}. */
    public static <A> com.mojang.serialization.MapCodec<A> validate(com.mojang.serialization.MapCodec<A> codec,
            java.util.function.Function<A, com.mojang.serialization.DataResult<A>> check) {
        return codec.validate(check);
    }

    /** {@code ExtraCodecs.stringResolverCodec(toString, fromString)}: a string key that must name an element. */
    public static <E> com.mojang.serialization.Codec<E> stringResolverCodec(java.util.function.Function<E, String> toString,
            java.util.function.Function<String, E> fromString) {
        return com.mojang.serialization.Codec.STRING.flatXmap(name -> {
            E value = fromString.apply(name);
            return value == null ? com.mojang.serialization.DataResult.<E>error(() -> "Unknown element name: " + name)
                    : com.mojang.serialization.DataResult.success(value);
        }, element -> {
            String name = toString.apply(element);
            return name == null ? com.mojang.serialization.DataResult.<String>error(() -> "Element with unknown name: " + element)
                    : com.mojang.serialization.DataResult.success(name);
        });
    }

    /**
     * The text codecs of 1.20.1 ({@code ExtraCodecs}) read through {@code Component.Serializer.fromJson}, which passed over what a style could not use.
     * Text 1.21.1's codec refuses is read again in the form {@link MiscCompat#legacyText} gives it; when that fails too, the codec's own error stands.
     */
    private static com.mojang.serialization.Codec<net.minecraft.network.chat.Component> oldText(
            com.mojang.serialization.Codec<net.minecraft.network.chat.Component> codec, boolean flat) {
        return com.mojang.serialization.Codec.of(codec, new com.mojang.serialization.Decoder<net.minecraft.network.chat.Component>() {
            @Override
            public <T> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<net.minecraft.network.chat.Component, T>> decode(
                    com.mojang.serialization.DynamicOps<T> ops, T input) {
                var read = codec.decode(ops, input);
                if (read.isSuccess()) return read;
                com.google.gson.JsonElement json;
                try {
                    json = flat ? com.google.gson.JsonParser.parseString(ops.getStringValue(input).getOrThrow())
                            : ops.convertTo(com.mojang.serialization.JsonOps.INSTANCE, input);
                } catch (RuntimeException notText) {
                    return read;
                }
                com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> jsonOps = ops instanceof net.minecraft.resources.RegistryOps<T> registries
                        ? registries.withParent(com.mojang.serialization.JsonOps.INSTANCE) : com.mojang.serialization.JsonOps.INSTANCE;
                var again = net.minecraft.network.chat.ComponentSerialization.CODEC.parse(jsonOps, MiscCompat.legacyText(json));
                return again.isSuccess() ? again.map(text -> com.mojang.datafixers.util.Pair.of(text, ops.empty())) : read;
            }
        });
    }

    private static final class OldText {
        static final com.mojang.serialization.Codec<net.minecraft.network.chat.Component> TREE =
                oldText(net.minecraft.network.chat.ComponentSerialization.CODEC, false);
        static final com.mojang.serialization.Codec<net.minecraft.network.chat.Component> FLAT =
                oldText(net.minecraft.network.chat.ComponentSerialization.FLAT_CODEC, true);
    }

    /** {@code ExtraCodecs.COMPONENT}. */
    public static com.mojang.serialization.Codec<net.minecraft.network.chat.Component> componentCodec() {
        return OldText.TREE;
    }

    /** {@code ExtraCodecs.FLAT_COMPONENT}. */
    public static com.mojang.serialization.Codec<net.minecraft.network.chat.Component> flatComponentCodec() {
        return OldText.FLAT;
    }

    /** {@code Potion.getName(String prefix)}: the prefix and the potion's own name ("swiftness" for the long and the strong one too), else its registry name. */
    public static String potionName(net.minecraft.world.item.alchemy.Potion potion, String prefix) {
        return net.minecraft.world.item.alchemy.Potion.getName(java.util.Optional.of(net.minecraft.core.registries.BuiltInRegistries.POTION.wrapAsHolder(potion)), prefix);
    }

    // ------------------------------------------------------------------ plants and taming (override bridges and calls)

    /**
     * The plantable a 1.20.1 {@code canSustainPlant} override receives, made from the plant state 1.21.1 passes: the plant's block when it is one (Forge
     * passed the block, and overrides ask {@code plantable instanceof SugarCaneBlock}; vanilla's bushes, cactus and sugar cane are plantables again through
     * the layer's mixins), else a plantable of that state.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable(BlockState plant) {
        if (plant.getBlock() instanceof legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable own) return own;
        return new legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable() {
            @Override
            public legacyconnector.v1_20_1.net.minecraftforge.common.PlantType getPlantType(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                return plantTypeOf(plant.getBlock());
            }

            @Override
            public BlockState getPlant(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                return plant;
            }
        };
    }

    private static legacyconnector.v1_20_1.net.minecraftforge.common.PlantType plantTypeOf(net.minecraft.world.level.block.Block block) {
        if (block instanceof net.minecraft.world.level.block.CropBlock || block instanceof net.minecraft.world.level.block.StemBlock) {
            return legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CROP;
        }
        if (block instanceof net.minecraft.world.level.block.NetherWartBlock) return legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.NETHER;
        if (block instanceof net.minecraft.world.level.block.WaterlilyBlock) return legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.WATER;
        if (block instanceof net.minecraft.world.level.block.CactusBlock || block instanceof net.minecraft.world.level.block.DeadBushBlock) {
            return legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.DESERT;
        }
        return legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.PLAINS;
    }

    /** The answer of a bridged {@code canSustainPlant} override: a yes or a no, never "ask the default". */
    public static net.neoforged.neoforge.common.util.TriState triState(boolean value) {
        return value ? net.neoforged.neoforge.common.util.TriState.TRUE : net.neoforged.neoforge.common.util.TriState.FALSE;
    }

    /**
     * What a mod passes as its {@code IPlantable}. Forge's BushBlock implemented it, so mods pass {@code this} from their plant blocks; the 1.21.1 one does not,
     * and calling the interface on it throws IncompatibleClassChangeError. Such a block is a plantable of the type Forge's own classes answered.
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantableOf(Object value) {
        if (value instanceof legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable p) return p;
        var type = value instanceof net.minecraft.world.level.block.CropBlock ? legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CROP
                : value instanceof net.minecraft.world.level.block.NetherWartBlock ? legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.NETHER
                : legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.PLAINS;
        net.minecraft.world.level.block.Block block = value instanceof net.minecraft.world.level.block.Block b ? b : null;
        return new legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable() {
            @Override
            public legacyconnector.v1_20_1.net.minecraftforge.common.PlantType getPlantType(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                return type;
            }

            @Override
            public BlockState getPlant(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                BlockState state = level.getBlockState(pos);
                return block == null || state.is(block) ? state : block.defaultBlockState();
            }
        };
    }

    /**
     * The Forge a plant's mod was written with: what its plantable's class says, or its block's where the plantable is the game's or the layer's (one made
     * from a state). The empty string for a plant of the game.
     */
    private static final ClassValue<String> FORGE = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.util.LegacyCallers.forgeOf(type);
        }
    };

    /** Whether the plant's Forge (1.13.2 to 1.19.4, where blocks had materials) asked a water plant's soil for the material water and nothing else. */
    private static boolean onlyWaterBelow(legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable, BlockState plant) {
        String forge = FORGE.get(plantable.getClass());
        if (forge.isEmpty()) forge = FORGE.get(plant.getBlock().getClass());
        return forge.startsWith("1.1");
    }

    /** Forge's default {@code canSustainPlant}: what the plant type needs under it. */
    public static boolean defaultCanSustainPlant(BlockState soil, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction facing,
            legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable) {
        // the plant itself comes before its type: a seed that is no block says cactus by its state only
        var plant = plantableOf(plantable).getPlant(level, pos.relative(facing));
        var type = plantableOf(plantable).getPlantType(level, pos.relative(facing));
        if (plant.is(net.minecraft.world.level.block.Blocks.CACTUS)) return soil.is(net.minecraft.world.level.block.Blocks.CACTUS) || soil.is(net.minecraft.tags.BlockTags.SAND);
        if (plant.is(net.minecraft.world.level.block.Blocks.SUGAR_CANE) && soil.is(net.minecraft.world.level.block.Blocks.SUGAR_CANE)) return true;
        if (plantable instanceof org.kylebeep.legacyconnector.mixin.BushSoilAccessor bush && bush.legacyconnector$mayPlaceOn(soil, level, pos)) return true;
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.DESERT) {
            return soil.is(net.minecraft.tags.BlockTags.SAND) || soil.is(net.minecraft.world.level.block.Blocks.TERRACOTTA)
                    || soil.getBlock() instanceof net.minecraft.world.level.block.GlazedTerracottaBlock;
        }
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.NETHER) return soil.is(net.minecraft.world.level.block.Blocks.SOUL_SAND);
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CROP) return soil.is(net.minecraft.world.level.block.Blocks.FARMLAND);
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CAVE) return soil.isFaceSturdy(level, pos, net.minecraft.core.Direction.UP);
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.WATER) {
            // until Forge 1.20.1 only the block below counted: a plant may stand under water, and ice carries none
            if (onlyWaterBelow(plantable, plant)) {
                return org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.getMaterial(soil) == org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192.WATER;
            }
            return (soil.is(net.minecraft.world.level.block.Blocks.WATER) || soil.getBlock() instanceof net.minecraft.world.level.block.IceBlock)
                    && level.getFluidState(pos.relative(facing)).isEmpty();
        }
        if (type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.BEACH) {
            boolean sandy = soil.is(net.minecraft.tags.BlockTags.DIRT) || soil.is(net.minecraft.tags.BlockTags.SAND);
            boolean water = false;
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var next = level.getBlockState(pos.relative(side));
                if (next.getFluidState().is(net.minecraft.tags.FluidTags.WATER) || next.is(net.minecraft.world.level.block.Blocks.FROSTED_ICE)) water = true;
            }
            return sandy && water;
        }
        return type == legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.PLAINS
                && (soil.is(net.minecraft.tags.BlockTags.DIRT) || soil.is(net.minecraft.world.level.block.Blocks.FARMLAND));
    }

    /** {@code super.canSustainPlant(...)} of a block whose parent is Minecraft's: the default rules, through mods' hooks on them. */
    public static boolean superCanSustainPlant(net.minecraft.world.level.block.Block block, BlockState soil, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.core.Direction facing, legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable) {
        return PlantSoil1201.superCall(block, soil, level, pos, facing, plantable);
    }

    /** {@code block.canSustainPlant(state, level, pos, facing, plantable)}. */
    public static boolean blockCanSustainPlant(net.minecraft.world.level.block.Block block, BlockState soil, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.core.Direction facing, legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable) {
        return stateCanSustainPlant(soil, level, pos, facing, plantable);
    }

    /** {@code state.canSustainPlant(level, pos, facing, plantable)}. */
    public static boolean stateCanSustainPlant(BlockState soil, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction facing,
            legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable) {
        BlockState plant = plantableOf(plantable).getPlant(level, pos.relative(facing));
        net.neoforged.neoforge.common.util.TriState answer = soil.canSustainPlant(level, pos, facing, plant);
        if (answer == net.neoforged.neoforge.common.util.TriState.TRUE) return true;
        if (answer == net.neoforged.neoforge.common.util.TriState.FALSE) return false;
        return defaultCanSustainPlant(soil, level, pos, facing, plantable);
    }

    /** The "apply taming side effects" flag a 1.20.1 {@code setTame(boolean)} always had. */
    public static boolean sideEffects(boolean tame) {
        return true;
    }

    // ------------------------------------------------------------------ enchantment tags, ingredients, server and level statics

    /** {@code EnchantmentHelper.getEnchantmentId(CompoundTag)}: the {@code id} of a stored enchantment entry. */
    public static net.minecraft.resources.ResourceLocation getEnchantmentId(CompoundTag entry) {
        return net.minecraft.resources.ResourceLocation.tryParse(entry.getString("id"));
    }

    /** {@code EnchantmentHelper.getEnchantmentLevel(CompoundTag)}. */
    public static int getEnchantmentLevel(CompoundTag entry) {
        return net.minecraft.util.Mth.clamp(entry.getInt("lvl"), 0, 255);
    }

    /** {@code EnchantmentHelper.storeEnchantment(ResourceLocation, int)}. */
    public static CompoundTag storeEnchantment(net.minecraft.resources.ResourceLocation id, int level) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", String.valueOf(id));
        tag.putShort("lvl", (short) level);
        return tag;
    }

    /** {@code EnchantmentHelper.setEnchantmentLevel(CompoundTag, int)}. */
    public static void setEnchantmentLevel(CompoundTag entry, int level) {
        entry.putShort("lvl", (short) level);
    }

    /** {@code EnchantmentHelper.getEnchantmentId(Enchantment)}. */
    public static net.minecraft.resources.ResourceLocation getEnchantmentId(LegacyEnchantment enchantment) {
        return HolderCompat.holder(enchantment).unwrapKey().map(ResourceKey::location).orElse(null);
    }

    public static int getRiptide(ItemStack stack) {
        return level(stack, Enchantments.RIPTIDE);
    }

    public static boolean hasChanneling(ItemStack stack) {
        return level(stack, Enchantments.CHANNELING) > 0;
    }

    public static boolean hasSilkTouch(ItemStack stack) {
        return level(stack, Enchantments.SILK_TOUCH) > 0;
    }

    public static int getDepthStrider(LivingEntity entity) {
        return level(entity, Enchantments.DEPTH_STRIDER);
    }

    public static int getRespiration(LivingEntity entity) {
        return level(entity, Enchantments.RESPIRATION);
    }

    /** {@code Ingredient.fromJson(JsonElement, boolean allowEmpty)}. */
    public static net.minecraft.world.item.crafting.Ingredient ingredientFromJson(com.google.gson.JsonElement json, boolean allowEmpty) {
        return MiscCompat.parseIngredient(json, allowEmpty ? net.minecraft.world.item.crafting.Ingredient.CODEC : net.minecraft.world.item.crafting.Ingredient.CODEC_NONEMPTY);
    }

    /** {@code Ingredient.isVanilla()}: no custom ingredient type behind it. */
    public static boolean isVanilla(net.minecraft.world.item.crafting.Ingredient ingredient) {
        return ingredient.isSimple();
    }

    private static final java.util.concurrent.ConcurrentMap<net.minecraft.world.item.crafting.Ingredient, Integer> VALID_INGREDIENTS =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Forge's generation check also invalidates caches maintained by legacy subclasses. */
    public static boolean checkInvalidation(net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (VALID_INGREDIENTS.getOrDefault(ingredient, 0) == IngredientGeneration.now()) return false;
        if (ingredient instanceof legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient legacy) {
            legacy.mcc$invalidate();
        } else {
            invalidate(ingredient);
        }
        return true;
    }

    public static void markValid(net.minecraft.world.item.crafting.Ingredient ingredient) {
        VALID_INGREDIENTS.put(ingredient, IngredientGeneration.now());
    }

    public static void invalidate(net.minecraft.world.item.crafting.Ingredient ingredient) {
        ingredient.itemStacks = null;
    }

    public static void invalidateAll() {
        IngredientGeneration.next();
    }

    /** How many times tags were updated: ingredient caches filled under an older count are stale ({@code IngredientCacheGeneration1201Mixin}). */
    public static int ingredientGeneration() {
        return IngredientGeneration.now();
    }

    /** {@code Ingredient.merge(Collection)}: one ingredient accepting what any of them accepts. */
    public static net.minecraft.world.item.crafting.Ingredient merge(java.util.Collection<net.minecraft.world.item.crafting.Ingredient> ingredients) {
        return net.minecraft.world.item.crafting.Ingredient.of(ingredients.stream().flatMap(i -> java.util.Arrays.stream(i.getItems())));
    }

    /** {@code buf.readWithCodec(ops, codec)}. */
    public static <T> T readWithCodec(net.minecraft.network.FriendlyByteBuf buf, com.mojang.serialization.DynamicOps<net.minecraft.nbt.Tag> ops,
            com.mojang.serialization.Codec<T> codec) {
        return buf.readWithCodec(ops, codec, org.kylebeep.legacyconnector.core.network.PeerNbt.accounterFor(buf));
    }

    /** {@code buf.writeWithCodec(ops, codec, value)} returned nothing in 1.20.1. */
    public static <T> void writeWithCodec(net.minecraft.network.FriendlyByteBuf buf, com.mojang.serialization.DynamicOps<net.minecraft.nbt.Tag> ops,
            com.mojang.serialization.Codec<T> codec, T value) {
        buf.writeWithCodec(ops, codec, value);
    }

    /** {@code MinecraftServer.getServerDirectory()} was a File. */
    public static java.io.File getServerDirectory(net.minecraft.server.MinecraftServer server) {
        return server.getServerDirectory().toAbsolutePath().toFile();
    }

    /** {@code MinecraftServer.getFile(String)}. */
    public static java.io.File getServerFile(net.minecraft.server.MinecraftServer server, String name) {
        return server.getFile(name).toFile();
    }

    /** {@code MinecraftServer.isNetherEnabled()}: the nether level exists. */
    public static boolean isNetherEnabled(net.minecraft.server.MinecraftServer server) {
        return server.getLevel(Level.NETHER) != null;
    }

    /** {@code Level.getFreeMapId()} answered a plain int. */
    public static int getFreeMapId(Level level) {
        return level.getFreeMapId().id();
    }

    /** {@code Level.dimensionTypeId()}. */
    public static ResourceKey<net.minecraft.world.level.dimension.DimensionType> dimensionTypeId(Level level) {
        return level.dimensionTypeRegistration().unwrapKey().orElse(null);
    }

    /**
     * {@code ItemStack.addAttributeModifier(Attribute, AttributeModifier, EquipmentSlot)}: edits the attribute modifiers component. The first modifier a
     * stack got replaced the item's own ones (1.20.1 {@code getAttributeModifiers} read either the stack's list or the item's).
     */
    public static void addAttributeModifier(ItemStack stack, Attribute attribute, AttributeModifier modifier, EquipmentSlot slot) {
        net.minecraft.world.entity.EquipmentSlotGroup group = slot == null ? net.minecraft.world.entity.EquipmentSlotGroup.ANY
                : net.minecraft.world.entity.EquipmentSlotGroup.bySlot(slot);
        var had = ItemTagKeys.ownModifiers(stack) ? stack.getAttributeModifiers() : net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY;
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, had.withModifierAdded(HolderCompat.holder(attribute), modifier, group));
    }

    /** The 1.21.1 primary-item hook for a bridged {@code canApplyAtEnchantingTable} override. */
    public static LegacyEnchantment legacyEnchantment(Holder<Enchantment> holder) {
        return HolderCompat.legacy(holder);
    }

    /** The level a bridged {@code isPathfindable} override gets: 1.21.1 has no level there, so an empty one (all air). */
    public static net.minecraft.world.level.BlockGetter emptyGetter(BlockState state) {
        return net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
    }

    /**
     * {@code Potion.byName(String)}: up to 1.20.1 the potion registry answered an unknown, empty or malformed name with the empty potion, never null (a mod
     * reads the name from an item's tag, which has none on a plain stack, and asks the answer for its effects).
     */
    public static net.minecraft.world.item.alchemy.Potion potionByName(String name) {
        net.minecraft.resources.ResourceLocation id = name == null ? null : net.minecraft.resources.ResourceLocation.tryParse(name);
        net.minecraft.world.item.alchemy.Potion potion = id == null ? null
                : org.kylebeep.legacyconnector.core.host.HostRegistries.get(net.minecraft.core.registries.BuiltInRegistries.POTION, id);
        return potion != null ? potion : RoundCompat.defaultEntry(net.minecraft.core.registries.BuiltInRegistries.POTION);
    }

    // ------------------------------------------------------------------ registration codecs, goals, attributes, scores, loot

    /** A type-codec registration that took a Codec in 1.20.1 and takes a MapCodec now. */
    public static <T> com.mojang.serialization.MapCodec<T> asMapCodec(com.mojang.serialization.Codec<T> codec) {
        @SuppressWarnings("unchecked")
        com.mojang.serialization.MapCodec<T> map = (com.mojang.serialization.MapCodec<T>) EntityCompat.toMapCodec(codec);
        return map;
    }

    /** {@code Structure.simpleCodec(Function)} answered a Codec. */
    public static <S extends net.minecraft.world.level.levelgen.structure.Structure> com.mojang.serialization.Codec<S> simpleStructureCodec(
            java.util.function.Function<net.minecraft.world.level.levelgen.structure.Structure.StructureSettings, S> factory) {
        return net.minecraft.world.level.levelgen.structure.Structure.simpleCodec(factory).codec();
    }

    /** {@code DispenserBlockEntity.addItem(ItemStack)}: the first empty slot, or -1. */
    public static int addItem(net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser, ItemStack stack) {
        for (int slot = 0; slot < dispenser.getContainerSize(); slot++) {
            if (dispenser.getItem(slot).isEmpty()) {
                dispenser.setItem(slot, stack);
                return slot;
            }
        }
        return -1;
    }

    public static net.minecraft.world.entity.ai.attributes.AttributeInstance mapGetInstance(net.minecraft.world.entity.ai.attributes.AttributeMap map, Attribute attribute) {
        return map.getInstance(HolderCompat.holder(attribute));
    }

    public static double mapGetValue(net.minecraft.world.entity.ai.attributes.AttributeMap map, Attribute attribute) {
        return map.getValue(HolderCompat.holder(attribute));
    }

    /** {@code AttributeMap.removeAttributeModifiers(map)}: 1.20.1 keyed the modifiers by attribute, 1.21.1 by attribute holder (the same erased signature). */
    public static void mapRemoveModifiers(net.minecraft.world.entity.ai.attributes.AttributeMap map, com.google.common.collect.Multimap<?, ?> modifiers) {
        map.removeAttributeModifiers(attributeHolderKeys(modifiers));
    }

    /** {@code AttributeMap.addTransientAttributeModifiers(map)}, keyed by attribute holders like {@link #mapRemoveModifiers}. */
    public static void mapAddTransientModifiers(net.minecraft.world.entity.ai.attributes.AttributeMap map, com.google.common.collect.Multimap<?, ?> modifiers) {
        map.addTransientAttributeModifiers(attributeHolderKeys(modifiers));
    }

    @SuppressWarnings("unchecked")
    public static com.google.common.collect.Multimap<net.minecraft.core.Holder<Attribute>, net.minecraft.world.entity.ai.attributes.AttributeModifier> attributeHolderKeys(
            com.google.common.collect.Multimap<?, ?> modifiers) {
        com.google.common.collect.Multimap<net.minecraft.core.Holder<Attribute>, net.minecraft.world.entity.ai.attributes.AttributeModifier> out =
                com.google.common.collect.LinkedHashMultimap.create();
        modifiers.forEach((named, value) -> {
            Object key = OverrideHooks1201.attribute(named);
            net.minecraft.core.Holder<Attribute> holder = key instanceof Attribute a ? HolderCompat.holder(a) : (net.minecraft.core.Holder<Attribute>) key;
            if (holder != null) out.put(holder, (net.minecraft.world.entity.ai.attributes.AttributeModifier) value);
        });
        return out;
    }

    public static boolean supplierHasAttribute(net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier, Attribute attribute) {
        return supplier.hasAttribute(HolderCompat.holder(attribute));
    }

    public static double supplierGetBaseValue(net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier, Attribute attribute) {
        return supplier.getBaseValue(HolderCompat.holder(attribute));
    }

    /** {@code AttributeSupplier.getValue(Attribute)}: 1.21.1 takes the attribute's holder. */
    public static double supplierGetValue(net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier, Attribute attribute) {
        return supplier.getValue(HolderCompat.holder(attribute));
    }

    /** {@code AttributeSupplier.getModifierValue(Attribute, UUID)}: the holder, and the modifier's id from its UUID. */
    public static double supplierGetModifierValue(net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier, Attribute attribute, java.util.UUID id) {
        return supplier.getModifierValue(HolderCompat.holder(attribute), HolderCompat.modifierId(id));
    }

    /** {@code AttributeSupplier.hasModifier(Attribute, UUID)}. */
    public static boolean supplierHasModifier(net.minecraft.world.entity.ai.attributes.AttributeSupplier supplier, Attribute attribute, java.util.UUID id) {
        return supplier.hasModifier(HolderCompat.holder(attribute), HolderCompat.modifierId(id));
    }

    /** {@code AttributeInstance.removePermanentModifier(UUID)}. */
    public static boolean removePermanentModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance instance, java.util.UUID id) {
        return instance.removeModifier(HolderCompat.modifierId(id));
    }

    /** {@code scoreboard.getOrCreatePlayerScore(String name, Objective)}. */
    public static LegacyScore playerScore(net.minecraft.world.scores.Scoreboard scoreboard, String name, net.minecraft.world.scores.Objective objective) {
        return new LegacyScore(scoreboard, objective, name);
    }

    /** 1.20.1's name-based score check, without creating a score when none exists. */
    public static boolean hasPlayerScore(net.minecraft.world.scores.Scoreboard scoreboard, String name,
            net.minecraft.world.scores.Objective objective) {
        return scoreboard.getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly(name), objective) != null;
    }

    /** 1.20.1's map of a score holder's objective scores, backed by live 1.21.1 score accessors. */
    public static java.util.Map<net.minecraft.world.scores.Objective, LegacyScore> playerScores(
            net.minecraft.world.scores.Scoreboard scoreboard, String name) {
        net.minecraft.world.scores.ScoreHolder holder = net.minecraft.world.scores.ScoreHolder.forNameOnly(name);
        java.util.Map<net.minecraft.world.scores.Objective, LegacyScore> result = new java.util.LinkedHashMap<>();
        for (net.minecraft.world.scores.Objective objective : scoreboard.listPlayerScores(holder).keySet()) {
            result.put(objective, new LegacyScore(scoreboard, objective, name));
        }
        return result;
    }

    /**
     * 1.20.1's {@code scoreboard.getPlayerScores(Objective)} (1.16's {@code getSortedScores}): the objective's scores, lowest first, equal scores by owner
     * name in reverse ({@code Score.SCORE_COMPARATOR}), each a live {@link LegacyScore} of the 1.21.1 score. A new list per call, like the old one (typed
     * {@code Collection}, the old return type the call site names).
     */
    public static java.util.Collection<LegacyScore> sortedScores(net.minecraft.world.scores.Scoreboard scoreboard, net.minecraft.world.scores.Objective objective) {
        java.util.List<net.minecraft.world.scores.PlayerScoreEntry> entries = new java.util.ArrayList<>(scoreboard.listPlayerScores(objective));
        entries.sort((a, b) -> a.value() != b.value() ? Integer.compare(a.value(), b.value()) : b.owner().compareToIgnoreCase(a.owner()));
        java.util.List<LegacyScore> out = new java.util.ArrayList<>(entries.size());
        for (var e : entries) {
            out.add(new LegacyScore(scoreboard, objective, e.owner()));
        }
        return out;
    }

    /** The queried table id a 1.20.1 {@code LootContext.Builder.create(ResourceLocation)} passes. */
    public static java.util.Optional<net.minecraft.resources.ResourceLocation> optionalId(net.minecraft.resources.ResourceLocation id) {
        return java.util.Optional.ofNullable(id);
    }

    /** {@code LootContext.getLootingModifier()}: the looting level of the killer's main hand. */
    public static int getLootingModifier(net.minecraft.world.level.storage.loot.LootContext context) {
        Entity killer = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY);
        return killer instanceof LivingEntity living ? level(living.getMainHandItem(), Enchantments.LOOTING) : 0;
    }

    /** {@code SkullBlockEntity.updateGameprofile(GameProfile, Consumer)}: the profile as it is (no online lookup). */
    public static void updateGameprofile(com.mojang.authlib.GameProfile profile, java.util.function.Consumer<com.mojang.authlib.GameProfile> then) {
        then.accept(profile);
    }

    /** {@code BlockEntity.INFINITE_EXTENT_AABB}. */
    public static net.minecraft.world.phys.AABB infiniteExtent() {
        return new net.minecraft.world.phys.AABB(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
    }

    /** Forge's {@code BushBlock.getPlant(level, pos)}: the block's own state at the position, else its default one. */
    public static net.minecraft.world.level.block.state.BlockState getPlant(net.minecraft.world.level.block.BushBlock plant, net.minecraft.world.level.BlockGetter level,
            net.minecraft.core.BlockPos pos) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        return state.is(plant) ? state : plant.defaultBlockState();
    }
}
