package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.trading.VillagerTrades;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** 1.20.1 Minecraft members that 1.21.1 renamed, reshaped or folded into components (mc-calls.tsv rows naming this class). */
public final class Round19Compat {
    private Round19Compat() {}

    /** {@code new AttributeModifier(UUID, Supplier<String> name, amount, operation)} (Forge's lazily named form): the name is read once. */
    public static AttributeModifier newModifier(UUID id, Supplier<String> name, double amount, AttributeModifier.Operation operation) {
        return HolderCompat.newModifier(id, name.get(), amount, operation);
    }

    /** {@code ThrownTrident.tridentItem}: the stack the trident was thrown from, kept by AbstractArrow in 1.21.1. */
    public static ItemStack tridentItem(ThrownTrident trident) {
        return trident.getPickupItemStackOrigin();
    }

    /**
     * 1.20.1 {@code AnvilMenu.setMaximumCost(int)}: 1.21.1 takes a long ({@code setMaximumCost(long)}, clamped to an int there), so a menu that resets the
     * cost after its result is taken reaches it this way.
     */
    public static void setMaximumCost(net.minecraft.world.inventory.AnvilMenu menu, int cost) {
        menu.setMaximumCost(cost);
    }

    /**
     * 1.20.1 {@code BannerBlockEntity.fromItem(ItemStack)}: took the patterns and custom name of a banner item and kept the base color. 1.21.1's
     * {@code fromItem(stack, color)} sets the color and then applies the stack's components ({@code applyComponentsFromItemStack}), which is the rest.
     */
    public static void bannerFromItem(net.minecraft.world.level.block.entity.BannerBlockEntity banner, ItemStack stack) {
        banner.applyComponentsFromItemStack(stack);
    }

    /**
     * A write of {@code ThrownTrident.tridentItem} (a mod sets the stack of a trident it built itself, by reflection): AbstractArrow's pickup stack in
     * 1.21.1 ({@code setPickupItemStack}, which keeps the default trident for an empty stack as 1.21.1 does). Like the 1.20.1 write, loyalty and foil, which
     * the constructors take from the stack, stay as they were.
     */
    public static void setTridentItem(ThrownTrident trident, ItemStack stack) {
        try {
            SET_PICKUP.invoke((net.minecraft.world.entity.projectile.arrow.AbstractArrow) trident, stack);
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Compat").warn("ThrownTrident.tridentItem write not applied", t);
        }
    }

    private static final java.lang.invoke.MethodHandle SET_PICKUP = setPickup();

    private static java.lang.invoke.MethodHandle setPickup() {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, java.lang.invoke.MethodHandles.lookup())
                    .findVirtual(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, "setPickupItemStack",
                            java.lang.invoke.MethodType.methodType(void.class, ItemStack.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code GameTestHelper.makeMockPlayer()}: the 1.20.1 mock player was a creative one. */
    public static Player makeMockPlayer(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.CREATIVE);
    }

