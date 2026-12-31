package org.kylebeep.legacyconnector.client;

import net.minecraft.world.entity.LivingEntity;

/**
 * How long an item is in use, as 1.7.10 showed it to code that draws. There the use began while the client's tick handled the mouse and the same
 * tick counted it down before the next frame, so no frame ever saw a use of zero ticks. 1.21.1 also begins one between two ticks: when the server's
 * "is using" flag arrives after the player let go of the button already ({@code LocalPlayer.onSyncedDataUpdated}). A bow whose icon knew no
 * picture for zero ticks asked itself for one until the stack ran out. While a frame is drawn, such a use counts as one tick old.
 *
 * <p>The end differs too: Forge 1.7.10's client finished a use by itself in the tick after the count reached zero ({@code EntityPlayer.onUpdate},
 * {@code onItemUseFinish}). 1.21.1's client counts on below zero until the server says the use is over. A bow that picks its picture from the count
 * asked for one past the last. A use below zero is over for 1.7.10 code.
 */
public final class ItemUseFrame {
    private static boolean drawing;

    private ItemUseFrame() {}

    /** Set around {@code GameRenderer.render}, on the render thread. */
    public static void drawing(boolean now) {
        drawing = now;
    }

    /** {@code isUsingItem} for 1.7.10 code. */
    public static boolean using(LivingEntity user) {
        return user.isUsingItem() && !over(user);
    }

    /** {@code getUseItemRemainingTicks} for 1.7.10 code. */
    public static int remaining(LivingEntity user) {
        return over(user) ? 0 : user.getUseItemRemainingTicks() - younger(user);
    }

    /** {@code getTicksUsingItem} for 1.7.10 code. */
    public static int used(LivingEntity user) {
        return over(user) ? 0 : user.getTicksUsingItem() + younger(user);
    }

    private static boolean over(LivingEntity user) {
        return user.isUsingItem() && user.getUseItemRemainingTicks() < 0 && user.level().isClientSide;
    }

    private static int younger(LivingEntity user) {
        return drawing && user.level().isClientSide && user.isUsingItem() && user.getUseItemRemainingTicks() > 0 && user.getTicksUsingItem() == 0 ? 1 : 0;
    }
}
