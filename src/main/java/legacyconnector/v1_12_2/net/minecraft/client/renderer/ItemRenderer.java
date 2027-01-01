package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;

/**
 * 1.12.2 held-item renderer ({@code Minecraft.getItemRenderer()}): items in an entity's hands are drawn by the modern item renderer at
 * the legacy matrix; the first-person hands are the modern game's (its equip animation is reset through {@link #resetEquippedProgress}).
 */
public class ItemRenderer {
    private static ItemRenderer instance;
    private final Minecraft mc;

    public ItemRenderer(Minecraft mc) {
        this.mc = mc;
    }

    /** The game's ({@code Minecraft.getItemRenderer()}). */
    public static synchronized ItemRenderer mcc$instance() {
        if (instance == null) instance = new ItemRenderer(Minecraft.getMinecraft());
        return instance;
    }

    /** Phantom: the item renderer the held items are drawn with (redirected to {@link #mcc$get$itemRenderer}). */
    @Deprecated
    public RenderItem itemRenderer;

    public static RenderItem mcc$get$itemRenderer(ItemRenderer r) {
        return (r.mc == null ? Minecraft.getMinecraft() : r.mc).getRenderItem();
    }

    /** The game has one item renderer. */
    public static void mcc$set$itemRenderer(ItemRenderer r, RenderItem value) {
    }

    /** Draws what covers the view: the block the player's head is in, water, fire (the game's own, so its events are posted too). */
    public void renderOverlays(float partialTicks) {
        var game = net.minecraft.client.Minecraft.getInstance();
        var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
        if (game.player == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        GlStateManager.disableAlpha();
        try {
            net.minecraft.client.renderer.ScreenEffectRenderer.renderScreenEffect(game, pose == null ? new com.mojang.blaze3d.vertex.PoseStack() : pose);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing the view's overlays", e);
        }
        GlStateManager.enableAlpha();
    }

    public void renderItem(EntityLivingBase entityIn, ItemStack heldStack, ItemCameraTransforms.TransformType transform) {
        renderItemSide(entityIn, heldStack, transform, false);
    }

    public void renderItemSide(EntityLivingBase entitylivingbaseIn, ItemStack heldStack, ItemCameraTransforms.TransformType transform, boolean leftHanded) {
        if (heldStack == null || heldStack.isEmpty()) return;
        RenderItem.mcc$instance().renderItem(heldStack, entitylivingbaseIn, transform, leftHanded);
    }

    /**
     * The modern game draws the first-person hands and their items; this draws one hand at the current matrix, for a mod that cancelled
     * {@code RenderSpecificHandEvent} and placed the hand itself.
     */
    public void renderItemInFirstPerson(legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer player, float partialTicks, float pitch, EnumHand hand,
            float swingProgress, ItemStack stack, float equippedProgress) {
        if (hand == null) return;
        org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.renderHand(partialTicks, pitch, hand.mcc$modern(), swingProgress,
                stack == null ? net.minecraft.world.item.ItemStack.EMPTY : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack), equippedProgress);
    }

    /** Both hands with their items: a mod that draws over them ({@code RenderHandEvent}) cancels the game's and calls this itself. */
    public void renderItemInFirstPerson(float partialTicks) {
        org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.renderHands(partialTicks);
    }

    /** Replays the item's raise animation (after switching items or using one). */
    public void resetEquippedProgress(EnumHand hand) {
        if (hand != null) net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.itemUsed(hand.mcc$modern());
    }

    /** Empty: the modern hand renderer ticks itself, and a mod that calls this as well does not speed the hand up. */
    public void updateEquippedItem() {
    }

    /**
     * Phantom: the hotbar slot whose item the first-person hand shows, -1 before the first one ({@link #mcc$get$equippedItemSlot}). Forge moved
     * it into its hooks after 1.8, and NeoForge keeps it there.
     */
    @Deprecated
    public int equippedItemSlot;

    public static int mcc$get$equippedItemSlot(ItemRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.getInt(net.neoforged.neoforge.client.ClientHooks.class, null, "slotMainHand");
    }

