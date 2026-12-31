package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_7_10.client.SlotLight;

/**
 * Where an item in a slot is, for item renderers of 1.15 to 1.19.2. {@code ItemRenderer.renderGuiItem} kept the slot's place and size in the model-view matrix
 * and drew with a new pose stack, so an item renderer could draw another model of its item (a flat icon in the slot, the full model in the hand) through
 * {@code ItemRenderer.render} with a new stack of its own and land in the slot. Since 1.20 the place is in the pose stack handed to the renderer and nowhere
 * else: the icon was drawn at the screen's corner, about a pixel large, and the slot looked empty.
 *
 * <p>While such a renderer draws a slot, a model it draws through a stack that is not the one it was given gets the slot's place in front of that stack's.</p>
 */
public final class SlotStacks1165 {
    /** The slot being drawn (render thread), or null. */
    private static SlotStacks1165 slot;

    private final Matrix4f place;
    private final Matrix3f normal;
    private final Matrix4f modelView;
    /** The stacks that hold the slot's place already: the one the renderer was given, and its own while a model is drawn through them. */
    private final List<PoseStack> placed = new ArrayList<>(2);

    private SlotStacks1165(PoseStack given, Matrix4fc modelView) {
        place = new Matrix4f(given.last().pose());
        normal = new Matrix3f(given.last().normal());
        this.modelView = new Matrix4f(modelView);
        placed.add(given);
    }

    /** Whether {@link #draw} has anything to do for this item. */
    public static boolean concerns(ItemStack stack, ItemDisplayContext context, BakedModel model) {
        if (!RenderSystem.isOnRenderThread()) return false;
        if (slot != null) return true;
        return context == ItemDisplayContext.GUI && !stack.isEmpty() && model.isCustomRenderer() && placedByMatrix(stack.getItem())
                && !SlotLight.perspective(RenderSystem.getProjectionMatrix());
    }

    /** {@code ItemRenderer.render} of an item {@link #concerns} answered for; {@code original} draws it with the stack it gets. */
    public static void draw(PoseStack pose, MultiBufferSource buffers, Consumer<PoseStack> original) {
        draw(pose, buffers, RenderSystem.getModelViewMatrix(), original);
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, Matrix4fc modelView, Consumer<PoseStack> original) {
        SlotStacks1165 current = slot;
        if (current == null) {
            slot = new SlotStacks1165(pose, modelView);
            try {
                original.accept(pose);
            } finally {
                slot = null;
            }
        } else if (current.holds(pose) || !(buffers instanceof MultiBufferSource.BufferSource)) {
            // vertices a mod collects for itself (no buffer source of the game) never saw the model-view matrix
            original.accept(pose);
        } else {
            current.through(pose, modelView, original);
        }
    }

    private boolean holds(PoseStack pose) {
        for (PoseStack p : placed) if (p == pose) return true;
        return false;
    }

    private void through(PoseStack pose, Matrix4fc now, Consumer<PoseStack> original) {
        pose.pushPose();
        placed.add(pose);
        try {
            PoseStack.Pose last = pose.last();
            // what the renderer did to the model-view matrix since came after the slot's place: M * place * (M^-1 * now) * pose, drawn under now
            Matrix4f since = new Matrix4f(modelView).invert().mul(now);
            Matrix4f front = new Matrix4f(since).invert().mul(place).mul(since);
            last.pose().set(front.mul(last.pose()));
            last.normal().set(new Matrix3f(normal).mul(last.normal()));
            original.accept(pose);
        } finally {
            placed.remove(placed.size() - 1);
            pose.popPose();
        }
    }

    private static final Map<Item, Boolean> BY_MATRIX = new IdentityHashMap<>();

    private static boolean placedByMatrix(Item item) {
        return BY_MATRIX.computeIfAbsent(item, i -> placedByMatrix(Forge1201Runtime.sourceVersion(BuiltInRegistries.ITEM.getKey(i).getNamespace())));
    }

    /** The versions whose item renderer kept a slot's place in the model-view matrix and gave a pose stack (1.14.4's got none: {@code Render1144.itemRender}). */
    static boolean placedByMatrix(String source) {
        return switch (source) {
            case "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.2", "1.19.2" -> true;
            default -> false;
        };
    }
}
