package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import net.minecraft.world.entity.Mob;

/** The look helper over the mob's modern look control (ticked by the mob, unless a mod subclass replaces it). */
public class EntityLookHelper {
    protected final EntityLiving entity;
    /* 1.12's private fields, phantoms over the values below (the accessors at the end): the game's own looks change them too. */
    @Deprecated
    protected float deltaLookYaw;
    @Deprecated
    protected float deltaLookPitch;
    @Deprecated
    protected boolean isLooking;
    @Deprecated
    protected double posX;
    @Deprecated
    protected double posY;
    @Deprecated
    protected double posZ;
    /* what was set through this helper: all a mod's subclass has, whose looks the modern control never hears of */
    private float mcc$deltaLookYaw;
    private float mcc$deltaLookPitch;
    private boolean mcc$isLooking;
    private double mcc$posX;
    private double mcc$posY;
    private double mcc$posZ;

    public EntityLookHelper(EntityLiving entity) {
        this.entity = entity;
    }

    private Mob mob() {
        return entity.mcc$entity instanceof Mob m ? m : null;
    }

    private boolean vanilla() {
        return getClass() == EntityLookHelper.class;
    }

    public void setLookPositionWithEntity(Entity target, float deltaYaw, float deltaPitch) {
        if (target == null) return;
        mcc$posX = target.mcc$x();
        mcc$posY = target instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l.mcc$y() + l.getEyeHeight() : mcc$middle(target);
        mcc$posZ = target.mcc$z();
        mcc$deltaLookYaw = deltaYaw;
        mcc$deltaLookPitch = deltaPitch;
        mcc$isLooking = true;
        Mob m = mob();
        if (m == null || !vanilla()) return;
        if (target.mcc$entity != null) m.getLookControl().setLookAt(target.mcc$entity, deltaYaw, deltaPitch);
        else m.getLookControl().setLookAt(mcc$posX, mcc$posY, mcc$posZ, deltaYaw, deltaPitch); // the fields read the control
    }

    private static double mcc$middle(Entity target) {
        var box = target.getEntityBoundingBox();
        return (box.minY + box.maxY) / 2.0D;
    }

    public void setLookPosition(double x, double y, double z, float deltaYaw, float deltaPitch) {
        mcc$posX = x;
        mcc$posY = y;
        mcc$posZ = z;
        mcc$deltaLookYaw = deltaYaw;
        mcc$deltaLookPitch = deltaPitch;
        mcc$isLooking = true;
        Mob m = mob();
        if (m != null && vanilla()) m.getLookControl().setLookAt(x, y, z, deltaYaw, deltaPitch);
    }

    /** Turns the head towards the look position. The mob does it each tick; a mod that calls it turns the head once more. */
    public void onUpdateLook() {
        if (vanilla()) {
            Mob m = mob();
            if (m != null) m.getLookControl().tick();
            return;
        }
        var l = entity;
        legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$set$rotationPitch(l, 0.0F);
        if (mcc$isLooking) {
            mcc$isLooking = false;
            double dx = mcc$posX - l.mcc$x();
            double dy = mcc$posY - (l.mcc$y() + l.getEyeHeight());
            double dz = mcc$posZ - l.mcc$z();
            double dist = Math.sqrt(dx * dx + dz * dz);
            float yaw = (float) (Math.atan2(dz, dx) * (180D / Math.PI)) - 90.0F;
            float pitch = (float) -(Math.atan2(dy, dist) * (180D / Math.PI));
            legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$set$rotationPitch(l, updateRotation(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$rotationPitch(l), pitch, mcc$deltaLookPitch));
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$set$rotationYawHead(l,
                    updateRotation(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$rotationYawHead(l), yaw, mcc$deltaLookYaw));
        } else {
            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$set$rotationYawHead(l,
                    updateRotation(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$rotationYawHead(l),
                            legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$renderYawOffset(l), 10.0F));
        }
    }

    private float updateRotation(float current, float target, float max) {
        float f = net.minecraft.util.Mth.wrapDegrees(target - current);
        if (f > max) f = max;
        if (f < -max) f = -max;
        return current + f;
    }

    /** The modern control whose values these are: the game's own helper has one, a mod's subclass keeps its own values. */
    private net.minecraft.world.entity.ai.control.LookControl mcc$control() {
        Mob m = mob();
        return vanilla() && m != null ? m.getLookControl() : null;
    }

    private static float mcc$speed(net.minecraft.world.entity.ai.control.LookControl control, String name) {
        return org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.get(net.minecraft.world.entity.ai.control.LookControl.class, control, name) instanceof Float f ? f : 0.0F;
    }

    private static void mcc$write(net.minecraft.world.entity.ai.control.LookControl control, String name, Object value) {
        if (control != null) org.kylebeep.legacyconnector.v1_12_2.client.Fields1122.set(net.minecraft.world.entity.ai.control.LookControl.class, control, name, value);
    }

    public boolean getIsLooking() {
        return mcc$get$isLooking(this);
    }

    public double getLookPosX() {
        return mcc$get$posX(this);
    }

    public double getLookPosY() {
        return mcc$get$posY(this);
    }

    public double getLookPosZ() {
        return mcc$get$posZ(this);
    }

    public static boolean mcc$get$isLooking(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? control.isLookingAtTarget() : h.mcc$isLooking;
    }

    public static void mcc$set$isLooking(EntityLookHelper h, boolean value) {
        h.mcc$isLooking = value;
        mcc$write(h.mcc$control(), "lookAtCooldown", value ? 2 : 0);
    }

    public static double mcc$get$posX(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? control.getWantedX() : h.mcc$posX;
    }

    public static void mcc$set$posX(EntityLookHelper h, double value) {
        h.mcc$posX = value;
        mcc$write(h.mcc$control(), "wantedX", value);
    }

    public static double mcc$get$posY(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? control.getWantedY() : h.mcc$posY;
    }

    public static void mcc$set$posY(EntityLookHelper h, double value) {
        h.mcc$posY = value;
        mcc$write(h.mcc$control(), "wantedY", value);
    }

    public static double mcc$get$posZ(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? control.getWantedZ() : h.mcc$posZ;
    }

    public static void mcc$set$posZ(EntityLookHelper h, double value) {
        h.mcc$posZ = value;
        mcc$write(h.mcc$control(), "wantedZ", value);
    }

    public static float mcc$get$deltaLookYaw(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? mcc$speed(control, "yMaxRotSpeed") : h.mcc$deltaLookYaw;
    }

    public static void mcc$set$deltaLookYaw(EntityLookHelper h, float value) {
        h.mcc$deltaLookYaw = value;
        mcc$write(h.mcc$control(), "yMaxRotSpeed", value);
    }

    public static float mcc$get$deltaLookPitch(EntityLookHelper h) {
        var control = h.mcc$control();
        return control != null ? mcc$speed(control, "xMaxRotAngle") : h.mcc$deltaLookPitch;
    }

    public static void mcc$set$deltaLookPitch(EntityLookHelper h, float value) {
        h.mcc$deltaLookPitch = value;
        mcc$write(h.mcc$control(), "xMaxRotAngle", value);
    }
}