    public static void mcc$set$equippedItemSlot(ItemRenderer r, int value) {
        org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.neoforged.neoforge.client.ClientHooks.class, null, "slotMainHand", value);
    }

    /** Phantom: the stack the first-person hand shows in the main hand (the modern hand renderer's). */
    @Deprecated
    public ItemStack itemStackMainHand;

    public static ItemStack mcc$get$itemStackMainHand(ItemRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.shownStack(false));
    }

    public static void mcc$set$itemStackMainHand(ItemRenderer r, ItemStack value) {
    }

    /** Phantom: the stack the first-person hand shows in the off hand (the modern hand renderer's). */
    @Deprecated
    public ItemStack itemStackOffHand;

    public static ItemStack mcc$get$itemStackOffHand(ItemRenderer r) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.shownStack(true));
    }

    public static void mcc$set$itemStackOffHand(ItemRenderer r, ItemStack value) {
    }

    /** Phantom: how far the hand is raised (0 lowered, 1 up), the modern hand renderer's mainHandHeight. */
    @Deprecated
    public float equippedProgressMainHand;

    public static float mcc$get$equippedProgressMainHand(ItemRenderer r) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.mainHandHeight;
    }

    public static void mcc$set$equippedProgressMainHand(ItemRenderer r, float value) {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.mainHandHeight = value;
    }

    /** Phantom: how far the hand is raised (0 lowered, 1 up), the modern hand renderer's oMainHandHeight. */
    @Deprecated
    public float prevEquippedProgressMainHand;

    public static float mcc$get$prevEquippedProgressMainHand(ItemRenderer r) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.oMainHandHeight;
    }

    public static void mcc$set$prevEquippedProgressMainHand(ItemRenderer r, float value) {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.oMainHandHeight = value;
    }

    /** Phantom: how far the hand is raised (0 lowered, 1 up), the modern hand renderer's offHandHeight. */
    @Deprecated
    public float equippedProgressOffHand;

    public static float mcc$get$equippedProgressOffHand(ItemRenderer r) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.offHandHeight;
    }

    public static void mcc$set$equippedProgressOffHand(ItemRenderer r, float value) {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.offHandHeight = value;
    }

    /** Phantom: how far the hand is raised (0 lowered, 1 up), the modern hand renderer's oOffHandHeight. */
    @Deprecated
    public float prevEquippedProgressOffHand;

    public static float mcc$get$prevEquippedProgressOffHand(ItemRenderer r) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.oOffHandHeight;
    }

    public static void mcc$set$prevEquippedProgressOffHand(ItemRenderer r, float value) {
        net.minecraft.client.Minecraft.getInstance().gameRenderer.itemInHandRenderer.oOffHandHeight = value;
    }

    /** How far a held map is tilted towards the viewer for a pitch (looking down raises it into view). */
    public float getMapAngleFromPitch(float pitch) {
        float f = 1.0F - pitch / 45.0F + 0.1F;
        f = Math.max(0.0F, Math.min(1.0F, f));
        return -(float) Math.cos(f * (float) Math.PI) * 0.5F + 0.5F;
    }

    /** The local player's bare arm on one side, drawn at the current matrix by the modern hand renderer. */
    public void renderArmFirstPerson(float equipProgress, float swingProgress, legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide side) {
        if (side != null) org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.renderArm(equipProgress, swingProgress, side.mcc$modern());
    }

    /** Both arms as they hold a map, at the current matrix. */
    public void renderArms() {
        org.kylebeep.legacyconnector.v1_12_2.client.Hands1122.renderMapArms();
    }

    /** The place of the hand's item in the view, {@code equip} of the way down (0: raised). */
    private void transformSideFirstPerson(legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide hand, float equip) {
        int side = hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT ? 1 : -1;
        GlStateManager.translate(side * 0.56F, -0.52F + equip * -0.6F, -0.72F);
    }

    /** The turn of the hand's item during a swing. */
    private void transformFirstPerson(legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide hand, float swing) {
        int side = hand == legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT ? 1 : -1;
        float f = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(swing * swing * (float) Math.PI);
        GlStateManager.rotate(side * (45.0F + f * -20.0F), 0.0F, 1.0F, 0.0F);
        float g = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(swing) * (float) Math.PI);
        GlStateManager.rotate(side * g * -20.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(g * -80.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(side * -45.0F, 0.0F, 1.0F, 0.0F);
    }
}
