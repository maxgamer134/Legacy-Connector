package org.kylebeep.legacyconnector.v1_12_2.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.entity.HumanoidArm;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2 first-person hand pieces ({@code ItemRenderer.renderArmFirstPerson}, {@code renderArms}, the held stacks) drawn by the modern
 * hand renderer's own private methods, at the legacy matrix of the current draw. Missing methods (another mapping) draw nothing.
 */
public final class Hands1122 {
    private static Method renderPlayerArm, renderMapHand, renderArmWithItem;
    private static Field mainHandItem, offHandItem;
    /** Main hand then off hand: the last tick's height, this tick's, and whether the pair of held items shows the hand (a drawn bow hides the other). */
    private static final Field[] OLD_HEIGHT = new Field[2], HEIGHT = new Field[2], SHOWN = new Field[2];
    private static Method whichHands;
    private static boolean reflected;

    private Hands1122() {
    }

    private static synchronized void reflect() {
        if (reflected) return;
        reflected = true;
        Class<?> c = ItemInHandRenderer.class;
        try {
            renderPlayerArm = c.getDeclaredMethod("renderPlayerArm", com.mojang.blaze3d.vertex.PoseStack.class, net.minecraft.client.renderer.MultiBufferSource.class,
                    int.class, float.class, float.class, HumanoidArm.class);
            renderPlayerArm.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            renderPlayerArm = null;
        }
        try {
            renderMapHand = c.getDeclaredMethod("renderMapHand", com.mojang.blaze3d.vertex.PoseStack.class, net.minecraft.client.renderer.MultiBufferSource.class,
                    int.class, HumanoidArm.class);
            renderMapHand.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            renderMapHand = null;
        }
        try {
            renderArmWithItem = c.getDeclaredMethod("renderArmWithItem", net.minecraft.client.player.AbstractClientPlayer.class, float.class, float.class,
                    net.minecraft.world.InteractionHand.class, float.class, net.minecraft.world.item.ItemStack.class, float.class,
                    com.mojang.blaze3d.vertex.PoseStack.class, net.minecraft.client.renderer.MultiBufferSource.class, int.class);
            renderArmWithItem.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            renderArmWithItem = null;
        }
        try {
            mainHandItem = c.getDeclaredField("mainHandItem");
            mainHandItem.setAccessible(true);
            offHandItem = c.getDeclaredField("offHandItem");
            offHandItem.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mainHandItem = offHandItem = null;
        }
        try {
            String[] old = {"oMainHandHeight", "oOffHandHeight"}, now = {"mainHandHeight", "offHandHeight"}, shown = {"renderMainHand", "renderOffHand"};
            Method which = c.getDeclaredMethod("evaluateWhichHandsToRender", net.minecraft.client.player.LocalPlayer.class);
            which.setAccessible(true);
            for (int i = 0; i < 2; i++) {
                (OLD_HEIGHT[i] = c.getDeclaredField(old[i])).setAccessible(true);
                (HEIGHT[i] = c.getDeclaredField(now[i])).setAccessible(true);
                (SHOWN[i] = which.getReturnType().getDeclaredField(shown[i])).setAccessible(true);
            }
            whichHands = which;
        } catch (ReflectiveOperationException | RuntimeException e) {
            whichHands = null;
        }
    }

    private static int light() {
        var mc = Minecraft.getInstance();
        return mc.player == null ? RenderContext.light() : mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
    }

    /** The bare arm of the local player on one side, raised by {@code equipProgress} and swinging by {@code swingProgress}. */
    public static void renderArm(float equipProgress, float swingProgress, HumanoidArm side) {
        var pose = RenderContext.pose();
        var mc = Minecraft.getInstance();
        if (pose == null || mc.player == null || mc.gameRenderer == null || side == null) return;
        reflect();
        if (renderPlayerArm == null) return;
        try {
            renderPlayerArm.invoke(mc.gameRenderer.itemInHandRenderer, pose, RenderContext.buffers(), light(), equipProgress, swingProgress, side);
        } catch (ReflectiveOperationException | RuntimeException e) {
            RenderErrors1122.report("drawing the first-person arm", e);
        }
    }

