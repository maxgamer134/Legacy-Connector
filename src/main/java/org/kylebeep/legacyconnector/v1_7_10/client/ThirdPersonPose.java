package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;

/**
 * 1.7.10's third-person item matrix, for {@code IItemRenderer}s drawing {@code EQUIPPED}: they are tuned to it, and from the
 * modern item display transform a held gun floated beside the hand, turned and sized wrongly (#338). The modern pose is
 * walked back to the arm bone ({@code ItemInHandLayer} and the item model's display transform undone), then placed as
 * {@code RenderPlayer.renderEquippedItems} did; {@code ForgeHooksClient.renderEquippedItem} adds the rest on a matrix of its own.
 * 1.7.10 had the right hand alone; the left one holds the mirror image. {@code block3d} is what the renderer asked for ({@link #asBlock}).
 */
final class ThirdPersonPose {
    private ThirdPersonPose() {}

    static void apply(PoseStack pose, net.minecraft.world.item.ItemStack stack, Item item, boolean block3d, boolean left) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        apply(pose, item, block3d, left, applied -> mc.getItemRenderer().getModel(stack, mc.level, null, 0)
                .applyTransform(left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, applied, left));
    }

    /**
     * Whether an item whose renderer asks for {@code BLOCK_3D} is held like a block: {@code RenderPlayer} did so with any item, {@code RenderBiped}
     * asked first whether it is a block's item, so a mob holds another one as a flat thing.
     */
    static boolean asBlock(Object holder, Item item, boolean block3d) {
        return block3d && (item instanceof ItemBlock || !(holder instanceof net.minecraft.world.entity.LivingEntity) || holder instanceof net.minecraft.world.entity.player.Player);
    }

    /** {@code shown}: the display transform of the item's model. */
    static void apply(PoseStack pose, Item item, boolean block3d, boolean left, java.util.function.Consumer<PoseStack> shown) {
        var applied = new PoseStack();
        // ItemInHandLayer, from the arm bone to the item
        applied.mulPose(Axis.XP.rotationDegrees(-90.0F));
        applied.mulPose(Axis.YP.rotationDegrees(180.0F));
        applied.translate((left ? -1 : 1) / 16.0F, 0.125F, -0.625F);
        // ItemRenderer: the model's display transform, then the model's corner
        shown.accept(applied);
        applied.translate(-0.5F, -0.5F, -0.5F);
        pose.mulPose(new Matrix4f(applied.last().pose()).invert());
        if (left) pose.scale(-1.0F, 1.0F, 1.0F);

        // RenderPlayer.renderEquippedItems (RenderBiped placed mobs' items the same way)
        pose.translate(-0.0625F, 0.4375F, 0.0625F);
        if (block3d || isBlockIn3d(item)) {
            float s = 0.375F;
            pose.translate(0.0F, 0.1875F, -0.3125F);
            pose.mulPose(Axis.XP.rotationDegrees(20.0F));
            pose.mulPose(Axis.YP.rotationDegrees(45.0F));
            pose.scale(-s, -s, s);
        } else if (item.isFull3D()) {
            float s = 0.625F;
            if (item.shouldRotateAroundWhenRendering()) {
                pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
                pose.translate(0.0F, -0.125F, 0.0F);
            }
            pose.translate(0.0F, 0.1875F, 0.0F);
            pose.scale(s, -s, s);
            pose.mulPose(Axis.XP.rotationDegrees(-100.0F));
            pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        } else {
            float s = 0.375F;
            pose.translate(0.25F, 0.1875F, -0.1875F);
            pose.scale(s, s, s);
            pose.mulPose(Axis.ZP.rotationDegrees(60.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(20.0F));
        }
    }

    /** The block on a head: from the modern head layer's place back to the head's joint, then as {@code renderEquippedItems} of RenderPlayer and RenderBiped. */
    static void head(PoseStack pose, net.minecraft.world.item.ItemStack stack, Item item, boolean block3d) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var applied = new PoseStack();
        mc.getItemRenderer().getModel(stack, mc.level, null, 0).applyTransform(ItemDisplayContext.HEAD, applied, false);
        applied.translate(-0.5F, -0.5F, -0.5F);
        pose.mulPose(new Matrix4f(applied.last().pose()).invert());
        fromHead(pose, block3d || isBlockIn3d(item));
    }

    /** From where CustomHeadLayer draws the model (a quarter block up, half turned, 0.625 and y up). */
    static void fromHead(PoseStack pose, boolean block3d) {
        if (block3d) {
            pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        } else {
            pose.scale(1.6F, -1.6F, -1.6F);
            pose.mulPose(Axis.YP.rotationDegrees(180.0F));
            pose.translate(0.0F, 0.25F, 0.0F);
        }
    }

    private static boolean isBlockIn3d(Item item) {
        if (!(item instanceof ItemBlock ib)) return false;
        Block block = ib.mcc$block();
        return block != null && RenderBlocks.renderItemIn3d(block.getRenderType());
    }
}
