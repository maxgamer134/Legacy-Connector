package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * The item in the left hand of a player a mod's own renderer draws. 1.7.10 had no such hand, so {@code RenderPlayer} knows none, and the game's own layers do
 * not run for such a player: a shield or torch there was held and not seen. It sits where the game holds it.
 */
public final class OffHand1710 {
    private OffHand1710() {}

    private static ItemStack held(Object player) {
        return player instanceof Player p ? p.getOffhandItem() : ItemStack.EMPTY;
    }

    /**
     * Raises the left arm as {@code RenderPlayer} did the right one: a little for an item, further while it blocks. Returns the models it did that to. One a
     * mod raised itself stays.
     */
    public static List<ModelBiped> raise(Object player, ModelBiped... models) {
        return raiseBy(height(held(player), player instanceof Player p && p.getUsedItemHand() == InteractionHand.OFF_HAND && p.getUseItemRemainingTicks() > 0), models);
    }

    /** What {@code heldItemLeft} is for that item: 1.7.10's {@code heldItemRight}. */
    static int height(ItemStack stack, boolean inUse) {
        return stack.isEmpty() ? 0 : inUse && stack.getUseAnimation() == UseAnim.BLOCK ? 3 : 1;
    }

    static List<ModelBiped> raiseBy(int height, ModelBiped... models) {
        var raised = new ArrayList<ModelBiped>(models.length);
        if (height == 0) return raised;
        for (ModelBiped m : models) {
            if (m == null || m.heldItemLeft != 0) continue;
            m.heldItemLeft = height;
            raised.add(m);
        }
        return raised;
    }

    /** Draws it in the arm, which is posed already. */
    public static void render(Object player, ModelRenderer leftArm) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        inHand(held(player), leftArm, stack -> mc.getItemRenderer().renderStatic((Player) player, stack, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, true,
                RenderContext.pose(), RenderContext.buffers(), (net.minecraft.world.level.Level) (Object) mc.level, RenderContext.light(), RenderContext.overlay(), 0));
    }

    /** ItemInHandLayer's place for the left hand. */
    static void inHand(ItemStack stack, ModelRenderer leftArm, Consumer<ItemStack> draw) {
        if (stack.isEmpty() || leftArm == null || RenderContext.pose() == null) return;
        RenderContext.push();
        try {
            leftArm.postRender(0.0625F);
            org.kylebeep.legacyconnector.v1_8_9.bridge.HeldBlockGrip189.inArm(stack, net.minecraft.world.entity.HumanoidArm.LEFT); // a 1.8 mod's block
            RenderContext.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
            RenderContext.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            RenderContext.translate(-1.0F / 16.0F, 0.125F, -0.625F);
            draw.accept(stack);
        } finally {
            RenderContext.pop();
        }
    }
}
