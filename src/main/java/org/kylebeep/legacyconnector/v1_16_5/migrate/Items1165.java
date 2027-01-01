package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Random;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.neoforged.neoforge.common.ItemAbilities;
import org.kylebeep.legacyconnector.v1_19_2.migrate.UsingTick1192;

/**
 * Forge 36's {@code IForgeItem}/{@code IForgeItemStack} methods and the 1.16 {@code Item} fields that later versions renamed or moved into item
 * components, called on an item or a stack (forward stage A1).
 */
public final class Items1165 {
    private Items1165() {}

    private static final Random RANDOM = new Random();

    /** {@code Item.random} (1.16's shared random of every item; 1.17 removed it). */
    public static Random random() {
        return RANDOM;
    }

    /** {@code item.maxDamage}: the stack component since 1.20.5; the item's default stack answers it. */
    public static int maxDamage(Item item) {
        return item.components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
    }

    /** {@code item.isShield(stack, entity)} / {@code stack.isShield(entity)}: NeoForge asks whether the stack can block like a shield. */
    public static boolean isShield(Item item, ItemStack stack, LivingEntity entity) {
        // a 1.16 item's own override (marked Hooks1165.Shield) answers first
        Boolean own = Hooks1165.shieldAbility(stack, ItemAbilities.SHIELD_BLOCK, entity);
        return own != null ? own : stack.canPerformAction(ItemAbilities.SHIELD_BLOCK);
    }

    public static boolean isShield(ItemStack stack, LivingEntity entity) {
        return isShield(stack.getItem(), stack, entity);
    }

    /** {@code stack.getItemEnchantability()}: the item's enchantment value for that stack. */
    public static int enchantability(ItemStack stack) {
        return stack.getItem().getEnchantmentValue(stack);
    }

    /** {@code item.onUsingTick(stack, entity, count)}: the item's own, else Forge's default. */
    public static void usingTick(Item item, ItemStack stack, LivingEntity entity, int count) {
        UsingTick1192.tick(item, stack, entity, count);
    }

    /** {@code stack.onUsingTick(entity, count)}. */
    public static void usingTick(ItemStack stack, LivingEntity entity, int count) {
        UsingTick1192.tick(stack.getItem(), stack, entity, count);
    }

    /** {@code super.onUsingTick(...)}: Forge's default did nothing. */
    public static void usingTickDefault(Item item, ItemStack stack, LivingEntity entity, int count) {
    }

    /** {@code item.getSmeltingExperience(stack)}: Forge 36's default, -1 (the recipe's experience counts); 1.17 dropped the hook. */
    public static float smeltingExperience(Item item, ItemStack stack) {
        return -1;
    }

    /** {@code stack.getBurnTime()}: the fuel time, for any recipe type. */
    public static int burnTime(ItemStack stack) {
        return stack.getBurnTime(null);
    }

    /** {@code stack.hasAdventureModePlaceTagForBlock(tags, block)}: the stack's {@code can_place_on} component (1.20.5); the tag set is the level's own. */
    public static boolean canPlaceOn(ItemStack stack, Object tags, BlockInWorld block) {
        AdventureModePredicate p = stack.get(DataComponents.CAN_PLACE_ON);
        return p != null && p.test(block);
    }

    /** {@code stack.hasAdventureModeBreakTagForBlock(tags, block)}: the stack's {@code can_break} component. */
    public static boolean canBreak(ItemStack stack, Object tags, BlockInWorld block) {
        AdventureModePredicate p = stack.get(DataComponents.CAN_BREAK);
        return p != null && p.test(block);
    }

    /**
     * {@code stack.deserializeNBT(tag)} (Forge 36's {@code INBTSerializable}): the stack took the tag of the saved stack (its item and count stayed). The
     * saved stack is read as the layer reads every legacy item tag, and its components replace the stack's own when it is the same item.
     */
    public static void deserializeNBT(ItemStack stack, net.minecraft.nbt.CompoundTag tag) {
        if (stack.isEmpty() || tag == null) return;
        ItemStack read = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(tag);
        var bound = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS;
        var caps = bound.isBound() ? stack.get(bound.get()) : null;
        if (stack.getComponents() instanceof net.minecraft.core.component.PatchedDataComponentMap map)
            map.restorePatch(!read.isEmpty() && read.is(stack.getItem()) ? read.getComponentsPatch() : net.minecraft.core.component.DataComponentPatch.EMPTY);
        if (!bound.isBound()) return;
        // the capabilities took the saved data when the saved stack had any, and else kept what they had
        if (caps != null && !stack.has(bound.get())) stack.set(bound.get(), caps);
        else if (stack.has(bound.get())) legacyconnector.v1_20_1.Caps1201.readAgain(stack);
    }

    /** Bridge result of a Forge 36 {@code getBurnTime(stack)} override: -1 left the decision to the vanilla fuel list (the item's fuel data map entry). */
    public static int burnResult(int result, Object item) {
        return result >= 0 ? result : org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat.burnResult(result, new ItemStack((net.minecraft.world.item.Item) item), null);
    }

    /** {@code super.getBurnTime(stack)}: Forge 36's own answer, -1 for "the vanilla value". */
    public static int noBurnTime(Object item, ItemStack stack) {
        return -1;
    }

    /** Forge's {@code IForgeItem.getItem()} (until Forge 36): the item an interface that extends it is implemented by. */
    public static net.minecraft.world.item.Item extensionItem(Object item) {
        return (net.minecraft.world.item.Item) item;
    }

    /** 1.16's {@code hopper.entityInside(entity)}: an item fell into the hopper. */
    public static void hopperEntityInside(net.minecraft.world.level.block.entity.HopperBlockEntity hopper, net.minecraft.world.entity.Entity entity) {
        net.minecraft.world.level.block.entity.HopperBlockEntity.entityInside(hopper.getLevel(), hopper.getBlockPos(), hopper.getBlockState(), entity, hopper);
    }

    /** {@code limiter.applyAsInt(count)}: the count within the bounds of a 1.16 loot function, which are plain numbers. */
    public static int limit(net.minecraft.world.level.storage.loot.IntRange bounds, int count) {
        return bounds.clamp(null, count);
    }
}