    /**
     * 1.12's {@code renderItemInFirstPerson(player, partialTicks, pitch, hand, swing, stack, equipProgress)}: the arm and the item as the game draws a
     * hand, at the current matrix (a mod that cancelled {@code RenderSpecificHandEvent} to place the hand itself draws it again through this).
     * Not through the event: the modern game fires it before this method.
     */
    public static void renderHand(float partialTicks, float pitch, net.minecraft.world.InteractionHand hand, float swing, net.minecraft.world.item.ItemStack stack,
            float equip) {
        var pose = RenderContext.pose();
        var mc = Minecraft.getInstance();
        if (pose == null || mc.player == null || mc.gameRenderer == null || stack == null) return;
        reflect();
        if (renderArmWithItem == null) return;
        try {
            renderArmWithItem.invoke(mc.gameRenderer.itemInHandRenderer, mc.player, partialTicks, pitch, hand, swing, stack, equip, pose, RenderContext.buffers(), light());
        } catch (ReflectiveOperationException | RuntimeException e) {
            RenderErrors1122.report("drawing a first-person hand", e);
        }
    }

    /**
     * 1.12's {@code renderItemInFirstPerson(partialTicks)}: each hand the held items show, after its {@code RenderSpecificHandEvent}, at the current
     * matrix. Called from a {@code RenderHandEvent}, whose matrix has the arm's sway already. That event is posted once per frame, so the events of
     * the hands drawn here do not start it again.
     */
    public static void renderHands(float partialTicks) {
        var pose = RenderContext.pose();
        var mc = Minecraft.getInstance();
        if (pose == null || mc.player == null || mc.gameRenderer == null) return;
        reflect();
        if (whichHands == null || renderArmWithItem == null) return;
        var renderer = mc.gameRenderer.itemInHandRenderer;
        var player = mc.player;
        float pitch = net.minecraft.util.Mth.lerp(partialTicks, player.xRotO, player.getXRot());
        var swinging = player.swingingArm == null ? net.minecraft.world.InteractionHand.MAIN_HAND : player.swingingArm;
        try {
            Object which = whichHands.invoke(null, player);
            for (var hand : net.minecraft.world.InteractionHand.values()) {
                int i = hand.ordinal();
                if (!SHOWN[i].getBoolean(which)) continue;
                float swing = swinging == hand ? player.getAttackAnim(partialTicks) : 0.0F;
                float equip = 1.0F - net.minecraft.util.Mth.lerp(partialTicks, OLD_HEIGHT[i].getFloat(renderer), HEIGHT[i].getFloat(renderer));
                var stack = shownStack(i == 1);
                if (net.neoforged.neoforge.client.ClientHooks.renderSpecificFirstPersonHand(hand, pose, RenderContext.buffers(), light(), partialTicks, pitch,
                        swing, equip, stack)) continue;
                renderHand(partialTicks, pitch, hand, swing, stack, equip);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            RenderErrors1122.report("drawing the first-person hands", e);
        }
    }

    /** What {@link #renderHands} needs of the modern hand renderer is there (tested). */
    static boolean handsFound() {
        reflect();
        return whichHands != null && renderArmWithItem != null && mainHandItem != null;
    }

    /** Both arms holding a map (1.12's {@code renderArms}): turned to face the map, unless the player is invisible. */
    public static void renderMapArms() {
        var pose = RenderContext.pose();
        var mc = Minecraft.getInstance();
        if (pose == null || mc.player == null || mc.gameRenderer == null || mc.player.isInvisible()) return;
        reflect();
        if (renderMapHand == null) return;
        pose.pushPose();
        try {
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90.0F));
            int light = light();
            renderMapHand.invoke(mc.gameRenderer.itemInHandRenderer, pose, RenderContext.buffers(), light, HumanoidArm.RIGHT);
            renderMapHand.invoke(mc.gameRenderer.itemInHandRenderer, pose, RenderContext.buffers(), light, HumanoidArm.LEFT);
        } catch (ReflectiveOperationException | RuntimeException e) {
            RenderErrors1122.report("drawing the map arms", e);
        } finally {
            pose.popPose();
        }
    }

    /** The stack the hand renderer shows in a hand (it lags behind the inventory while the equip animation runs). */
    public static net.minecraft.world.item.ItemStack shownStack(boolean offHand) {
        var mc = Minecraft.getInstance();
        if (mc.gameRenderer == null) return net.minecraft.world.item.ItemStack.EMPTY;
        reflect();
        Field f = offHand ? offHandItem : mainHandItem;
        try {
            if (f != null && f.get(mc.gameRenderer.itemInHandRenderer) instanceof net.minecraft.world.item.ItemStack s) return s;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // fall back to the inventory
        }
        if (mc.player == null) return net.minecraft.world.item.ItemStack.EMPTY;
        return offHand ? mc.player.getOffhandItem() : mc.player.getMainHandItem();
    }
}
