package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 1.7.10's first-person item matrix, for {@code IItemRenderer}s drawing {@code EQUIPPED_FIRST_PERSON}: they are tuned to it
 * (Thaumcraft's Thaumometer undoes it to hold the device in front of the camera) and land off screen from the modern item
 * display transform. The pose of a hand is captured where NeoForge posts {@link RenderHandEvent} (camera bob and arm sway
 * applied, as in 1.7.10 before {@code renderItemInFirstPerson} placed the item), and the item is placed from it the 1.7.10 way.
 * 1.7.10 had the right hand alone; the left one holds the mirror image.
 */
public final class FirstPersonPose {
    /**
     * What a hand is drawn with this frame. {@code raised}: 1 = fully up. {@code vanillaHand}: whether vanilla places its item itself (no mod cancelled
     * the hand to draw it in its own place).
     */
    private record Hand(Matrix4f pose, Matrix3f normal, InteractionHand which, float raised, float swing, long frame, boolean vanillaHand) {}

    private static final Hand NONE = new Hand(new Matrix4f(), new Matrix3f(), InteractionHand.MAIN_HAND, 1.0F, 0.0F, -1, false);
    /** By the side of the body. */
    private static Hand right = NONE, left = NONE;

    private FirstPersonPose() {}

    private record Kept(Hand right, Hand left) {}

    static void hand(PoseStack pose, InteractionHand which, boolean leftSide, float raised, float swing, boolean vanillaHand) {
        Hand hand = new Hand(new Matrix4f(pose.last().pose()), new Matrix3f(pose.last().normal()), which, raised, swing, now(), vanillaHand);
        if (leftSide) left = hand;
        else right = hand;
    }

    /** Whether the main hand of the player looked through is the left one. */
    private static boolean mainIsLeft() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && mc.player != null && mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
    }

    /**
     * The hand is drawn from {@code callers} now, by a mod that calls {@code renderItemInFirstPerson} itself (mostly in place of the game's): 1.7.10 went on
     * from the matrix it was called with. {@code raised}: 1 = fully up. To be ended with {@link #end}.
     */
    public static Object begin(PoseStack callers, float swung, float raised) {
        Kept kept = new Kept(right, left);
        hand(callers, InteractionHand.MAIN_HAND, mainIsLeft(), raised, swung, true);
        return kept;
    }

    public static void end(Object before) {
        Kept kept = (Kept) before;
        right = kept.right;
        left = kept.left;
    }

    private static long now() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null ? 0 : mc.getFrameTimeNs(); // null: a test
    }

    private static boolean registered;

    /** The stack the first person shows for the main hand's: the one a mod put into {@code ItemRenderer.itemToRender}. */
    public static net.minecraft.world.item.ItemStack shown(net.minecraft.world.item.ItemStack held) {
        if (!registered) return held;
        var renderer = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer;
        return renderer == null || renderer.itemRenderer == null ? held : renderer.itemRenderer.mcc$shown(held);
    }

    public static void register() {
        registered = true;
        // last, cancelled events too: a mod that draws the hand itself (Create's Extendo Grip holds the item at the grip's tip) cancels it
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, RenderHandEvent.class, e -> {
            // modern 0 = raised, 1.7.10 1 = raised
            hand(e.getPoseStack(), e.getHand(), (e.getHand() == InteractionHand.MAIN_HAND) == mainIsLeft(), 1.0F - e.getEquipProgress(), e.getSwingProgress(), !e.isCanceled());
        });
    }

    /** How far the item held on that side is raised, 1.7.10's {@code equippedProgress}. */
    public static float equipProgress(boolean leftSide) {
        return (leftSide ? left : right).raised;
    }

    /** The same for the main hand, on whichever side it is. */
    static float mainEquipProgress() {
        return equipProgress(mainIsLeft());
    }

    /**
     * Replaces the pose with 1.7.10's first-person item matrix, up to Forge's {@code renderEquippedItem}. False when this
     * frame's hand pose is unknown or a mod draws the hand in its own place (the caller keeps its pose and the modern transform: the matrix
     * starts from the hand's pose and would pull the item back to where the bare hand holds it).
     */
    public static boolean apply(PoseStack pose, boolean turned, boolean leftSide) {
        Hand hand = leftSide ? left : right;
        if (hand.frame != now() || !hand.vanillaHand) return false;
        pose.last().pose().set(hand.pose);
        pose.last().normal().set(hand.normal);
        if (leftSide) pose.scale(-1.0F, 1.0F, 1.0F);
        // ItemRenderer.renderItemInFirstPerson: an item in use (eaten, drunk, blocking, drawn) does not sway with the swing
        var player = net.minecraft.client.Minecraft.getInstance() == null ? null : net.minecraft.client.Minecraft.getInstance().player;
        var use = player != null && player.isUsingItem() && player.getUsedItemHand() == hand.which ? player.getUseItem() : null;
        UseAnim anim = use == null || use.isEmpty() ? null : use.getUseAnimation();
        float remaining = 0.0F;
        int duration = 1;
        if (anim != null) {
            float partial = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
            remaining = player.getUseItemRemainingTicks() - partial + 1.0F;
            duration = Math.max(1, use.getUseDuration(player));
        }
        place(pose, hand.swing, hand.raised, anim, remaining, duration, turned);
        return true;
    }

    /**
     * The steps of {@code renderItemInFirstPerson} from the hand's pose to Forge's {@code renderEquippedItem}. {@code anim} is null when nothing is in use;
     * {@code left} is the use count left (partial ticks included); {@code turned} is the item's {@code shouldRotateAroundWhenRendering}.
     */
    static void place(PoseStack pose, float swing, float equipProgress, UseAnim anim, float left, int duration, boolean turned) {
        float f6 = Mth.sin(swing * Mth.PI);
        float f7 = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        // eating and drinking raise the item to the mouth and shake it
        if (anim == UseAnim.EAT || anim == UseAnim.DRINK) {
            float done = 1.0F - left / duration;
            float rest = 1.0F - done;
            rest = rest * rest * rest;
            rest = rest * rest * rest;
            rest = rest * rest * rest;
            float raise = 1.0F - rest;
            pose.translate(0.0F, Mth.abs(Mth.cos(left / 4.0F * Mth.PI) * 0.1F) * (done > 0.2F ? 1 : 0), 0.0F);
            pose.translate(raise * 0.6F, -raise * 0.5F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(raise * 90.0F));
            pose.mulPose(Axis.XP.rotationDegrees(raise * 10.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(raise * 30.0F));
        } else if (anim == null) {
            pose.translate(-f7 * 0.4F, Mth.sin(Mth.sqrt(swing) * Mth.PI * 2.0F) * 0.2F, -f6 * 0.2F);
        }
        pose.translate(0.7F * 0.8F, -0.65F * 0.8F - (1.0F - equipProgress) * 0.6F, -0.9F * 0.8F);
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.sin(swing * swing * Mth.PI) * 20.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-f7 * 20.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-f7 * 80.0F));
        pose.scale(0.4F, 0.4F, 0.4F);
        if (anim == UseAnim.BLOCK) {
            // a sword held up to block
            pose.translate(-0.5F, 0.2F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(30.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-80.0F));
            pose.mulPose(Axis.YP.rotationDegrees(60.0F));
        } else if (anim == UseAnim.BOW) {
            // a bow raised to the middle of the view, trembling and stretched as it is drawn
            pose.mulPose(Axis.ZP.rotationDegrees(-18.0F));
            pose.mulPose(Axis.YP.rotationDegrees(-12.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-8.0F));
            pose.translate(-0.9F, 0.2F, 0.0F);
            float drawn = duration - left;
            float pull = drawn / 20.0F;
            pull = Math.min(1.0F, (pull * pull + pull * 2.0F) / 3.0F);
            if (pull > 0.1F) pose.translate(0.0F, Mth.sin((drawn - 0.1F) * 1.3F) * 0.01F * (pull - 0.1F), 0.0F);
            pose.translate(0.0F, 0.0F, pull * 0.1F);
            pose.mulPose(Axis.ZP.rotationDegrees(-335.0F));
            pose.mulPose(Axis.YP.rotationDegrees(-50.0F));
            pose.translate(0.0F, 0.5F, 0.0F);
            pose.scale(1.0F, 1.0F, 1.0F + pull * 0.2F);
            pose.translate(0.0F, -0.5F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(50.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(335.0F));
        }
        // fishing rods and the like are turned to face the other way
        if (turned) pose.mulPose(Axis.YP.rotationDegrees(180.0F));
    }
}
