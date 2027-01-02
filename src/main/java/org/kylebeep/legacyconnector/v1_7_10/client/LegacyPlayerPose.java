package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.client.PoseLeftovers;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;
import org.slf4j.LoggerFactory;

/**
 * 1.7.10 posed the player and the armor over it with the same {@code ModelBiped.setRotationAngles}, so a pose a mod patched
 * into that method (flying, aiming) moved both. Here the armor is a legacy model and the player a modern one: the legacy pose
 * is computed once with and once without the patched hooks, and the parts the hooks moved are given to the player's model
 * too. The parts they leave alone keep the game's pose.
 * Only the angles and places the mod changed are copied, so a pose newer than the old game (swimming, gliding, a crossbow) stays where the mod does
 * not pose. Changed means different from the old pose with and without the arms' idle breathing: a mod that writes the walking swing again itself
 * changed nothing.
 */
public final class LegacyPlayerPose {
    private static final float EPSILON = 1.0E-4F;
    private static ModelBiped hooked;
    private static ModelBiped plain;
    private static ModelBiped still;
    private static ModelBiped fresh;
    private static int failures;

    private LegacyPlayerPose() {}

    public static void apply(Player player, PlayerModel<?> body, float swing, float amount, float age, float yaw, float pitch) {
        if (failures > 20) return;
        ModelBiped shown = EventBridge1710.shownPlayerModel();
        if (!wanted(player) && !raised(shown)) return;
        try {
            if (hooked == null) {
                hooked = new ModelBiped(0.0F);
                plain = new ModelBiped(0.0F);
                still = new ModelBiped(0.0F);
                fresh = new ModelBiped(0.0F);
            }
            var legacy = EntityBridge.wrap(player);
            amount = swing(amount, player.getFallFlyingTicks(), (float) player.getDeltaMovement().lengthSqr());
            for (ModelBiped m : new ModelBiped[] {hooked, plain, still}) {
                m.isSneak = player.isCrouching();
                m.isRiding = player.isPassenger() && (player.getVehicle() == null || player.getVehicle().shouldRiderSit());
                m.isChild = false;
                m.onGround = body.attackTime;
                HeldPose1710.apply(m, player);
                m.heldItemLeft = player.getOffhandItem().isEmpty() ? 0 : 1;
            }
            raise(shown, hooked);
            // both start from the same state: a hook may move a part the vanilla pose never resets
            reset(hooked, plain, still);
            showAll(hooked);
            // ModelBiped.render's first hook (Legends' renderBipedPre hides the head, hat, body or limbs of a player wearing a suit that draws the whole body itself)
            if (CoremodSites.Client.RENDER_PRE.active()) CoremodSites.Client.RENDER_PRE.fire(hooked, legacy, swing, amount, age, yaw, pitch, 0.0625F);
            hooked.setRotationAngles(swing, amount, age, yaw, pitch, 0.0625F, legacy);
            // and what a coremod does in render() once the pose is set (Advanced Lightsabers' two-handed grip)
            if (CoremodSites.Client.RENDER_POSED.active()) CoremodSites.Client.RENDER_POSED.fire(hooked, legacy, swing, amount, age, yaw, pitch, 0.0625F);
            plain.mcc$poseWithoutHooks(swing, amount, age, yaw, pitch, 0.0625F, legacy);
            still.mcc$poseWithoutSway(swing, amount, age, yaw, pitch, 0.0625F, legacy);
            boolean moved = copy(hooked.bipedHead, plain.bipedHead, still.bipedHead, body.head);
            moved |= copy(hooked.bipedBody, plain.bipedBody, still.bipedBody, body.body);
            moved |= copy(hooked.bipedRightArm, plain.bipedRightArm, still.bipedRightArm, body.rightArm);
            moved |= copy(hooked.bipedLeftArm, plain.bipedLeftArm, still.bipedLeftArm, body.leftArm);
            moved |= copy(hooked.bipedRightLeg, plain.bipedRightLeg, still.bipedRightLeg, body.rightLeg);
            moved |= copy(hooked.bipedLeftLeg, plain.bipedLeftLeg, still.bipedLeftLeg, body.leftLeg);
            hide(hooked.bipedHead, body.head);
            hide(hooked.bipedHeadwear, body.hat);
            hide(hooked.bipedBody, body.body);
            hide(hooked.bipedBody, body.jacket);
            hide(hooked.bipedRightArm, body.rightArm);
            hide(hooked.bipedRightArm, body.rightSleeve);
            hide(hooked.bipedLeftArm, body.leftArm);
            hide(hooked.bipedLeftArm, body.leftSleeve);
            hide(hooked.bipedRightLeg, body.rightLeg);
            hide(hooked.bipedRightLeg, body.rightPants);
            hide(hooked.bipedLeftLeg, body.leftLeg);
            hide(hooked.bipedLeftLeg, body.leftPants);
            if (moved) {
                body.hat.copyFrom(body.head);
                body.jacket.copyFrom(body.body);
                body.rightSleeve.copyFrom(body.rightArm);
                body.leftSleeve.copyFrom(body.leftArm);
                body.rightPants.copyFrom(body.rightLeg);
                body.leftPants.copyFrom(body.leftLeg);
            }
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) LoggerFactory.getLogger("LegacyConnector/Render").warn("Legacy pose of the player model failed", e);
        }
    }

    /**
     * Whether a {@code RenderPlayerEvent.Pre} handler raised an arm of the player's model. 1.7.10's RenderPlayer set only {@code heldItemRight} after that
     * event, and {@code aimedBow} only to true: a second weapon a handler puts in the left hand ({@code heldItemLeft}) or a pair of guns it aims stayed.
     */
    static boolean raised(ModelBiped shown) {
        return shown != null && (shown.heldItemLeft != 0 || shown.aimedBow);
    }

    /** Gives the pose what the handler set, see {@link #raised}. */
    static void raise(ModelBiped shown, ModelBiped posed) {
        if (shown == null) return;
        if (shown.heldItemLeft != 0) posed.heldItemLeft = shown.heldItemLeft;
        posed.aimedBow |= shown.aimedBow;
    }

    private static ModelRenderer[] parts(ModelBiped m) {
        return new ModelRenderer[] {m.bipedHead, m.bipedHeadwear, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg};
    }

    /**
     * Puts the legacy model where the player's model is drawn while {@code draw} runs. 1.7.10 posed the renderer's model before
     * {@code RenderPlayerEvent.Specials}, whose handlers hang things on its parts ({@code bipedLeftArm.postRender}: a second weapon, a pack on the back).
     */
    public static void whilePosed(ModelBiped legacy, PlayerModel<?> modern, Runnable draw) {
        if (legacy == null || modern == null) {
            draw.run();
            return;
        }
        ModelRenderer[] parts = parts(legacy);
        ModelPart[] from = {modern.head, modern.hat, modern.body, modern.rightArm, modern.leftArm, modern.rightLeg, modern.leftLeg};
        float[][] before = new float[parts.length][];
        for (int i = 0; i < parts.length; i++) {
            ModelRenderer p = parts[i];
            if (p == null) continue; // a handler took it out
            before[i] = new float[] {p.rotationPointX, p.rotationPointY, p.rotationPointZ, p.rotateAngleX, p.rotateAngleY, p.rotateAngleZ};
            place(p, from[i].x, from[i].y, from[i].z, from[i].xRot, from[i].yRot, from[i].zRot);
        }
        try {
            draw.run();
        } finally {
            for (int i = 0; i < parts.length; i++) {
                float[] b = before[i];
                if (b != null) place(parts[i], b[0], b[1], b[2], b[3], b[4], b[5]);
            }
        }
    }

    private static void place(ModelRenderer part, float x, float y, float z, float xRot, float yRot, float zRot) {
        part.rotationPointX = x;
        part.rotationPointY = y;
        part.rotationPointZ = z;
        part.rotateAngleX = xRot;
        part.rotateAngleY = yRot;
        part.rotateAngleZ = zRot;
    }

    /** A coremod patched the pose method, or the player wears legacy armor (whose mod may animate its wearer). */
    private static boolean wanted(Player player) {
        if (CoremodSites.Client.ANGLES_PRE.listed() || CoremodSites.Client.ANGLES_POST.listed() || CoremodSites.Client.RENDER_POSED.listed()
                || CoremodSites.Client.RENDER_PRE.listed() || PlayerExtras.any()) return true;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (LegacyArmorLayer.legacyArmor(player, slot)) return true;
        }
        return false;
    }

    private static void showAll(ModelBiped m) {
        for (ModelRenderer part : new ModelRenderer[] {m.bipedHead, m.bipedHeadwear, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg}) {
            part.isHidden = false;
            part.showModel = true;
        }
    }

    /** A part the hooks hid on the legacy model is hidden on the player's modern model as well (the modern model only ever gets parts hidden, vanilla shows them again each frame). */
    private static void hide(ModelRenderer legacy, ModelPart out) {
        if (legacy.isHidden || !legacy.showModel) out.visible = false;
    }

    private static void reset(ModelBiped... models) {
        for (ModelBiped m : models) {
            set(m.bipedHead, fresh.bipedHead);
            set(m.bipedBody, fresh.bipedBody);
            set(m.bipedRightArm, fresh.bipedRightArm);
            set(m.bipedLeftArm, fresh.bipedLeftArm);
            set(m.bipedRightLeg, fresh.bipedRightLeg);
            set(m.bipedLeftLeg, fresh.bipedLeftLeg);
        }
    }

    private static void set(ModelRenderer part, ModelRenderer from) {
        part.rotateAngleX = from.rotateAngleX;
        part.rotateAngleY = from.rotateAngleY;
        part.rotateAngleZ = from.rotateAngleZ;
        part.rotationPointX = from.rotationPointX;
        part.rotationPointY = from.rotationPointY;
        part.rotationPointZ = from.rotationPointZ;
    }

    /**
     * The walking swing the old pose is computed with. 1.21.1 damps the swing of a player gliding for more than a few ticks; the old game had no
     * elytra, so its formula gets the damped amount.
     */
    public static float swing(float amount, int glidingTicks, float speedSquared) {
        if (glidingTicks <= 4) return amount;
        float f = speedSquared / 0.2F;
        f = f * f * f;
        return f < 1.0F ? amount : amount / f;
    }

    static boolean copy(ModelRenderer hooked, ModelRenderer plain, ModelRenderer still, ModelPart out) {
        boolean moved = false;
        if (changed(hooked.rotateAngleX, plain.rotateAngleX, still.rotateAngleX)) {
            out.xRot = hooked.rotateAngleX;
            moved = true;
        }
        if (changed(hooked.rotateAngleY, plain.rotateAngleY, still.rotateAngleY)) {
            out.yRot = hooked.rotateAngleY;
            moved = true;
        }
        if (changed(hooked.rotateAngleZ, plain.rotateAngleZ, still.rotateAngleZ)) {
            out.zRot = hooked.rotateAngleZ;
            moved = true;
        }
        if (changed(hooked.rotationPointX, plain.rotationPointX, still.rotationPointX)) {
            out.x = hooked.rotationPointX;
            moved = true;
        }
        if (changed(hooked.rotationPointY, plain.rotationPointY, still.rotationPointY)) {
            out.y = hooked.rotationPointY;
            moved = true;
        }
        if (changed(hooked.rotationPointZ, plain.rotationPointZ, still.rotationPointZ)) {
            out.z = hooked.rotationPointZ;
            moved = true;
        }
        if (moved) PoseLeftovers.wrote(out);
        return moved;
    }

    private static boolean changed(float hooked, float plain, float still) {
        return differs(hooked, plain) && differs(hooked, still);
    }

    private static boolean differs(float a, float b) {
        return Math.abs(a - b) > EPSILON;
    }
}
