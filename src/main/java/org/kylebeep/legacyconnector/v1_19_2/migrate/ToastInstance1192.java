package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.util.Mth;

/**
 * Minecraft 1.18.2-1.19.2's {@code ToastComponent.ToastInstance}, which mods that replace the toast component (a toast-control mod, advancement
 * plaques) subclass and draw themselves. 1.18.2's is one toast in one of five slots ({@code (component, toast)}, {@link #render(int, int, PoseStack)}
 * at a slot index); 1.19.2's is a toast's slot range ({@code (component, toast, firstSlotIndex, slotCount)}, {@link #render(int, PoseStack)}).
 * 1.21.1 keeps the slot range in a package-private class with private animation fields and a {@code GuiGraphicsExtractor} render, which a mod's subclass can
 * neither extend nor read. Forward stage C renames the old class to this one ({@code forward/1.19.2/mc-classes.tsv}); the component's old
 * {@code visible} array (1.18.2) or list (1.19.2) is {@link Toasts1192#visible} or {@link Toasts1192#visibleList}, apart from vanilla's own list.
 * Fields and methods keep the old names, so a mod's subclass (its own animation, timing or layout) reads and overrides them as it did.
 */
public class ToastInstance1192<T extends Toast> {
    private static final long ANIMATION_TIME = 600L;

    /** The component that holds this instance (the old inner class's outer instance). */
    protected final ToastComponent component;
    public final T toast;
    public long animationTime = -1L;
    public long visibleTime = -1L;
    public Toast.Visibility visibility = Toast.Visibility.SHOW;
    /** 1.19.2: the first slot of the toast's range (1.18.2's instances: 0, drawn at the index {@link #render(int, int, PoseStack)} is given). */
    public final int index;
    /** 1.19.2: how many slots the toast takes. */
    public final int slotCount;

    /** 1.18.2's instance of one slot. */
    public ToastInstance1192(ToastComponent component, T toast) {
        this(component, toast, 0, 1);
    }

    /** 1.19.2's instance of a slot range. */
    public ToastInstance1192(ToastComponent component, T toast, int firstSlotIndex, int slotCount) {
        this.component = component;
        this.toast = toast;
        this.index = firstSlotIndex;
        this.slotCount = slotCount;
    }

    public T getToast() {
        return toast;
    }

    protected float getVisibility(long time) {
        float f = Mth.clamp((float) (time - animationTime) / (float) ANIMATION_TIME, 0.0F, 1.0F);
        f *= f;
        return visibility == Toast.Visibility.HIDE ? 1.0F - f : f;
    }

    /**
     * Draws the toast in slot {@code index} at the right edge of a screen {@code width} wide; true once it has slid out (the component then frees the
     * slot). 1.19.2 moved the model-view matrix; the 1.21.1 toast draws through a {@code GuiGraphicsExtractor}, so this moves its pose instead.
     */
    public boolean render(int width, int index, PoseStack poseStack) {
        return draw(width, (float) (index * toast.height()), (float) (800 + index), poseStack);
    }

    /** 1.19.2's render: the toast at its first slot (32 pixels a slot, as 1.19.2 and 1.21.1 lay them out); true once it has slid out. */
    public boolean render(int width, PoseStack poseStack) {
        return draw(width, (float) (index * 32), (float) (800 + index), poseStack);
    }

    private boolean draw(int width, float y, float z, PoseStack poseStack) {
        long now = Util.getMillis();
        if (animationTime == -1L) {
            animationTime = now;
            visibility.playSound(component.getMinecraft().getSoundManager());
        }
        if (visibility == Toast.Visibility.SHOW && now - animationTime <= ANIMATION_TIME) visibleTime = now;
        GuiGraphicsExtractor g = Gui1192.graphics(poseStack);
        g.pose().pushPose();
        g.pose().translate((float) width - (float) toast.width() * getVisibility(now), y, z);
        Toast.Visibility next = toast.render(g, component, now - visibleTime);
        g.pose().popPose();
        if (next != visibility) {
            animationTime = now - (long) ((int) ((1.0F - getVisibility(now)) * ANIMATION_TIME));
            visibility = next;
            visibility.playSound(component.getMinecraft().getSoundManager());
        }
        return visibility == Toast.Visibility.HIDE && now - animationTime > ANIMATION_TIME;
    }
}
