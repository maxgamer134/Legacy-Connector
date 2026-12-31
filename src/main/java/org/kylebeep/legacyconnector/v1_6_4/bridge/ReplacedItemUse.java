package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.function.Supplier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * A right click with a vanilla item that a mod of a numeric-id version replaced ({@link VanillaReplacements}). There was one item with that number, so a bucket
 * filled in the world was the mod's bucket and ran the mod's code (Aether 1.2.5 lights its portal from its own water bucket, Railcraft places its own carts).
 * Here the world hands out the game's item. Its stack becomes the mod's for the click and the game's again afterwards: cauldrons, recipes and other mods go on
 * seeing the item they know. A stack the player goes on using (a drawn bow) stays the mod's. On a block, a
 * stack that is not the one in the hand is used without touching the hand; a click into the air gives the mod the stack in the hand, whichever was asked.
 */
public final class ReplacedItemUse {
    private ReplacedItemUse() {}

    /** The click into the air, or null when no mod replaced the stack's item. */
    public static InteractionResultHolder<ItemStack> use(ItemStack stack, Level level, Player player, InteractionHand hand) {
        Item mods = VanillaReplacements.of(stack.getItem());
        return mods == null ? null : use(mods, stack, level, player, hand);
    }

    /** The click on a block, or null when no mod replaced the stack's item. */
    public static InteractionResult useOn(ItemStack stack, UseOnContext at) {
        Item mods = VanillaReplacements.of(stack.getItem());
        return mods == null ? null : useOn(mods, stack, at);
    }

    static InteractionResultHolder<ItemStack> use(Item mods, ItemStack stack, Level level, Player player, InteractionHand hand) {
        Item vanilla = stack.getItem();
        ItemStack own = stack.transmuteCopy(mods);
        var result = held(own, stack, player, hand, () -> own.use(level, player, hand));
        ItemStack left = result.getObject();
        if (player.isUsingItem() && player.getUseItem().is(mods)) return result;
        return new InteractionResultHolder<>(result.getResult(), left == own ? given(own, stack, vanilla) : left.is(mods) ? left.transmuteCopy(vanilla) : left);
    }

    static InteractionResult useOn(Item mods, ItemStack stack, UseOnContext at) {
        ItemStack own = stack.transmuteCopy(mods);
        var hit = new net.minecraft.world.phys.BlockHitResult(at.getClickLocation(), at.getClickedFace(), at.getClickedPos(), at.isInside());
        var there = new UseOnContext(at.getLevel(), at.getPlayer(), at.getHand(), own, hit);
        return held(own, stack, at.getPlayer(), at.getHand(), () -> own.useOn(there));
    }

    private static <T> T held(ItemStack own, ItemStack stack, Player player, InteractionHand hand, Supplier<T> click) {
        Item vanilla = stack.getItem();
        boolean fromHand = player != null && player.getItemInHand(hand) == stack;
        if (fromHand) put(player, hand, own);
        try {
            return click.get();
        } finally {
            if (!fromHand) {
                stack.applyComponents(own.getComponentsPatch());
                stack.setCount(own.getCount());
            }
            // what the mod put into the hand itself stays there; the count goes to the stack the caller holds
            boolean inHand = fromHand && player.getItemInHand(hand) == own;
            boolean goesOn = inHand && player.isUsingItem() && player.getUseItem().is(own.getItem());
            if (inHand && !goesOn) put(player, hand, given(own, stack, vanilla));
        }
    }

    /** {@code own} as the vanilla item: the stack the click began with, unless the mod changed more than its count. */
    private static ItemStack given(ItemStack own, ItemStack stack, Item vanilla) {
        if (!own.isEmpty() && !own.getComponentsPatch().equals(stack.getComponentsPatch())) return own.transmuteCopy(vanilla);
        stack.setCount(own.getCount());
        return stack;
    }

    /** Straight into the slot: a player's setItemInHand would count as taking up another item. */
    private static void put(Player player, InteractionHand hand, ItemStack stack) {
        var inventory = player.getInventory();
        if (hand == InteractionHand.OFF_HAND) inventory.offhand.set(0, stack);
        else inventory.items.set(inventory.selected, stack);
    }
}