    /** {@code WrittenBookItem.makeSureTagIsValid(tag)}, the 1.20.1 check of a written book's NBT: pages as strings, a title of at most 32 characters, an author. */
    public static boolean makeSureWrittenBookTagIsValid(CompoundTag tag) {
        if (!makeSureWritableBookTagIsValid(tag)) return false;
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "title", Tag.TAG_STRING)) return false;
        return tag.getStringOr("title", "").length() <= 32 && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "author", Tag.TAG_STRING);
    }

    /** {@code WritableBookItem.makeSureTagIsValid(tag)}: a page list whose pages are at most 32767 characters. */
    public static boolean makeSureWritableBookTagIsValid(CompoundTag tag) {
        if (tag == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "pages", Tag.TAG_LIST)) return false;
        ListTag pages = org.kylebeep.legacyconnector.core.OldNbt.list(tag, "pages", Tag.TAG_STRING);
        for (int i = 0; i < pages.size(); i++) if (org.kylebeep.legacyconnector.core.OldNbt.string(pages, i).length() > 32767) return false;
        return true;
    }

    /** {@code ItemStack.hasAdventureModePlaceTagForBlock(registry, block)}: the CanPlaceOn check is a component now. */
    public static boolean hasAdventureModePlaceTagForBlock(ItemStack stack, Registry<?> blocks, BlockInWorld block) {
        return stack.canPlaceOnBlockInAdventureMode(block);
    }

    /** {@code Level.getMapData(String)}: 1.20.1 named maps "map_N"; 1.21.1 takes the number. */
    public static MapItemSavedData getMapData(Level level, String name) {
        if (name == null || !name.startsWith("map_")) return null;
        try {
            return level.getMapData(new MapId(Integer.parseInt(name.substring(4))));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code new BundleTooltip(items, weight)}: the contents are a component now and compute their own weight. */
    public static BundleTooltip newBundleTooltip(NonNullList<ItemStack> items, int weight) {
        return new BundleTooltip(new BundleContents(items));
    }

    /** {@code new RecipeManager(conditionContext)} (Forge's form): 1.21.1 needs the registries the recipes are read with; conditions are NeoForge's own now. */
    public static RecipeManager newRecipeManager(Object conditionContext) {
        return new RecipeManager(MigrateContext.registries());
    }

    /** {@code AttributeInstance.getModifiers(operation)}: the modifiers of one operation, from the full set. */
    public static Set<AttributeModifier> getModifiers(AttributeInstance instance, AttributeModifier.Operation operation) {
        return instance.getModifiers().stream().filter(m -> m.operation() == operation).collect(Collectors.toSet());
    }

    /** {@code FoodData.eat(item, stack, entity)} (Forge): the food component of the stack, as that entity would eat it. */
    public static void eat(FoodData data, Item item, ItemStack stack, LivingEntity entity) {
        FoodProperties food = stack.getFoodProperties(entity);
        if (food != null) data.eat(food);
    }

    /** {@code new SuspiciousStewForEmerald(effect, duration, xp)}: the effect is a holder now. */
    public static VillagerTrades.SuspiciousStewForEmerald newSuspiciousStewForEmerald(MobEffect effect, int duration, int xp) {
        return new VillagerTrades.SuspiciousStewForEmerald(HolderCompat.holder(effect), duration, xp);
    }

    /** {@code AdvancementProgress.getProgressText()}: the "done/total" text, a Component now (null while nothing counts). */
    public static String getProgressText(AdvancementProgress progress) {
        Component text = progress.getProgressText();
        return text == null ? null : text.getString();
    }

    /** {@code new ListCodec(codec)}: DataFixerUpper 8 asks for size bounds; 1.20.1's list had none. */
    public static com.mojang.serialization.codecs.ListCodec<?> newListCodec(com.mojang.serialization.Codec<?> element) {
        return new com.mojang.serialization.codecs.ListCodec<>(element, 0, Integer.MAX_VALUE);
    }

    /** Argument producer of the spectral arrow constructors (mc-calls.tsv {@code =args}): the stack the arrow is picked up as. */
    public static ItemStack spectralArrowStack(Level level) {
        return new ItemStack(net.minecraft.world.item.Items.SPECTRAL_ARROW);
    }
    /** Ids of vanilla triggers a mod built with the 1.20.1 id constructor; {@link MiscCompat#registerTrigger} registers them under that id. */
    static final java.util.Map<net.minecraft.advancements.CriterionTrigger<?>, net.minecraft.resources.Identifier> TRIGGER_IDS =
            java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /** {@code new KilledTrigger(id)}: 1.21.1 triggers carry no id (the registry names them); the id is kept for the registration that follows. */
    public static net.minecraft.advancements.criterion.KilledTrigger newKilledTrigger(net.minecraft.resources.Identifier id) {
        var trigger = new net.minecraft.advancements.criterion.KilledTrigger();
        TRIGGER_IDS.put(trigger, id);
        return trigger;
    }

    /** {@code new ItemUsedOnLocationTrigger(id)}, as {@link #newKilledTrigger}. */
    public static net.minecraft.advancements.criterion.ItemUsedOnLocationTrigger newItemUsedOnLocationTrigger(net.minecraft.resources.Identifier id) {
        var trigger = new net.minecraft.advancements.criterion.ItemUsedOnLocationTrigger();
        TRIGGER_IDS.put(trigger, id);
        return trigger;
    }

    /**
     * {@code new ItemUsedOnLocationTrigger.TriggerInstance(player, location, item)}, the item-on-block condition's constructor from 1.16
     * ({@code RightClickBlockWithItemTrigger.Instance}) to 1.19.2 ({@code ItemInteractWithBlockTrigger}): 1.19.4 folded the location and the item into one
     * loot context predicate, as vanilla's {@code itemUsedOnBlock(location, tool)} still builds it (a {@code LocationCheck} and a {@code MatchTool}). A
     * null or absent part checks nothing, as the old {@code ANY} did. The condition is marked as the item-used-on-block trigger's for advancement builders.
     */
    public static net.minecraft.advancements.criterion.ItemUsedOnLocationTrigger.TriggerInstance newItemUsedOnBlockInstance(
            net.minecraft.advancements.criterion.ContextAwarePredicate player, net.minecraft.advancements.criterion.LocationPredicate location,
            net.minecraft.advancements.criterion.ItemPredicate item) {
        java.util.List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> checks = new java.util.ArrayList<>(2);
        if (location != null) checks.add(new net.minecraft.world.level.storage.loot.predicates.LocationCheck(java.util.Optional.of(location),
                net.minecraft.core.BlockPos.ZERO));
        if (item != null) checks.add(new net.minecraft.world.level.storage.loot.predicates.MatchTool(java.util.Optional.of(item)));
        var instance = new net.minecraft.advancements.criterion.ItemUsedOnLocationTrigger.TriggerInstance(java.util.Optional.ofNullable(player),
                checks.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(net.minecraft.advancements.criterion.ContextAwarePredicate.create(
                        checks.toArray(new net.minecraft.world.level.storage.loot.predicates.LootItemCondition[0]))));
        return Round6Compat.condition(net.minecraft.advancements.CriteriaTriggers.ITEM_USED_ON_BLOCK.createCriterion(instance));
    }
}
