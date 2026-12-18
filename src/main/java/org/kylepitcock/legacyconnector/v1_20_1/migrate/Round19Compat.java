package org.kylepitcock.legacyconnector.v1_20_1.migrate;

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
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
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

    /** {@code GameTestHelper.makeMockPlayer()}: the 1.20.1 mock player was a creative one. */
    public static Player makeMockPlayer(GameTestHelper helper) {
        return helper.makeMockPlayer(GameType.CREATIVE);
    }

    /** {@code WrittenBookItem.makeSureTagIsValid(tag)}, the 1.20.1 check of a written book's NBT: pages as strings, a title of at most 32 characters, an author. */
    public static boolean makeSureWrittenBookTagIsValid(CompoundTag tag) {
        if (!makeSureWritableBookTagIsValid(tag)) return false;
        if (!tag.contains("title", Tag.TAG_STRING)) return false;
        return tag.getString("title").length() <= 32 && tag.contains("author", Tag.TAG_STRING);
    }

    /** {@code WritableBookItem.makeSureTagIsValid(tag)}: a page list whose pages are at most 32767 characters. */
    public static boolean makeSureWritableBookTagIsValid(CompoundTag tag) {
        if (tag == null || !tag.contains("pages", Tag.TAG_LIST)) return false;
        ListTag pages = tag.getList("pages", Tag.TAG_STRING);
        for (int i = 0; i < pages.size(); i++) if (pages.getString(i).length() > 32767) return false;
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
    static final java.util.Map<net.minecraft.advancements.CriterionTrigger<?>, net.minecraft.resources.ResourceLocation> TRIGGER_IDS =
            java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /** {@code new KilledTrigger(id)}: 1.21.1 triggers carry no id (the registry names them); the id is kept for the registration that follows. */
    public static net.minecraft.advancements.critereon.KilledTrigger newKilledTrigger(net.minecraft.resources.ResourceLocation id) {
        var trigger = new net.minecraft.advancements.critereon.KilledTrigger();
        TRIGGER_IDS.put(trigger, id);
        return trigger;
    }

    /** {@code new ItemUsedOnLocationTrigger(id)}, as {@link #newKilledTrigger}. */
    public static net.minecraft.advancements.critereon.ItemUsedOnLocationTrigger newItemUsedOnLocationTrigger(net.minecraft.resources.ResourceLocation id) {
        var trigger = new net.minecraft.advancements.critereon.ItemUsedOnLocationTrigger();
        TRIGGER_IDS.put(trigger, id);
        return trigger;
    }
}
