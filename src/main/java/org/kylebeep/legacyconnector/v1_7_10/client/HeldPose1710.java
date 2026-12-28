package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemUseAnimation;

/**
 * The flags 1.7.10's RenderPlayer set on its models from the item in the hand: {@code heldItemRight} 1 for an item and 3 for one that blocks, and
 * {@code aimedBow} for a drawn bow. Mods' pose hooks read them and build on the arm they raise.
 */
final class HeldPose1710 {
    private HeldPose1710() {}

    static void apply(ModelBiped model, LivingEntity holder) {
        var held = holder.getMainHandItem();
        boolean used = !held.isEmpty() && holder.isUsingItem() && holder.getUsedItemHand() == InteractionHand.MAIN_HAND;
        apply(model, !held.isEmpty(), used ? held.getUseAnimation() : ItemUseAnimation.NONE);
    }

    static void apply(ModelBiped model, boolean holds, ItemUseAnimation used) {
        model.heldItemRight = !holds ? 0 : used == ItemUseAnimation.BLOCK ? 3 : 1;
        model.aimedBow = holds && used == ItemUseAnimation.BOW;
    }
}
