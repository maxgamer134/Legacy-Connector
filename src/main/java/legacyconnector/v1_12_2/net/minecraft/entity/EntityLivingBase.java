package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122;

/**
 * 1.12.2 living entity: health, held items and equipment, potion effects, attributes, combat and the living hooks a host runs
 * (onLivingUpdate, damageEntity, onDeath, travel, ...). Held and equipped stacks are live ({@link LiveStacks1122}): a mod that shrinks
 * the stack in a hand changes the hand.
 */
public abstract class EntityLivingBase extends Entity {
    /** Vanilla's data keys of living entities: their values are the modern entity's (see {@link org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122}). */
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Byte> HAND_STATES = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(6, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, EntityLivingBase.class, (byte) 0, e -> {
        var l = e.mcc$living();
        if (l == null || !l.isUsingItem()) return (byte) 0;
        return (byte) (l.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND ? 3 : 1);
    }, null);
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Float> HEALTH = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.always(7, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, EntityLivingBase.class, 0.0F, e -> e.mcc$living() != null ? e.mcc$living().getHealth() : e.mcc$own().health,
            (e, v) -> {
                if (e.mcc$living() != null) e.mcc$living().setHealth(v);
                else e.mcc$own().health = v;
            });
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> POTION_EFFECTS = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(8, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, EntityLivingBase.class, 0,
            e -> net.minecraft.world.item.alchemy.PotionContents.getColorOptional(e.mcc$living().getActiveEffects()).orElse(0), null);
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> HIDE_PARTICLES = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.of(9, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, EntityLivingBase.class, false,
            e -> !e.mcc$living().getActiveEffects().isEmpty() && net.minecraft.world.entity.LivingEntity.areAllEffectsAmbient(e.mcc$living().getActiveEffects()),
            null);
    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> ARROW_COUNT_IN_ENTITY = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.always(10, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, EntityLivingBase.class, 0, e -> e.mcc$living() != null ? e.mcc$living().getArrowCount() : e.mcc$own().arrows,
            (e, v) -> {
                if (e.mcc$living() != null) e.mcc$living().setArrowCount(v);
                else e.mcc$own().arrows = v;
            });

    @Deprecated
    public float rotationYawHead;
    private float mcc$local_rotationYawHead;
    @Deprecated
    public float prevRotationYawHead;
    private float mcc$local_prevRotationYawHead;
    @Deprecated
    public float renderYawOffset;
    private float mcc$local_renderYawOffset;
    @Deprecated
    public float prevRenderYawOffset;
    private float mcc$local_prevRenderYawOffset;
    @Deprecated
    public int hurtTime;
    private int mcc$local_hurtTime;
    @Deprecated
    public int maxHurtTime;
    @Deprecated
    public int deathTime;
    private int mcc$local_deathTime;
    @Deprecated
    public float moveForward;
    private float mcc$local_moveForward;
    @Deprecated
    public float moveStrafing;
    private float mcc$local_moveStrafing;
    @Deprecated
    public float moveVertical;
    private float mcc$local_moveVertical;
    @Deprecated
    public boolean isSwingInProgress;
    private boolean mcc$local_isSwingInProgress;
    @Deprecated
    public float swingProgress;
    private float mcc$local_swingProgress;
    @Deprecated
    public float prevSwingProgress;
    private float mcc$local_prevSwingProgress;
    @Deprecated
    public int swingProgressInt;
    private int mcc$local_swingProgressInt;
    @Deprecated
    public EnumHand swingingHand;
    @Deprecated
    public float limbSwing;
    private float mcc$local_limbSwing;
    @Deprecated
    public float limbSwingAmount;
    private float mcc$local_limbSwingAmount;
    @Deprecated
    public float prevLimbSwingAmount;
    private float mcc$local_prevLimbSwingAmount;
    @Deprecated
    public boolean isJumping;
    private boolean mcc$local_isJumping;
    @Deprecated
    public float jumpMovementFactor;
    private float mcc$local_jumpMovementFactor = 0.02F;
    @Deprecated
    public int recentlyHit;
    @Deprecated
    public int maxHurtResistantTime;
    @Deprecated
    public float attackedAtYaw;
    @Deprecated
    public int arrowHitTimer;
    @Deprecated
    public float cameraPitch;
    @Deprecated
    public float prevCameraPitch;
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer attackingPlayer;
    @Deprecated
    public boolean dead;
    private boolean mcc$local_dead;
    @Deprecated
    public float onGroundSpeedFactor;
    private float mcc$local_onGroundSpeedFactor;
    @Deprecated
    public float prevOnGroundSpeedFactor;
    private float mcc$local_prevOnGroundSpeedFactor;

    /** Phantom field: the modern idle time, which a player nearby and damage set back to 0 and the despawn rules read. */
    @Deprecated
    protected int idleTime;
    private int mcc$idle;

    public static int mcc$get$idleTime(EntityLivingBase e) {
        return e.mcc$living() != null ? e.mcc$living().getNoActionTime() : e.mcc$idle;
    }

    public static void mcc$set$idleTime(EntityLivingBase e, int v) {
        if (e.mcc$living() != null) e.mcc$living().setNoActionTime(v);
        else e.mcc$idle = v;
    }
    /** Phantom field: the score a player gets for the kill, {@link #mcc$get$scoreValue}. */
    @Deprecated
    protected int scoreValue;
    /** Phantom: the damage of the last hit ({@link #mcc$get$lastDamage}); the next one counts only for what it does more. */
    @Deprecated
    protected float lastDamage;
    /** Phantom: {@link #getActiveItemStack}. */
    @Deprecated
    protected ItemStack activeItemStack;
    /** Phantom: the ticks left of the item use ({@link #mcc$get$activeItemStackUseCount}). */
    @Deprecated
    protected int activeItemStackUseCount;

    private legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap mcc$attributeMap;
    private DamageSource mcc$lastDamageSource;

    public EntityLivingBase(World world) {
        super(world);
        // A vanilla view reaches this World constructor through the bridge's existing-entity binding.
        // Its native attributes may belong to another mod; constructor defaults are only for new entities.
        if (!mcc$existingNativeView()) try {
            applyEntityAttributes();
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("applyEntityAttributes of {} failed: {}", getClass().getName(), e.toString());
        }
        if (mcc$entity == null || mcc$entity instanceof LivingEntity && mcc$hosted()) mcc$startHealth();
        mcc$set$preventEntitySpawning(this, true);
    }

    private static final java.util.Set<String> mcc$startHealthFailed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The original constructor's {@code setHealth(getMaxHealth())}: the mob's own override runs in it. One that fails there (it would have ended the
     * original game) does not keep the mob from being made.
     */
    private void mcc$startHealth() {
        try {
            setHealth(getMaxHealth());
        } catch (RuntimeException | LinkageError e) {
            if (mcc$startHealthFailed.add(getClass().getName()))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("setHealth of {} failed in its constructor (reported once)", getClass().getName(), e);
            if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h) h.mcc$superSetHealth(getMaxHealth());
            else if (mcc$entity == null) mcc$own().health = getMaxHealth();
        }
    }

    protected EntityLivingBase(LivingEntity modern) {
        super(modern);
    }

    /** What it knows of itself while no entity of the game stands behind it; null when one does. No initialiser: a mod's setters are called before it would run. */
    private org.kylebeep.legacyconnector.v1_12_2.entity.LivingWithoutHost1122 mcc$own;

    private org.kylebeep.legacyconnector.v1_12_2.entity.LivingWithoutHost1122 mcc$own() {
        if (mcc$own == null) mcc$own = new org.kylebeep.legacyconnector.v1_12_2.entity.LivingWithoutHost1122();
        return mcc$own;
    }

    /** Whether it lives in a world on the server's side without an entity of the game. */
    private boolean mcc$ownServer() {
        if (mcc$entity != null) return false;
        var world = mcc$get$world(this);
        return world != null && !world.isRemote;
    }

    /** What the game's entity gets: its maximum before its health, the effects' own changes only once. */
    @Override
    protected void mcc$carried() {
        super.mcc$carried();
        var own = mcc$own;
        var l = mcc$living();
        if (own == null || l == null) return;
        mcc$own = null;
        var byEffects = new java.util.HashSet<java.util.UUID>();
        for (var potion : own.effects.keySet()) for (var modifier : potion.getAttributeModifierMap().values()) byEffects.add(modifier.getID());
        if (mcc$attributeMap != null) mcc$attributeMap.mcc$carry(byEffects);
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (own.gear[slot.ordinal()] != null) mcc$slotPut(slot, own.gear[slot.ordinal()]);
        for (var effect : own.effects.values()) {
            var modern = effect.mcc$toModern();
            if (modern == null) continue;
            org.kylebeep.legacyconnector.core.SavedLiving.effect(l, modern);
            modern.getEffect().value().addAttributeModifiers(l.getAttributes(), modern.getAmplifier());
        }
        if (own.absorption != 0.0F) org.kylebeep.legacyconnector.core.LegacyAbsorption.set(l, own.absorption);
        if (l instanceof LivingHost1122 h) h.mcc$superSetHealth(own.health);
        else l.setHealth(own.health);
        l.setYHeadRot(mcc$local_rotationYawHead != 0.0F ? mcc$local_rotationYawHead : l.getYRot());
        if (mcc$local_renderYawOffset != 0.0F) l.yBodyRot = mcc$local_renderYawOffset;
        if (own.arrows != 0) l.setArrowCount(own.arrows);
        if (mcc$local_hurtTime != 0) l.hurtTime = mcc$local_hurtTime;
        if (mcc$local_deathTime != 0) l.deathTime = mcc$local_deathTime;
    }

    public final LivingEntity mcc$living() {
        return mcc$entity instanceof LivingEntity l ? l : null;
    }

    private LivingHost1122 mcc$livingHost() {
        return mcc$host() instanceof LivingHost1122 h ? h : null;
    }

    /**
     * The modern damage source of a 1.12 hurt status byte (2 hurt, 33 thorns, 36 drowned, 37 burnt; the hurt sound differs by source), or null
     * for any other byte. 1.19.4 replaced these bytes with the damage event, whose client handling ({@code handleDamageEvent}) is what 1.12
     * did for them: red flash (hurtTime), limb swing, invulnerability ticks.
     */
    public static net.minecraft.world.damagesource.DamageSource mcc$hurtSource(LivingEntity living, byte state) {
        var sources = living.damageSources();
        return switch (state) {
            case 2, 33 -> sources.generic();
            case 36 -> sources.drown();
            case 37 -> sources.onFire();
            default -> null;
        };
    }

    /** 1.12's client handling of the hurt bytes for a legacy entity whose own handleStatusUpdate passes them up (see {@link #mcc$hurtSource}). */
    @Override
    public void handleStatusUpdate(byte id) {
        LivingEntity l = mcc$living();
        var source = l == null ? null : mcc$hurtSource(l, id);
        if (source != null && l.level().isClientSide()) {
            l.handleDamageEvent(source);
            return;
        }
        super.handleStatusUpdate(id);
    }

    // ------------------------------------------------------------------ phantom fields

    /** Phantom field: {@link #mcc$get$jumpTicks}. */
    @Deprecated
    protected int jumpTicks;
    private int mcc$local_jumpTicks;

    /** jumpTicks: the modern jump cooldown (noJumpDelay). */
    public static int mcc$get$jumpTicks(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.noJumpDelay(l) : e.mcc$local_jumpTicks;
    }

    public static void mcc$set$jumpTicks(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setNoJumpDelay(l, v);
        else e.mcc$local_jumpTicks = v;
    }

    /** scoreValue: the modern {@code deathScore}, which the modern death awards to the killer. */
    public static int mcc$get$scoreValue(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.deathScore(l) : 0;
    }

    public static void mcc$set$scoreValue(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setDeathScore(l, v);
    }

    private float mcc$local_attackedAtYaw;

    /** attackedAtYaw: the side the last hit came from, which the hurt camera tilts by (the modern game keeps it for players only). */
    public static float mcc$get$attackedAtYaw(EntityLivingBase e) {
        return e.mcc$living() instanceof net.minecraft.world.entity.player.Player p ? p.getHurtDir() : e.mcc$local_attackedAtYaw;
    }

    public static void mcc$set$attackedAtYaw(EntityLivingBase e, float v) {
        if (e.mcc$living() instanceof net.minecraft.world.entity.player.Player p) p.hurtDir = v;
        else e.mcc$local_attackedAtYaw = v;
    }

    /**
     * Phantom fields: the ticks left to where the server put the entity, and that place (the modern entity's own interpolation). {@link EntityLiving} keeps
     * them itself, as the server last sent them.
     */
    @Deprecated
    protected int newPosRotationIncrements;
    @Deprecated
    protected double interpTargetX;
    @Deprecated
    protected double interpTargetY;
    @Deprecated
    protected double interpTargetZ;
    @Deprecated
    protected double interpTargetYaw;
    @Deprecated
    protected double interpTargetPitch;
    private int mcc$local_lerpSteps;
    private final double[] mcc$local_lerp = new double[5];

    public static int mcc$get$newPosRotationIncrements(EntityLivingBase e) {
        if (e instanceof EntityLiving mob) return mob.mcc$interpolationSteps;
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lerpSteps(l) : e.mcc$local_lerpSteps;
    }

    public static void mcc$set$newPosRotationIncrements(EntityLivingBase e, int v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationSteps = v;
        else mcc$lerpSteps(e, v);
    }

    private static void mcc$lerpSteps(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLerpSteps(l, v);
        else e.mcc$local_lerpSteps = v;
    }

    /** The place the modern entity moves to: 0-2 the position, 3 the yaw, 4 the pitch. */
    protected static double mcc$lerpTarget(EntityLivingBase e, int part) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lerpTarget(l, part) : e.mcc$local_lerp[part];
    }

    protected static void mcc$lerpTarget(EntityLivingBase e, int part, double v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLerpTarget(l, part, v);
        else e.mcc$local_lerp[part] = v;
    }

    public static double mcc$get$interpTargetX(EntityLivingBase e) {
        return e instanceof EntityLiving mob ? mob.mcc$interpolationTarget[0] : mcc$lerpTarget(e, 0);
    }

    public static void mcc$set$interpTargetX(EntityLivingBase e, double v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationTarget[0] = v;
        else mcc$lerpTarget(e, 0, v);
    }

    public static double mcc$get$interpTargetY(EntityLivingBase e) {
        return e instanceof EntityLiving mob ? mob.mcc$interpolationTarget[1] : mcc$lerpTarget(e, 1);
    }

    public static void mcc$set$interpTargetY(EntityLivingBase e, double v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationTarget[1] = v;
        else mcc$lerpTarget(e, 1, v);
    }

    public static double mcc$get$interpTargetZ(EntityLivingBase e) {
        return e instanceof EntityLiving mob ? mob.mcc$interpolationTarget[2] : mcc$lerpTarget(e, 2);
    }

    public static void mcc$set$interpTargetZ(EntityLivingBase e, double v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationTarget[2] = v;
        else mcc$lerpTarget(e, 2, v);
    }

    public static double mcc$get$interpTargetYaw(EntityLivingBase e) {
        return e instanceof EntityLiving mob ? mob.mcc$interpolationTarget[3] : mcc$lerpTarget(e, 3);
    }

    public static void mcc$set$interpTargetYaw(EntityLivingBase e, double v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationTarget[3] = v;
        else mcc$lerpTarget(e, 3, v);
    }

    public static double mcc$get$interpTargetPitch(EntityLivingBase e) {
        return e instanceof EntityLiving mob ? mob.mcc$interpolationTarget[4] : mcc$lerpTarget(e, 4);
    }

    public static void mcc$set$interpTargetPitch(EntityLivingBase e, double v) {
        if (e instanceof EntityLiving mob) mob.mcc$interpolationTarget[4] = v;
        else mcc$lerpTarget(e, 4, v);
    }

    /** dead: the death was handled (the modern flag). */
    public static boolean mcc$get$dead(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.dead(l) : e.mcc$local_dead;
    }

    public static void mcc$set$dead(EntityLivingBase e, boolean v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setDead(l, v);
        else e.mcc$local_dead = v;
    }

    /** onGroundSpeedFactor / prevOnGroundSpeedFactor: how much the entity is walking on the ground, 0 to 1 (the modern run / oRun). */
    public static float mcc$get$onGroundSpeedFactor(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_RUN.getFloat(l) : e.mcc$local_onGroundSpeedFactor;
    }

    public static void mcc$set$onGroundSpeedFactor(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_RUN.set(l, v);
        else e.mcc$local_onGroundSpeedFactor = v;
    }

    public static float mcc$get$prevOnGroundSpeedFactor(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_RUN_O.getFloat(l) : e.mcc$local_prevOnGroundSpeedFactor;
    }

    public static void mcc$set$prevOnGroundSpeedFactor(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_RUN_O.set(l, v);
        else e.mcc$local_prevOnGroundSpeedFactor = v;
    }

    /** Phantom: the way walked, for the limb animation, now and a tick ago (the modern animStep / animStepO). */
    @Deprecated
    public float movedDistance;
    private float mcc$local_movedDistance;

    public static float mcc$get$movedDistance(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.animStep(m, false) : e.mcc$local_movedDistance;
    }

    public static void mcc$set$movedDistance(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setAnimStep(m, false, v);
        else e.mcc$local_movedDistance = v;
    }

    @Deprecated
    public float prevMovedDistance;
    private float mcc$local_prevMovedDistance;

    public static float mcc$get$prevMovedDistance(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.animStep(m, true) : e.mcc$local_prevMovedDistance;
    }

    public static void mcc$set$prevMovedDistance(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setAnimStep(m, true, v);
        else e.mcc$local_prevMovedDistance = v;
    }

    /** Phantom: the angle a player's model is turned by (180), 0 for other entities. */
    @Deprecated
    public float unused180;
    private float mcc$local_unused180;

    public static float mcc$get$unused180(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_ROT_OFFS.getFloat(m) : e.mcc$local_unused180;
    }

    public static void mcc$set$unused180(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_ROT_OFFS.set(m, v);
        else e.mcc$local_unused180 = v;
    }

    /** Phantom: two random numbers drawn once per entity (up to 0.02, and up to 12398: the offset of its idle animation). */
    @Deprecated
    public float randomUnused1;
    private float mcc$local_randomUnused1;

    public static float mcc$get$randomUnused1(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_ROT_A.getFloat(m) : e.mcc$local_randomUnused1;
    }

    public static void mcc$set$randomUnused1(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_ROT_A.set(m, v);
        else e.mcc$local_randomUnused1 = v;
    }

    @Deprecated
    public float randomUnused2;
    private float mcc$local_randomUnused2;

    public static float mcc$get$randomUnused2(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_TIME_OFFS.getFloat(m) : e.mcc$local_randomUnused2;
    }

    public static void mcc$set$randomUnused2(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_TIME_OFFS.set(m, v);
        else e.mcc$local_randomUnused2 = v;
    }

    /** Phantom: the walking speed the AI or the input asked for ({@link #getAIMoveSpeed}). */
    @Deprecated
    public float landMovementFactor;
    private float mcc$local_landMovementFactor;

    public static float mcc$get$landMovementFactor(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAND_MOVEMENT.getFloat(m) : e.mcc$local_landMovementFactor;
    }

    public static void mcc$set$landMovementFactor(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAND_MOVEMENT.set(m, v);
        else e.mcc$local_landMovementFactor = v;
    }

    /** Phantom: the golden hearts ({@link #getAbsorptionAmount}). */
    @Deprecated
    public float absorptionAmount;
    private float mcc$local_absorptionAmount;

    public static float mcc$get$absorptionAmount(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? m.getAbsorptionAmount() : e.mcc$local_absorptionAmount;
    }

    public static void mcc$set$absorptionAmount(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.core.LegacyAbsorption.set(m, v);
        else e.mcc$local_absorptionAmount = v;
    }

    /** Phantom: the tick this entity last attacked, and the world time it was last hurt. */
    @Deprecated
    public int lastAttackedEntityTime;
    private int mcc$local_lastAttackedEntityTime;

    public static int mcc$get$lastAttackedEntityTime(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAST_ATTACK_TIME.getInt(m) : e.mcc$local_lastAttackedEntityTime;
    }

    public static void mcc$set$lastAttackedEntityTime(EntityLivingBase e, int v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAST_ATTACK_TIME.set(m, v);
        else e.mcc$local_lastAttackedEntityTime = v;
    }

    @Deprecated
    public long lastDamageStamp;
    private long mcc$local_lastDamageStamp;

    public static long mcc$get$lastDamageStamp(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAST_DAMAGE_STAMP.getLong(m) : e.mcc$local_lastDamageStamp;
    }

    public static void mcc$set$lastDamageStamp(EntityLivingBase e, long v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_LAST_DAMAGE_STAMP.set(m, v);
        else e.mcc$local_lastDamageStamp = v;
    }

    private static final java.lang.reflect.Method MCC$TOTEM = mcc$findTotem();
    private static final java.lang.reflect.Method MCC$ACTUALLY_HURT = mcc$findActuallyHurt();
    private static final java.lang.reflect.Field MCC$DAMAGE_CONTAINERS = mcc$findDamageContainers();

    private static java.lang.reflect.Method mcc$findActuallyHurt() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(LivingEntity.class, "actuallyHurt",
                    net.minecraft.world.damagesource.DamageSource.class, float.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static java.lang.reflect.Field mcc$findDamageContainers() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(LivingEntity.class, "damageContainers");
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static java.lang.reflect.Method mcc$findTotem() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(LivingEntity.class, "checkTotemDeathProtection",
                    net.minecraft.world.damagesource.DamageSource.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A totem of undying in either hand saves the entity from this death (and is used up). */
    protected boolean checkTotemDeathProtection(DamageSource source) {
        var asked = org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.takeTotem(this);
        if (asked != null) return asked.getAsBoolean();
        var l = mcc$living();
        if (l == null || MCC$TOTEM == null || source == null) return false;
        try {
            return (boolean) MCC$TOTEM.invoke(l, source.mcc$modern(l.level()));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public final boolean mcc$checkTotemDeathProtection(DamageSource source) {
        return checkTotemDeathProtection(source);
    }

    /**
     * The entity stepped on another block: Frost Walker freezes the water around it. The modern game does that itself; it runs this method (server) for
     * the mods whose mixins hook it, see {@code LivingSteps1122}.
     */
    protected void frostWalk(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        boolean frozen = org.kylebeep.legacyconnector.core.EnchantmentCalls.take(this);
        int level = frozen ? 0 : legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.getMaxEnchantmentLevel(
                legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FROST_WALKER, this);
        if (level > 0) legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentFrostWalker.freezeNearby(this, mcc$get$world(this), pos, level);
    }

    public final void mcc$frostWalk(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        frostWalk(pos);
    }

    public static float mcc$get$rotationYawHead(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.yHeadRot : e.mcc$local_rotationYawHead;
    }

    public static void mcc$set$rotationYawHead(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.yHeadRot = v;
        else e.mcc$local_rotationYawHead = v;
    }

    public static float mcc$get$prevRotationYawHead(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.yHeadRotO : e.mcc$local_prevRotationYawHead;
    }

    public static void mcc$set$prevRotationYawHead(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.yHeadRotO = v;
        else e.mcc$local_prevRotationYawHead = v;
    }

    public static float mcc$get$renderYawOffset(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.yBodyRot : e.mcc$local_renderYawOffset;
    }

    public static void mcc$set$renderYawOffset(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.yBodyRot = v;
        else e.mcc$local_renderYawOffset = v;
    }

    public static float mcc$get$prevRenderYawOffset(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.yBodyRotO : e.mcc$local_prevRenderYawOffset;
    }

    public static void mcc$set$prevRenderYawOffset(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.yBodyRotO = v;
        else e.mcc$local_prevRenderYawOffset = v;
    }

    public static int mcc$get$hurtTime(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.hurtTime : e.mcc$local_hurtTime;
    }

    public static void mcc$set$hurtTime(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) l.hurtTime = v;
        else e.mcc$local_hurtTime = v;
    }

    public static int mcc$get$maxHurtTime(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.hurtDuration : 10;
    }

    public static void mcc$set$maxHurtTime(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) l.hurtDuration = v;
    }

    public static int mcc$get$deathTime(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.deathTime : e.mcc$local_deathTime;
    }

    public static void mcc$set$deathTime(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) l.deathTime = v;
        else e.mcc$local_deathTime = v;
    }

    public static float mcc$get$moveForward(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.zza : e.mcc$local_moveForward;
    }

    public static void mcc$set$moveForward(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.zza = v;
        else e.mcc$local_moveForward = v;
    }

    public static float mcc$get$moveStrafing(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.xxa : e.mcc$local_moveStrafing;
    }

    public static void mcc$set$moveStrafing(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.xxa = v;
        else e.mcc$local_moveStrafing = v;
    }

    public static float mcc$get$moveVertical(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.yya : e.mcc$local_moveVertical;
    }

    public static void mcc$set$moveVertical(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.yya = v;
        else e.mcc$local_moveVertical = v;
    }

    public static boolean mcc$get$isSwingInProgress(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.swinging : e.mcc$local_isSwingInProgress;
    }

    public static void mcc$set$isSwingInProgress(EntityLivingBase e, boolean v) {
        var l = e.mcc$living();
        if (l != null) l.swinging = v;
        else e.mcc$local_isSwingInProgress = v;
    }

    public static float mcc$get$swingProgress(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.attackAnim : e.mcc$local_swingProgress;
    }

    public static void mcc$set$swingProgress(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.attackAnim = v;
        else e.mcc$local_swingProgress = v;
    }

    public static float mcc$get$prevSwingProgress(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.oAttackAnim : e.mcc$local_prevSwingProgress;
    }

    public static void mcc$set$prevSwingProgress(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) l.oAttackAnim = v;
        else e.mcc$local_prevSwingProgress = v;
    }

    public static int mcc$get$swingProgressInt(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.swingTime : e.mcc$local_swingProgressInt;
    }

    public static void mcc$set$swingProgressInt(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) l.swingTime = v;
        else e.mcc$local_swingProgressInt = v;
    }

    public static EnumHand mcc$get$swingingHand(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null && l.swingingArm == net.minecraft.world.InteractionHand.OFF_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
    }

    public static void mcc$set$swingingHand(EntityLivingBase e, EnumHand v) {
        var l = e.mcc$living();
        if (l != null) l.swingingArm = mcc$hand(v);
    }

    public static float mcc$get$limbSwing(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.core.LimbSwing.swing(l) : e.mcc$local_limbSwing;
    }

    public static void mcc$set$limbSwing(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.core.LimbSwing.swing(l, v);
        else e.mcc$local_limbSwing = v;
    }

    public static float mcc$get$limbSwingAmount(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? l.walkAnimation.speed() : e.mcc$local_limbSwingAmount;
    }

    public static void mcc$set$limbSwingAmount(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.core.LimbSwing.amount(l, v);
        else e.mcc$local_limbSwingAmount = v;
    }

    public static float mcc$get$prevLimbSwingAmount(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.core.LimbSwing.prevAmount(l) : e.mcc$local_prevLimbSwingAmount;
    }

    public static void mcc$set$prevLimbSwingAmount(EntityLivingBase e, float v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.core.LimbSwing.prevAmount(l, v);
        else e.mcc$local_prevLimbSwingAmount = v;
    }

    public static boolean mcc$get$isJumping(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.jumping(l) : e.mcc$local_isJumping;
    }

    public static void mcc$set$isJumping(EntityLivingBase e, boolean v) {
        var l = e.mcc$living();
        if (l != null) l.setJumping(v);
        else e.mcc$local_isJumping = v;
    }

    public static float mcc$get$jumpMovementFactor(EntityLivingBase e) {
        return e.mcc$local_jumpMovementFactor;
    }

    public static void mcc$set$jumpMovementFactor(EntityLivingBase e, float v) {
        e.mcc$local_jumpMovementFactor = v;
    }

    /** The speed in the air a host reads for its movement (legacy {@code jumpMovementFactor}). */
    public final float mcc$airSpeed() {
        return mcc$local_jumpMovementFactor;
    }

    public static int mcc$get$recentlyHit(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lastHurtByPlayerTime(l) : 0;
    }

    public static void mcc$set$recentlyHit(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLastHurtByPlayerTime(l, v);
    }

    /** Per-entity values of 1.12's maxHurtResistantTime that differ from 20 (the modern hurt always starts a 20-tick window). */
    // by identity: Entity.equals compares the id, which the server's and the client's object of an entity share
    private static final java.util.Map<LivingEntity, Integer> MAX_HURT_RESISTANT = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    public static int mcc$get$maxHurtResistantTime(EntityLivingBase e) {
        LivingEntity l = e.mcc$living();
        Integer v = l == null ? null : MAX_HURT_RESISTANT.get(l);
        return v == null ? 20 : v;
    }

    public static void mcc$set$maxHurtResistantTime(EntityLivingBase e, int v) {
        LivingEntity l = e.mcc$living();
        if (l != null) mcc$setHurtWindow(l, v);
    }

    /** Also the 1.7.10 shim's: one hurt test of the game serves both. */
    public static void mcc$setHurtWindow(LivingEntity l, int v) {
        if (v == 20) MAX_HURT_RESISTANT.remove(l);
        else MAX_HURT_RESISTANT.put(l, Math.max(0, v));
    }

    /** The window a full hit starts: a mod's maxHurtResistantTime, else {@code ticks} (the modern 20). */
    public static int mcc$hurtWindow(LivingEntity l, int ticks) {
        Integer v = MAX_HURT_RESISTANT.isEmpty() ? null : MAX_HURT_RESISTANT.get(l);
        return v != null ? v : ticks;
    }

    /** 1.12: a second hit inside the window only deals its excess while the window is past half of maxHurtResistantTime. */
    public static float mcc$hurtWindowHalf(LivingEntity l, float half) {
        Integer v = MAX_HURT_RESISTANT.isEmpty() ? null : MAX_HURT_RESISTANT.get(l);
        return v != null ? v / 2.0F : half;
    }

    public static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer mcc$get$attackingPlayer(EntityLivingBase e) {
        var l = e.mcc$living();
        return l != null && l.lastHurtByPlayer != null
                && EntityBridge1122.wrap(l.lastHurtByPlayer) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p ? p : null;
    }

    public static void mcc$set$attackingPlayer(EntityLivingBase e, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer v) {
        var l = e.mcc$living();
        if (l != null && v != null && v.mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            l.setLastHurtByPlayer(p);
        }
    }

    // ------------------------------------------------------------------ hooks a host runs (the base hands them back to vanilla)

    @Override
    public void onUpdate() {
        super.onUpdate();
    }

    /** One tick of the living update: movement input, AI (EntityLiving), travel, pushing. */
    public void onLivingUpdate() {
        // a coremod's swapped player class runs this override from the modern aiStep (PlayerSwapRuntime): its super call is the modern aiStep itself
        if (mcc$entity instanceof net.minecraft.world.entity.LivingEntity living && org.kylebeep.legacyconnector.core.swap.SwapGuard.inside(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.LIVING_UPDATE)) {
            living.aiStep();
            return;
        }
        var h = mcc$livingHost();
        if (h != null) {
            h.mcc$walkToOwnTarget();
            h.mcc$superAiStep();
        }
    }

    /**
     * The AI step (a mob's tasks, navigation and controls; a player's arm swing and head turn), as 1.12's onLivingUpdate ran it where the
     * entity's movement is decided here. A mod whose onLivingUpdate leaves out the super call runs it itself. The modern serverAiStep.
     */
    protected void updateEntityActionState() {
        LivingEntity l = mcc$living();
        if (l != null && l.isEffectiveAi()) mcc$modernStep("serverAiStep");
    }

    /** Phantom: the block position frost walking last ran at (the modern lastPos; mods running their own walking enchantments use it). */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos prevBlockpos;

    private static java.lang.reflect.Field lastPosField;

    private static java.lang.reflect.Field lastPos() {
        if (lastPosField == null) {
            try {
                var f = LivingEntity.class.getDeclaredField("lastPos");
                f.setAccessible(true);
                lastPosField = f;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return lastPosField;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos mcc$get$prevBlockpos(EntityLivingBase e) {
        LivingEntity l = e.mcc$living();
        var f = lastPos();
        try {
            var p = l == null || f == null ? null : (net.minecraft.core.BlockPos) f.get(l);
            return p == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ());
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    public static void mcc$set$prevBlockpos(EntityLivingBase e, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos value) {
        LivingEntity l = e.mcc$living();
        var f = lastPos();
        try {
            if (l != null && f != null) f.set(l, value == null ? null : new net.minecraft.core.BlockPos(value.getX(), value.getY(), value.getZ()));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            // the modern position stays
        }
    }

    private static final java.util.Map<String, java.util.Optional<java.lang.reflect.Method>> MODERN_STEPS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Runs one of the modern living entity's own protected update steps (its override included: a mob's, a player's). Nothing without a
     * modern entity. Unchecked failures of the step are passed on, as the legacy call would have thrown them.
     */
    private void mcc$modernStep(String name) {
        LivingEntity l = mcc$living();
        if (l == null) return;
        var method = MODERN_STEPS.computeIfAbsent(name, n -> {
            try {
                var found = LivingEntity.class.getDeclaredMethod(n);
                found.setAccessible(true);
                return java.util.Optional.of(found);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
        if (method == null) return;
        try {
            method.invoke(l);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error err) throw err;
        } catch (IllegalAccessException e) {
            // not reachable after setAccessible
        }
    }

    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (source != null) mcc$lastDamageSource = source;
        return super.attackEntityFrom(source, amount);
    }

    /**
     * Takes damage that got past invulnerability: armour, resistance and absorption reduce it, the rest comes off health (the modern
     * actuallyHurt, which hosts route here so mods' overrides apply). Without a host only absorption is applied.
     */
    protected void damageEntity(DamageSource source, float amount) {
        // the game is inside this entity's hit and asks for the armour's share only (mods' mixins hook the call below)
        var step = org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.takeArmour(this);
        if (step != null) {
            step.left = applyArmorCalculations(source, amount);
            return;
        }
        LivingEntity l = mcc$living();
        if (l == null || source == null) return;
        var modern = source.mcc$modern(l.level());
        var h = mcc$livingHost();
        if (h != null) {
            h.mcc$superActuallyHurt(modern, amount);
            return;
        }
        if (isEntityInvulnerable(source)) return;
        // a modern entity: its own actuallyHurt (armour, enchantments, resistance, absorption, LivingDamageEvent), as 1.12's damageEntity did.
        // It reads the amount from the top damage container, so this hit gets its own for the call.
        if (MCC$ACTUALLY_HURT != null && MCC$DAMAGE_CONTAINERS != null) {
            java.util.Stack<net.neoforged.neoforge.common.damagesource.DamageContainer> containers = null;
            try {
                @SuppressWarnings("unchecked")
                var c = (java.util.Stack<net.neoforged.neoforge.common.damagesource.DamageContainer>) MCC$DAMAGE_CONTAINERS.get(l);
                containers = c;
            } catch (ReflectiveOperationException | ClassCastException e) {
                // fall back to the plain subtraction below
            }
            if (containers != null) {
                containers.push(new net.neoforged.neoforge.common.damagesource.DamageContainer(modern, amount));
                try {
                    MCC$ACTUALLY_HURT.invoke(l, modern, amount);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    if (e.getCause() instanceof RuntimeException r) throw r;
                    if (e.getCause() instanceof Error r) throw r;
                    throw new RuntimeException(e.getCause());
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                } finally {
                    containers.pop();
                }
                return;
            }
        }
        float absorbed = Math.min(amount, l.getAbsorptionAmount());
        l.setAbsorptionAmount(l.getAbsorptionAmount() - absorbed);
        float rest = amount - absorbed;
        if (rest > 0.0F) {
            l.getCombatTracker().recordDamage(modern, rest);
            l.setHealth(l.getHealth() - rest);
        }
    }

    private static final java.lang.invoke.MethodHandle MCC$BASE_DAMAGE = mcc$baseDamage();

    private static java.lang.invoke.MethodHandle mcc$baseDamage() {
        try {
            return java.lang.invoke.MethodHandles.lookup().findSpecial(EntityLivingBase.class, "damageEntity",
                    java.lang.invoke.MethodType.methodType(void.class, DamageSource.class, float.class), EntityLivingBase.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** This class's own {@link #damageEntity} (not a subclass's, which has already run when it calls super) for the armour step of a hit. */
    public final void mcc$armourStep(DamageSource source, float amount) {
        try {
            MCC$BASE_DAMAGE.invokeExact(this, source, amount);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public final void mcc$damageEntity(DamageSource source, float amount) {
        damageEntity(source, amount);
    }

    public void onDeath(DamageSource cause) {
        var h = mcc$livingHost();
        if (h != null) {
            if (cause != null) h.mcc$superDie(cause.mcc$modern(mcc$entity.level()));
            return;
        }
        // a vanilla or modern entity a mod kills itself (Techguns' damage system sets the health and calls onDeath after cancelling the attack event):
        // its modern death, which fires LivingDeathEvent (Techguns' gore packet), drops the loot and starts the death animation, as 1.12's onDeath did.
        // die() does nothing for an entity that is already dead, so a second call (the mod's and the game's) is harmless.
        LivingEntity l = mcc$living();
        // a player is never killed by a mod's direct onDeath call (health still above zero): the game kills players through damage
        boolean player = l instanceof net.minecraft.world.entity.player.Player;
        if (l != null && !l.level().isClientSide() && (!player || l.getHealth() <= 0.0F)) {
            org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.die(l, cause != null ? cause.mcc$modern(l.level()) : l.damageSources().generic());
        }
    }

    /** The loot of a death: the loot table (when the mod gives one) or dropFewItems, then the equipment. */
    protected void dropLoot(boolean wasRecentlyHit, int lootingModifier, DamageSource source) {
        dropFewItems(wasRecentlyHit, lootingModifier);
        dropEquipment(wasRecentlyHit, lootingModifier);
    }

    protected void dropFewItems(boolean wasRecentlyHit, int lootingModifier) {
    }

    protected void dropEquipment(boolean wasRecentlyHit, int lootingModifier) {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superDropEquipment();
    }

    /** The looting level mods settled on when this one dropped its loot; -1 when nobody asked. */
    public int mcc$looting = -1;

    public final void mcc$dropLoot(boolean recentlyHit, int looting, DamageSource source) {
        dropLoot(recentlyHit, looting, source);
    }

    protected boolean canDropLoot() {
        return !isChild();
    }

    /** For the hosts (HostForwards1122): the mod's {@code canDropLoot}. */
    public final boolean mcc$canDropLoot() {
        return canDropLoot();
    }

    protected int getExperiencePoints(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return 0;
    }

    public final int mcc$experience() {
        return getExperiencePoints(mcc$get$attackingPlayer(this)); // onDeathUpdate hands over the player who hurt it last
    }

    /** One tick of lying dead (the modern tickDeath). */
    protected void onDeathUpdate() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superTickDeath();
        else if (mcc$living() != null) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.tickDeath(mcc$living());
    }

    public final void mcc$onDeathUpdate() {
        onDeathUpdate();
    }

    /** Damage after armour (the modern getDamageAfterArmorAbsorb). */
    protected float applyArmorCalculations(DamageSource source, float amount) {
        float known = org.kylebeep.legacyconnector.v1_12_2.entity.LivingSteps1122.knownArmour(this, amount);
        if (!Float.isNaN(known)) return known;
        LivingEntity l = mcc$living();
        if (l == null || source == null) return amount;
        var modern = source.mcc$modern(l.level());
        var h = mcc$livingHost();
        if (h != null) return h.mcc$superArmorAbsorb(modern, amount);
        return org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.damageAfterArmorAbsorb(l, modern, amount);
    }

    public final float mcc$applyArmorCalculations(DamageSource source, float amount) {
        return applyArmorCalculations(source, amount);
    }

    /** Damage after Resistance and protection enchantments (the modern getDamageAfterMagicAbsorb). */
    protected float applyPotionDamageCalculations(DamageSource source, float amount) {
        LivingEntity l = mcc$living();
        if (l == null || source == null) return amount;
        var modern = source.mcc$modern(l.level());
        var h = mcc$livingHost();
        if (h != null) return h.mcc$superMagicAbsorb(modern, amount);
        return org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.damageAfterMagicAbsorb(l, modern, amount);
    }

    public final float mcc$applyPotionDamageCalculations(DamageSource source, float amount) {
        return applyPotionDamageCalculations(source, amount);
    }

    protected int decreaseAirSupply(int air) {
        LivingEntity l = mcc$living();
        if (l == null) return air - 1;
        var h = mcc$livingHost();
        if (h != null) return h.mcc$superDecreaseAirSupply(air);
        return org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.decreaseAirSupply(l, air);
    }

    public final int mcc$decreaseAirSupply(int air) {
        return decreaseAirSupply(air);
    }

    /** One tick of movement from the given input (the modern travel). */
    public void travel(float strafe, float vertical, float forward) {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superTravel(strafe, vertical, forward);
        else if (mcc$entity instanceof LivingEntity l) l.travel(new net.minecraft.world.phys.Vec3(strafe, vertical, forward));
    }

    protected void jump() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superJump();
        else if (mcc$entity instanceof LivingEntity l) l.jumpFromGround();
    }

    public final void mcc$jump() {
        jump();
    }

    protected float getJumpUpwardsMotion() {
        return 0.42F;
    }

    public final float mcc$jumpUpwardsMotion() {
        return getJumpUpwardsMotion();
    }

    public final float mcc$waterSlowDown() {
        return getWaterSlowDown();
    }

    public final void mcc$onNewPotionEffect(PotionEffect effect) {
        mcc$told(() -> onNewPotionEffect(effect));
    }

    public final void mcc$onChangedPotionEffect(PotionEffect effect, boolean reapply) {
        mcc$told(() -> onChangedPotionEffect(effect, reapply));
    }

    public final void mcc$onFinishedPotionEffect(PotionEffect effect) {
        mcc$told(() -> onFinishedPotionEffect(effect));
    }

    protected void handleJumpWater() {
        mcc$set$motionY(this, mcc$get$motionY(this) + 0.03999999910593033D);
    }

    protected void handleJumpLava() {
        mcc$set$motionY(this, mcc$get$motionY(this) + 0.03999999910593033D);
    }

    public final void mcc$handleJump(boolean lava) {
        if (lava) handleJumpLava();
        else handleJumpWater();
    }

    protected float getWaterSlowDown() {
        return 0.8F;
    }

    public boolean attackEntityAsMob(Entity target) {
        LivingEntity l = mcc$living();
        if (mcc$hosted() && !(this instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob)) {
            setLastAttackedEntity(target); // only a monster's class hits for its attack damage; an animal's own attack calls this and hits itself
            return false;
        }
        if (l == null || target == null || target.mcc$entity == null) return false;
        var h = mcc$livingHost();
        if (h != null) return h.mcc$superDoHurtTarget(target.mcc$entity);
        return l.doHurtTarget(target.mcc$entity);
    }

    /** Pushes away an entity this one touches. Hosts route the modern push here when a mod changes it. */
    protected void collideWithEntity(Entity other) {
        if (other == null) return;
        var h = mcc$livingHost();
        if (h != null && other.mcc$entity != null) {
            h.mcc$superDoPush(other.mcc$entity);
            return;
        }
        other.applyEntityCollision(this);
    }

    public final void mcc$collideWithEntity(Entity other) {
        collideWithEntity(other);
    }

    /** Pushes and is pushed by the entities it overlaps (the modern pushEntities: same cramming rule, same push). */
    protected void collideWithNearbyEntities() {
        mcc$modernStep("pushEntities");
    }

    /** For the hosts (HostForwards1122): the mod's {@code collideWithNearbyEntities}. */
    public final void mcc$collideWithNearbyEntities() {
        collideWithNearbyEntities();
    }

    @Override
    protected void outOfWorld() {
        var host = mcc$host();
        if (host != null) host.mcc$superOutOfWorld();
        else if (mcc$living() != null) mcc$living().hurt(mcc$living().damageSources().fellOutOfWorld(), 4.0F);
    }

    // ------------------------------------------------------------------ attributes

    protected void applyEntityAttributes() {
        var map = getAttributeMap();
        map.mcc$register(SharedMonsterAttributes.MAX_HEALTH);
        map.mcc$register(SharedMonsterAttributes.KNOCKBACK_RESISTANCE);
        map.mcc$register(SharedMonsterAttributes.MOVEMENT_SPEED);
        map.mcc$register(SharedMonsterAttributes.ARMOR);
        map.mcc$register(SharedMonsterAttributes.ARMOR_TOUGHNESS);
    }

    /** The attribute map if one was made already (no map is made). */
    public legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap mcc$attributeMapIfMade() {
        return mcc$attributeMap;
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap getAttributeMap() {
        if (mcc$attributeMap == null) {
            var map = new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeMap();
            map.mcc$bind(this::mcc$living);
            mcc$attributeMap = map;
        }
        return mcc$attributeMap;
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance getEntityAttribute(
            legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute attribute) {
        return getAttributeMap().getAttributeInstance(attribute);
    }

    /** What only the old game's attributes say goes into the modern entity's {@code persistent} data, right before the entity is saved. */
    public final void mcc$saveOwnAttributes(net.minecraft.nbt.CompoundTag persistent) {
        if (mcc$attributeMap == null) return;
        var held = mcc$attributeMap.mcc$held();
        org.kylebeep.legacyconnector.core.OwnAttributes.write(persistent, "1.12.2", SharedMonsterAttributes.mcc$write(held.values()).mcc$modern(), held.keySet());
    }

    /** Read back when the entity's data is, so before it joins the world. As in the old game, one that no mod has registered is passed over. */
    public final void mcc$loadOwnAttributes(net.minecraft.nbt.CompoundTag persistent) {
        if (mcc$attributeMap == null) return;
        var saved = org.kylebeep.legacyconnector.core.OwnAttributes.read(persistent, "1.12.2");
        if (!saved.isEmpty()) SharedMonsterAttributes.setAttributeModifiers(mcc$attributeMap, new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList(saved));
    }

    public EnumCreatureAttribute getCreatureAttribute() {
        LivingEntity l = mcc$living();
        if (l != null && !mcc$hosted()) {
            if (l.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)) return EnumCreatureAttribute.UNDEAD;
            if (l.getType().is(net.minecraft.tags.EntityTypeTags.ARTHROPOD)) return EnumCreatureAttribute.ARTHROPOD;
            if (l.getType().is(net.minecraft.tags.EntityTypeTags.ILLAGER)) return EnumCreatureAttribute.ILLAGER;
        }
        return EnumCreatureAttribute.UNDEFINED;
    }

    // ------------------------------------------------------------------ health

    public float getHealth() {
        var l = mcc$living();
        return l != null ? l.getHealth() : mcc$own().health;
    }

    public final float getMaxHealth() {
        var l = mcc$living();
        if (l != null) return l.getMaxHealth();
        var max = getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
        return max == null ? 20.0F : (float) max.getAttributeValue();
    }

    public void setHealth(float health) {
        var l = mcc$living();
        if (l instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h) h.mcc$superSetHealth(health);
        else if (l != null) l.setHealth(health);
        else mcc$own().health = net.minecraft.util.Mth.clamp(health, 0.0F, getMaxHealth());
    }

    public void heal(float amount) {
        var l = mcc$living();
        if (l instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 h) h.mcc$superHeal(amount);
        else if (l != null) l.heal(amount);
        else {
            float healed = legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.onLivingHeal(this, amount), health = getHealth();
            if (healed > 0.0F && health > 0.0F) setHealth(health + healed);
        }
    }

    public float getAbsorptionAmount() {
        var l = mcc$living();
        return l != null ? l.getAbsorptionAmount() : mcc$own().absorption;
    }

    public void setAbsorptionAmount(float amount) {
        var l = mcc$living();
        if (l != null) org.kylebeep.legacyconnector.core.LegacyAbsorption.set(l, amount);
        else mcc$own().absorption = Math.max(amount, 0.0F);
    }

    public int getTotalArmorValue() {
        var h = mcc$livingHost();
        if (h != null) return h.mcc$superArmorValue();
        var l = mcc$living();
        return l != null ? l.getArmorValue() : 0;
    }

    public boolean isChild() {
        var l = mcc$living();
        return l != null && l.isBaby();
    }

    public boolean isEntityUndead() {
        if (mcc$hosted()) return getCreatureAttribute() == EnumCreatureAttribute.UNDEAD;
        var l = mcc$living();
        return l != null && l.isInvertedHealAndHarm();
    }

    public boolean isOnLadder() {
        // a hosted mob's modern onClimbable asks this method when the mod overrides it: the base answers with the vanilla rule
        if (mcc$host() != null) return mcc$host().mcc$superOnClimbable();
        var l = mcc$living();
        return l != null && l.onClimbable();
    }

    /** Particles and sounds of eating or drinking the item in use; the game makes its own for a use it counts itself, this is for one a mod counts. */
    protected void updateItemUse(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, int eatingParticleCount) {
        org.kylebeep.legacyconnector.core.entity.ItemUse.effects(mcc$living(), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernRead(stack), eatingParticleCount);
    }

    public boolean isElytraFlying() {
        var l = mcc$living();
        return l != null && l.isFallFlying();
    }

    public int getTicksElytraFlying() {
        return mcc$base$getTicksElytraFlying();
    }

    /** The value of {@link #getTicksElytraFlying()}, for the phantom field accessor (mods override the getter to read the field). */
    private int mcc$base$getTicksElytraFlying() {
        var l = mcc$living();
        return l != null ? l.getFallFlyingTicks() : 0;
    }


    public boolean isPlayerSleeping() {
        var l = mcc$living();
        return l != null && l.isSleeping();
    }

    @Override
    public boolean isEntityAlive() {
        var l = mcc$living();
        return l != null ? !(l instanceof net.minecraft.world.entity.player.Player && mcc$get$isDead(this)) && l.isAlive() : super.isEntityAlive() && getHealth() > 0.0F;
    }

    public boolean canBreatheUnderwater() {
        // a hosted entity answers with the legacy default: the host asks this method itself
        return !mcc$hosted() && mcc$entity instanceof LivingEntity l && l.canBreatheUnderwater();
    }

    public java.util.Random getRNG() {
        return rand;
    }

    public int getIdleTime() {
        return mcc$get$idleTime(this);
    }

    public boolean isServerWorld() {
        return mcc$entity != null && !mcc$entity.level().isClientSide();
    }

    protected boolean isPlayer() {
        return false;
    }

    /** For the hosts (HostForwards1122). */
    public final boolean mcc$isMovementBlocked() {
        return isMovementBlocked();
    }

    protected boolean isMovementBlocked() {
        return getHealth() <= 0.0F;
    }

    /** The modern entity's own answer (armour stands are not); a legacy entity overrides this. */
    public boolean canBeHitWithPotion() {
        var l = mcc$living();
        return l == null || l.isAffectedByPotions();
    }

    public boolean attackable() {
        var l = mcc$living();
        return l == null || l.attackable();
    }

    /** Who the {@link #knockBack} running on this thread was given, and for whom: {@code ForgeHooks.onLivingKnockBack} told the event that one. */
    private static final ThreadLocal<Entity[]> KNOCKING = new ThreadLocal<>();

    /** The source of the knock {@code target} is getting from {@link #knockBack}, or {@code otherwise} when it comes from the game. */
    public static Entity mcc$knocker(EntityLivingBase target, java.util.function.Supplier<Entity> otherwise) {
        Entity[] knock = KNOCKING.get();
        return knock != null && knock[0] == target ? knock[1] : otherwise.get();
    }

    public void knockBack(Entity source, float strength, double xRatio, double zRatio) {
        Entity[] outer = KNOCKING.get();
        KNOCKING.set(new Entity[] {this, source});
        try {
            mcc$knockBack(strength, xRatio, zRatio);
        } finally {
            if (outer == null) KNOCKING.remove();
            else KNOCKING.set(outer);
        }
    }

    private void mcc$knockBack(float strength, double xRatio, double zRatio) {
        var l = mcc$living();
        if (l == null) return;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(l, org.kylebeep.legacyconnector.core.swap.SwapSlot.KNOCKBACK)) {
            if (l instanceof org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122 host) host.mcc$knockBack(strength, xRatio, zRatio);
            else l.knockback(strength, xRatio, zRatio);
        }
    }

    public boolean canEntityBeSeen(Entity other) {
        var l = mcc$living();
        if (l == null || other == null || other.mcc$entity == null || l.level() != other.mcc$entity.level()) return false;
        var from = l.getEyePosition(); // the present game sees 128 blocks far
        return mcc$world().rayTraceBlocks(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(from), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(
                org.kylebeep.legacyconnector.core.LegacyMobRules.sightEnd(from, other.mcc$entity.getEyePosition())), false, true, false) == null;
    }

    public EntityLivingBase getRevengeTarget() {
        return mcc$base$getRevengeTarget();
    }

    /** The value of {@link #getRevengeTarget()}, for the phantom field accessor (mods override the getter to read the field). */
    private EntityLivingBase mcc$base$getRevengeTarget() {
        var l = mcc$living();
        return l == null ? null : EntityBridge1122.wrap(l.getLastHurtByMob()) instanceof EntityLivingBase t ? t : null;
    }


    /** Phantom: the tick the entity was last hurt by a mob ({@link #mcc$get$revengeTimer}; the modern living entity's own timestamp). */
    @Deprecated
    public int revengeTimer;
    private static final java.lang.reflect.Field MCC$REVENGE = mcc$revengeField();

    private static java.lang.reflect.Field mcc$revengeField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.entity.LivingEntity.class, "lastHurtByMobTimestamp");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int mcc$get$revengeTimer(EntityLivingBase e) {
        return e.getRevengeTimer();
    }

    public static void mcc$set$revengeTimer(EntityLivingBase e, int v) {
        var l = e.mcc$living();
        if (l == null || MCC$REVENGE == null) return;
        try {
            MCC$REVENGE.setInt(l, v);
        } catch (IllegalAccessException ex) {
            // keeps the modern timestamp
        }
    }

    /** 1.12's own keys, for a mod's own tag; in the layer's save the modern entity wrote its keys, which are read back by it. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$ownTag(tag)) return;
        tag.setFloat("Health", getHealth());
        tag.setShort("HurtTime", (short) mcc$get$hurtTime(this));
        tag.setInteger("HurtByTimestamp", mcc$get$revengeTimer(this));
        tag.setShort("DeathTime", (short) mcc$get$deathTime(this));
        tag.setFloat("AbsorptionAmount", getAbsorptionAmount());
        // the original took the equipment's modifiers off for this and put them back; here they are applied unsaved and left out
        tag.setTag("Attributes", SharedMonsterAttributes.writeBaseAttributeMapToNBT(getAttributeMap()));
        var effects = getActivePotionEffects();
        if (!effects.isEmpty()) {
            var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
            for (var effect : effects) list.appendTag(effect.writeCustomPotionEffectToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
            tag.setTag("ActiveEffects", list);
        }
        tag.setBoolean("FallFlying", isElytraFlying());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$ownTag(tag)) return;
        setAbsorptionAmount(tag.getFloat("AbsorptionAmount"));
        var world = mcc$entity == null ? mcc$get$world(this) : null;
        boolean server = mcc$entity != null ? !mcc$entity.level().isClientSide() : world != null && !world.isRemote;
        if (tag.hasKey("Attributes", 9) && server) SharedMonsterAttributes.setAttributeModifiers(getAttributeMap(), tag.getTagList("Attributes", 10));
        var living = mcc$living();
        if (living != null) org.kylebeep.legacyconnector.core.SavedLiving.present(living, tag.mcc$modern());
        if (living != null && tag.hasKey("ActiveEffects", 9)) {
            var list = tag.getTagList("ActiveEffects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                var effect = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
                if (effect != null) org.kylebeep.legacyconnector.core.SavedLiving.effect(living, effect.mcc$toModern());
            }
        } else if (living == null && tag.hasKey("ActiveEffects", 9)) {
            var list = tag.getTagList("ActiveEffects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                var effect = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
                if (effect != null) mcc$own().effects.put(effect.getPotion(), effect);
            }
        }
        if (tag.hasKey("Health", 99)) setHealth(tag.getFloat("Health"));
        mcc$set$hurtTime(this, tag.getShort("HurtTime"));
        mcc$set$deathTime(this, tag.getShort("DeathTime"));
        mcc$set$revengeTimer(this, tag.getInteger("HurtByTimestamp"));
        if (tag.hasKey("Team", 8) && mcc$get$world(this) != null) {
            String team = tag.getString("Team");
            if (!mcc$get$world(this).getScoreboard().addPlayerToTeam(getCachedUniqueIdString(), team)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Unable to add mob to team \"{}\" (that team probably doesn't exist)", team);
            }
        }
        if (tag.getBoolean("FallFlying")) setFlag(7, true);
    }

    public int getRevengeTimer() {
        var l = mcc$living();
        return l != null ? l.getLastHurtByMobTimestamp() : 0;
    }

    public void setRevengeTarget(EntityLivingBase target) {
        mcc$base$setRevengeTarget(target);
    }

    /** What {@link #setRevengeTarget} and a write of the field store, without asking a mod's override (the host would, once more). */
    private void mcc$base$setRevengeTarget(EntityLivingBase target) {
        var l = mcc$living();
        var attacker = target == null ? null : target.mcc$living();
        if (l instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 host) host.mcc$superLastHurtByMob(attacker);
        else if (l != null) l.setLastHurtByMob(attacker);
    }

    public EntityLivingBase getLastAttackedEntity() {
        var l = mcc$living();
        return l == null ? null : EntityBridge1122.wrap(l.getLastHurtMob()) instanceof EntityLivingBase t ? t : null;
    }

    public int getLastAttackedEntityTime() {
        var l = mcc$living();
        return l != null ? l.getLastHurtMobTimestamp() : 0;
    }

    public void setLastAttackedEntity(Entity target) {
        var l = mcc$living();
        if (l != null && target != null) l.setLastHurtMob(target.mcc$entity);
    }

    public EntityLivingBase getAttackingEntity() {
        var l = mcc$living();
        return l == null ? null : EntityBridge1122.wrap(l.getKillCredit()) instanceof EntityLivingBase t ? t : null;
    }

    public DamageSource getLastDamageSource() {
        var l = mcc$living();
        if (l != null && l.getLastDamageSource() != null) return DamageSource.mcc$of(l.getLastDamageSource());
        return mcc$lastDamageSource;
    }

    public int getArrowCountInEntity() {
        var l = mcc$living();
        return l != null ? l.getArrowCount() : mcc$own().arrows;
    }

    public void setArrowCountInEntity(int count) {
        var l = mcc$living();
        if (l != null) l.setArrowCount(count);
        else mcc$own().arrows = count;
    }

    public float getSwingProgress(float partialTicks) {
        var l = mcc$living();
        return l != null ? l.getAttackAnim(partialTicks) : 0;
    }

    public void swingArm(EnumHand hand) {
        var l = mcc$living();
        if (l != null) l.swing(mcc$hand(hand), true);
    }

    /** Advances the arm swing animation (the modern updateSwingTime: swing time, swinging flag, attack anim). */
    protected void updateArmSwingProgress() {
        mcc$modernStep("updateSwingTime");
    }

    /** 1.12.2 played the sound for everybody, which only the server's world does (the holder's client hears it from there), and threw the particles on both sides: Forge's server sends them. */
    public void renderBrokenItemStack(ItemStack stack) {
        var l = mcc$living();
        if (l == null || stack == null || stack.isEmpty()) return;
        if (l.level().isClientSide) org.kylebeep.legacyconnector.core.BrokenOnClient.particles(l, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack));
        else {
            l.level().playSound(null, l.getX(), l.getY(), l.getZ(), net.minecraft.sounds.SoundEvents.ITEM_BREAK, l.getSoundSource(), 0.8F, 0.8F + l.level().random.nextFloat() * 0.4F);
            org.kylebeep.legacyconnector.core.BrokenOnClient.send(l, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack));
        }
    }

    public void setJumping(boolean jumping) {
        var l = mcc$living();
        if (l != null) l.setJumping(jumping);
        else mcc$local_isJumping = jumping;
    }

    public float getAIMoveSpeed() {
        var l = mcc$living();
        if (l == null) return 0.1F;
        var h = mcc$livingHost();
        return h != null ? h.mcc$superSpeed() : l.getSpeed(); // the host's getSpeed asks a mod's own of this
    }

    public void setAIMoveSpeed(float speed) {
        var l = mcc$living();
        if (l != null) l.setSpeed(speed);
    }

    @Override
    public float getRotationYawHead() {
        return mcc$get$rotationYawHead(this);
    }

    @Override
    public void setRotationYawHead(float yaw) {
        mcc$set$rotationYawHead(this, yaw);
    }

    @Override
    public void setRenderYawOffset(float offset) {
        mcc$set$renderYawOffset(this, offset);
    }

    @Override
    public boolean canBeCollidedWith() {
        return mcc$hosted() ? !mcc$get$isDead(this) : super.canBeCollidedWith();
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() ? isEntityAlive() && !isOnLadder() : super.canBePushed();
    }

    public void onItemPickup(Entity entity, int count) {
        if (entity != null && entity.mcc$entity != null && mcc$entity instanceof LivingEntity l && !l.level().isClientSide()) l.take(entity.mcc$entity, count);
    }

    public void dismountEntity(Entity vehicle) {
        var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.DISMOUNT; // coremod hook site (no-op unless listed)
        if (site.listed() && site.active() && site.stands(this, vehicle)) return;
        if (mcc$entity == null) return;
        if (vehicle != null && vehicle.mcc$entity != null && mcc$entity instanceof LivingEntity l) {
            var spot = vehicle.mcc$entity.getDismountLocationForPassenger(l);
            mcc$entity.dismountTo(spot.x, spot.y, spot.z);
        }
    }

    public boolean attemptTeleport(double x, double y, double z) {
        var l = mcc$living();
        return l != null && l.randomTeleport(x, y, z, true);
    }

    public net.minecraft.world.entity.HumanoidArm mcc$arm() {
        var l = mcc$living();
        return l != null ? l.getMainArm() : net.minecraft.world.entity.HumanoidArm.RIGHT;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide getPrimaryHand() {
        return mcc$arm() == net.minecraft.world.entity.HumanoidArm.LEFT ? legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.LEFT
                : legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.RIGHT;
    }

    // ------------------------------------------------------------------ sounds (bridged for the host)

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getHurtSound(DamageSource source) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.GENERIC_HURT);
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getDeathSound() {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.GENERIC_DEATH);
    }

    protected legacyconnector.v1_12_2.net.minecraft.util.SoundEvent getFallSound(int height) {
        return org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(height > 4 ? net.minecraft.sounds.SoundEvents.GENERIC_BIG_FALL
                : net.minecraft.sounds.SoundEvents.GENERIC_SMALL_FALL);
    }

    protected float getSoundVolume() {
        return 1.0F;
    }

    protected float getSoundPitch() {
        return isChild() ? (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.5F : (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F;
    }

    public final void mcc$playHurtSound(DamageSource source) {
        playHurtSound(source);
    }

    protected void playHurtSound(DamageSource source) {
        var sound = getHurtSound(source);
        if (sound != null) playSound(sound, getSoundVolume(), getSoundPitch());
    }

    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$hurtSound(DamageSource source) {
        return getHurtSound(source);
    }

    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$fallSound(int height) {
        return getFallSound(height);
    }

    public final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent mcc$deathSound() {
        return getDeathSound();
    }

    public final float mcc$soundVolume() {
        return getSoundVolume();
    }

    public final float mcc$soundPitch() {
        return getSoundPitch();
    }

    // ------------------------------------------------------------------ held items and equipment (live stacks)

    /** One slot object per equipment slot: they are read hundreds of times per frame. */
    private LiveStacks1122.Equipment[] mcc$equipment;

    @Override
    public void mcc$left() {
        var l = mcc$living();
        var own = l == null ? null : new org.kylebeep.legacyconnector.v1_12_2.entity.LivingWithoutHost1122();
        if (own != null) {
            own.health = l.getHealth();
            own.absorption = l.getAbsorptionAmount();
            own.arrows = l.getArrowCount();
        }
        super.mcc$left();
        mcc$equipment = null;
        if (own != null) mcc$own = own;
    }

    private LiveStacks1122.Equipment mcc$equipment(LivingEntity l, net.minecraft.world.entity.EquipmentSlot slot) {
        if (mcc$equipment == null) mcc$equipment = new LiveStacks1122.Equipment[net.minecraft.world.entity.EquipmentSlot.values().length];
        var known = mcc$equipment[slot.ordinal()];
        return known != null && known.entity() == l ? known : (mcc$equipment[slot.ordinal()] = new LiveStacks1122.Equipment(l, slot));
    }

    private ItemStack mcc$slotView(net.minecraft.world.entity.EquipmentSlot slot) {
        LivingEntity l = mcc$living();
        if (l == null && mcc$own().gear[slot.ordinal()] != null) return mcc$own().gear[slot.ordinal()];
        return l == null ? ItemStack.EMPTY : LiveStacks1122.view(l, slot, mcc$equipment(l, slot));
    }

    private void mcc$slotPut(net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack) {
        LivingEntity l = mcc$living();
        if (l != null) LiveStacks1122.put(l, slot, mcc$equipment(l, slot), stack == null ? ItemStack.EMPTY : stack);
        else mcc$own().gear[slot.ordinal()] = stack;
    }

    /** 1.12: {@code getItemStackFromSlot(hand)}, so an entity that keeps its equipment itself (an override) answers with the stack it keeps, one object. */
    public ItemStack getHeldItem(EnumHand hand) {
        return getItemStackFromSlot(hand == EnumHand.OFF_HAND ? EntityEquipmentSlot.OFFHAND : EntityEquipmentSlot.MAINHAND);
    }

    public ItemStack getHeldItemMainhand() {
        return getHeldItem(EnumHand.MAIN_HAND);
    }

    public ItemStack getHeldItemOffhand() {
        return getHeldItem(EnumHand.OFF_HAND);
    }

    public void setHeldItem(EnumHand hand, ItemStack stack) {
        setItemStackToSlot(hand == EnumHand.OFF_HAND ? EntityEquipmentSlot.OFFHAND : EntityEquipmentSlot.MAINHAND, stack);
    }

    public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
        if (slot == null) return ItemStack.EMPTY;
        return mcc$slotView(mcc$slot(slot));
    }

    /**
     * Held or worn items of a loaded tag that the modern host could not read: a mod's own tag, given to {@code readFromNBT} or a command, has them as
     * 1.12.2 wrote them. The host has read the others.
     */
    protected final void mcc$olderSlots(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, String key, EntityEquipmentSlot... slots) {
        if (!tag.hasKey(key, 9)) return;
        var list = tag.getTagList(key, 10);
        for (int i = 0; i < Math.min(slots.length, list.tagCount()); i++) {
            var item = list.getCompoundTagAt(i);
            if (org.kylebeep.legacyconnector.core.SavedLiving.older(item.mcc$modern())) mcc$putLoaded(slots[i], item);
        }
    }

    /** A loaded stack, of the old shape or the present one: into the slot itself, as the original's reader did, past a mod's {@link #setItemStackToSlot}. */
    protected final void mcc$putLoaded(EntityEquipmentSlot slot, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound item) {
        LivingEntity l = mcc$living();
        if (l == null) {
            mcc$own().gear[mcc$slot(slot).ordinal()] = new ItemStack(item);
            return;
        }
        var stack = org.kylebeep.legacyconnector.core.SavedLiving.stack(l, item.mcc$modern());
        org.kylebeep.legacyconnector.core.SavedLiving.put(l, mcc$slot(slot), stack != null ? stack : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new ItemStack(item)));
    }

    @Override
    public void setItemStackToSlot(EntityEquipmentSlot slot, ItemStack stack) {
        if (slot != null) mcc$slotPut(mcc$slot(slot), stack);
    }

    /** Phantom: redirected to {@link #mcc$get$handInventory} (main hand, off hand: a live view of the entity's equipment). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> handInventory;
    /** Phantom: redirected to {@link #mcc$get$armorArray} (feet, legs, chest, head: a live view of the entity's equipment). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> armorArray;

    public static legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> mcc$get$handInventory(EntityLivingBase e) {
        return e.mcc$equipmentView(new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND, EntityEquipmentSlot.OFFHAND});
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> mcc$get$armorArray(EntityLivingBase e) {
        return e.mcc$equipmentView(new EntityEquipmentSlot[] {EntityEquipmentSlot.FEET, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.CHEST,
                EntityEquipmentSlot.HEAD});
    }

    /** A fixed-size list reading and writing the given equipment slots (1.12 kept equipment in such lists, which mods read directly). */
    private legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> mcc$equipmentView(EntityEquipmentSlot[] slots) {
        java.util.List<ItemStack> view = new java.util.AbstractList<>() {
            @Override
            public ItemStack get(int index) {
                return getItemStackFromSlot(slots[index]);
            }

            @Override
            public ItemStack set(int index, ItemStack element) {
                ItemStack old = getItemStackFromSlot(slots[index]);
                setItemStackToSlot(slots[index], element);
                return old;
            }

            @Override
            public int size() {
                return slots.length;
            }
        };
        return new legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack>(view, ItemStack.EMPTY) {
        };
    }

    public boolean hasItemInSlot(EntityEquipmentSlot slot) {
        return !getItemStackFromSlot(slot).isEmpty();
    }

    /** Players answer the item handler capability with their inventory instead. */
    protected boolean mcc$equipmentCap() {
        return true;
    }

    private legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.EntityEquipmentInvWrapper mcc$armorHandler;
    private legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.EntityEquipmentInvWrapper mcc$handHandler;
    private legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.CombinedInvWrapper mcc$joinedHandler;

    private legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandlerModifiable mcc$equipmentHandler(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        if (mcc$joinedHandler == null) {
            mcc$armorHandler = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.EntityEquipmentInvWrapper(this, EntityEquipmentSlot.Type.ARMOR);
            mcc$handHandler = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.EntityEquipmentInvWrapper(this, EntityEquipmentSlot.Type.HAND);
            mcc$joinedHandler = new legacyconnector.v1_12_2.net.minecraftforge.items.wrapper.CombinedInvWrapper(mcc$armorHandler, mcc$handHandler);
        }
        return facing == null ? mcc$joinedHandler : facing.getAxis().isVertical() ? mcc$handHandler : mcc$armorHandler;
    }

    /** Forge 1.12.2 gave every living entity its equipment as an item handler (up: hands, a side: armour, null: both); mods such as TF2's mercenary GUI read it. */
    @Override
    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        if (mcc$equipmentCap() && capability != null && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return true;
        return super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        T own = super.getCapability(capability, facing);
        if (own != null) return own;
        if (mcc$equipmentCap() && capability != null && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return (T) mcc$equipmentHandler(facing);
        return null;
    }

    /** 1.12 returned the live {@code armorArray} (a NonNullList; mods cast it, e.g. TF2's {@code ISpecialArmor.ArmorProperties.applyArmor(this, (NonNullList) getArmorInventoryList(), ...)}). */
    @Override
    public Iterable<ItemStack> getArmorInventoryList() {
        return mcc$get$armorArray(this);
    }

    @Override
    public Iterable<ItemStack> getHeldEquipment() {
        return mcc$get$handInventory(this);
    }

    /** 1.8: the stack in use for a duration (a bow drawn): the main hand's use. */
    public void setItemInUse(ItemStack stack, int duration) {
        setActiveHand(EnumHand.MAIN_HAND);
    }

    public void setActiveHand(EnumHand hand) {
        var l = mcc$living();
        if (l != null) l.startUsingItem(mcc$hand(hand));
    }

    public EnumHand getActiveHand() {
        var l = mcc$living();
        return l == null || l.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
    }

    public boolean isHandActive() {
        var l = mcc$living();
        return l != null && l.isUsingItem();
    }

    public ItemStack getActiveItemStack() {
        return mcc$get$activeItemStack(this);
    }

    public int getItemInUseCount() {
        var l = mcc$living();
        return l == null ? 0 : l.getUseItemRemainingTicks();
    }

    public int getItemInUseMaxCount() {
        var l = mcc$living();
        return l == null || !l.isUsingItem() ? 0 : l.getTicksUsingItem();
    }

    public void stopActiveHand() {
        var l = mcc$living();
        if (l != null) l.releaseUsingItem();
    }

    public void resetActiveHand() {
        var l = mcc$living();
        if (l != null) l.stopUsingItem();
    }

    /**
     * Ticks one arm swing takes: 6, shortened by haste (and the conduit power), lengthened by mining fatigue (1.12 private, mods
     * reach it through access transformers to time their own swings).
     */
    public int getArmSwingAnimationEnd() {
        var l = mcc$living();
        if (l == null) return 6;
        if (net.minecraft.world.effect.MobEffectUtil.hasDigSpeed(l)) return 6 - (1 + net.minecraft.world.effect.MobEffectUtil.getDigSpeedAmplification(l));
        var fatigue = l.getEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN);
        return fatigue != null ? 6 + (1 + fatigue.getAmplifier()) * 2 : 6;
    }

    /** Whether a raised shield stops this damage (the source comes from the front and does not bypass shields). */
    public boolean canBlockDamageSource(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        var l = mcc$living();
        if (l == null || source == null) return false;
        try {
            return l.isDamageSourceBlocked(source.mcc$modern(l.level()));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isActiveItemStackBlocking() {
        var l = mcc$living();
        return l != null && l.isBlocking();
    }

    /** The item in use was eaten or drunk: what is left of it goes into the hand (mods' mobs add to it, fake players call it themselves). */
    protected void onItemUseFinish() {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.LivingHost1122 host) {
            host.mcc$superCompleteUsingItem();
            return;
        }
        // with the crumbs, and for a server's player the word to its own client first (status 9: it ends the use there too)
        org.kylebeep.legacyconnector.core.entity.ItemUse.complete(mcc$living());
    }

    public final void mcc$onItemUseFinish() {
        onItemUseFinish();
    }

    /** One tick of the item use. The game takes it for every entity it ticks, so only a mod's own player that is never ticked gets here. */
    protected void updateActiveHand() {
        org.kylebeep.legacyconnector.core.entity.ItemUse.step(mcc$living());
    }

    public static net.minecraft.world.InteractionHand mcc$hand(EnumHand hand) {
        return hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
    }

    public static net.minecraft.world.entity.EquipmentSlot mcc$slot(EntityEquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND -> net.minecraft.world.entity.EquipmentSlot.MAINHAND;
            case OFFHAND -> net.minecraft.world.entity.EquipmentSlot.OFFHAND;
            case FEET -> net.minecraft.world.entity.EquipmentSlot.FEET;
            case LEGS -> net.minecraft.world.entity.EquipmentSlot.LEGS;
            case CHEST -> net.minecraft.world.entity.EquipmentSlot.CHEST;
            case HEAD -> net.minecraft.world.entity.EquipmentSlot.HEAD;
        };
    }

    public static EntityEquipmentSlot mcc$slot(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot) {
            case OFFHAND -> EntityEquipmentSlot.OFFHAND;
            case FEET -> EntityEquipmentSlot.FEET;
            case LEGS -> EntityEquipmentSlot.LEGS;
            case CHEST -> EntityEquipmentSlot.CHEST;
            case HEAD -> EntityEquipmentSlot.HEAD;
            default -> EntityEquipmentSlot.MAINHAND;
        };
    }

    // ------------------------------------------------------------------ potion effects

    public void addPotionEffect(PotionEffect effect) {
        var l = mcc$living();
        if (effect == null) return;
        if (l == null) {
            if (effect.getPotion() == null || !isPotionApplicable(effect)) return;
            var old = mcc$own().effects.get(effect.getPotion());
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent.PotionAddedEvent(this, old, effect));
            if (old == null) {
                mcc$own().effects.put(effect.getPotion(), effect);
                onNewPotionEffect(effect);
            } else {
                old.combine(effect);
                onChangedPotionEffect(old, true);
            }
            return;
        }
        var modern = effect.mcc$toModern();
        if (modern != null && (mcc$hosted() || mcc$takes(effect))) l.addEffect(modern);
    }

    /** {@link #isPotionApplicable} is being asked for an effect the game is about to add. */
    private boolean mcc$adding;

    /** A mod's own class behind one of the game's entities (a machine's player) may refuse the effect; a host asks its mob by itself. */
    private boolean mcc$takes(PotionEffect effect) {
        if (!org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(getClass(), "isPotionApplicable", PotionEffect.class)) return true;
        mcc$adding = true;
        try {
            return isPotionApplicable(effect);
        } finally {
            mcc$adding = false;
        }
    }

    public boolean isPotionActive(Potion potion) {
        var l = mcc$living();
        if (l == null) return potion != null && mcc$own().effects.containsKey(potion);
        var holder = potion == null ? null : potion.mcc$modern();
        return holder != null && l.hasEffect(holder);
    }

    public PotionEffect getActivePotionEffect(Potion potion) {
        var l = mcc$living();
        if (l == null) return potion == null ? null : mcc$own().effects.get(potion);
        var holder = potion == null ? null : potion.mcc$modern();
        if (holder == null) return null;
        var e = l.getEffect(holder);
        return e == null ? null : PotionEffect.mcc$fromModern(e);
    }

    public PotionEffect removeActivePotionEffect(Potion potion) {
        if (mcc$living() == null) return potion == null ? null : mcc$own().effects.remove(potion);
        PotionEffect old = getActivePotionEffect(potion);
        removePotionEffect(potion);
        return old;
    }

    public void removePotionEffect(Potion potion) {
        var l = mcc$living();
        if (l == null) {
            if (potion == null || legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent.PotionRemoveEvent(this, potion))) return;
            var gone = removeActivePotionEffect(potion);
            if (gone != null) onFinishedPotionEffect(gone);
            return;
        }
        var holder = potion == null ? null : potion.mcc$modern();
        if (holder != null) l.removeEffect(holder);
    }

    private java.util.List<PotionEffect> mcc$activeEffects() {
        java.util.List<PotionEffect> out = new java.util.ArrayList<>();
        var l = mcc$living();
        if (l != null) {
            for (var e : l.getActiveEffects()) {
                var p = PotionEffect.mcc$fromModern(e);
                if (p != null) out.add(p);
            }
        } else if (mcc$own != null) out.addAll(mcc$own.effects.values());
        return out;
    }

    /** 1.12.2 handed out its own values: an effect taken out of them is taken from the mob. */
    public java.util.Collection<PotionEffect> getActivePotionEffects() {
        return org.kylebeep.legacyconnector.core.LiveView.of(mcc$activeEffects(), e -> removePotionEffect(e.getPotion()));
    }

    /** 1.12.2 handed out its own map: what is taken out of it or put into it changes the mob's effects. */
    public java.util.Map<Potion, PotionEffect> getActivePotionMap() {
        var out = new org.kylebeep.legacyconnector.core.LiveView.Mapped<Potion, PotionEffect>(this::addPotionEffect, e -> removePotionEffect(e.getPotion()));
        for (PotionEffect e : mcc$activeEffects()) out.hold(e.getPotion(), e);
        return out;
    }

    public void clearActivePotions() {
        var l = mcc$living();
        if (l != null) l.removeAllEffects();
        else if (mcc$get$world(this) == null || mcc$ownServer()) for (var effect : mcc$activeEffects()) mcc$takeOwn(effect);
    }

    private void mcc$takeOwn(PotionEffect effect) {
        if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent.PotionRemoveEvent(this, effect))) return;
        if (mcc$own().effects.remove(effect.getPotion()) != null) onFinishedPotionEffect(effect);
    }

    /** Forge: removes every effect {@code stack} cures (milk cures all vanilla effects). */
    public void curePotionEffects(ItemStack stack) {
        var l = mcc$living();
        if (mcc$ownServer()) for (var effect : mcc$activeEffects()) if (effect.isCurativeItem(stack)) mcc$takeOwn(effect);
        if (l == null || l.level().isClientSide()) return;
        var cure = org.kylebeep.legacyconnector.v1_12_2.entity.Cures1122.cure(stack);
        if (cure != null) l.removeEffectsCuredBy(cure);
    }

    public boolean isPotionApplicable(PotionEffect effect) {
        if (effect == null) return false;
        if (mcc$adding) return true; // the game asks, and posts the event, when the effect is added
        var l = mcc$living();
        if (l != null && !mcc$hosted()) {
            var modern = effect.mcc$toModern();
            // asks PotionApplicableEvent first, as Forge did here
            return modern == null || net.neoforged.neoforge.common.CommonHooks.canMobEffectBeApplied(l, modern);
        }
        if (l == null) { // nobody else posts it
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent.PotionApplicableEvent(this, effect);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
            var result = event.getResult();
            if (result != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT)
                return result == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
        }
        if (getCreatureAttribute() == EnumCreatureAttribute.UNDEAD) {
            Potion p = effect.getPotion();
            return p != legacyconnector.v1_12_2.net.minecraft.init.MobEffects.REGENERATION && p != legacyconnector.v1_12_2.net.minecraft.init.MobEffects.POISON;
        }
        return true;
    }

    /** The game is telling of an effect whose attribute changes it has made itself. */
    private boolean mcc$effectsDone;

    private void mcc$told(Runnable callback) {
        boolean outer = mcc$effectsDone;
        mcc$effectsDone = true;
        try {
            callback.run();
        } finally {
            mcc$effectsDone = outer;
        }
    }

    /** Whether one of the three callbacks below was called by a mod, on the server: then they change the attributes, as they did. */
    private boolean mcc$ownCall(PotionEffect effect) {
        var l = mcc$living();
        return !mcc$effectsDone && effect != null && effect.getPotion() != null && (l != null ? !l.level().isClientSide() : mcc$ownServer());
    }

    protected void onNewPotionEffect(PotionEffect effect) {
        if (mcc$ownCall(effect)) effect.getPotion().applyAttributesModifiersToEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    /**
     * Wears the armour by the damage taken; empty in 1.12's EntityLivingBase too (players and mods' mobs override it). Mods reach it by
     * reflection (Techguns' DamageSystem looks it up for every hit on its NPCs; without it the lookup got a placeholder and each melee hit failed).
     */
    protected void damageArmor(float damage) {
    }

    protected void onChangedPotionEffect(PotionEffect effect, boolean reapply) {
        if (!reapply || !mcc$ownCall(effect)) return;
        effect.getPotion().removeAttributesModifiersFromEntity(this, getAttributeMap(), effect.getAmplifier());
        effect.getPotion().applyAttributesModifiersToEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    protected void onFinishedPotionEffect(PotionEffect effect) {
        if (mcc$ownCall(effect)) effect.getPotion().removeAttributesModifiersFromEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    /** Whether every effect comes from a beacon or the like. */
    public static boolean areAllPotionsAmbient(java.util.Collection<PotionEffect> potionEffects) {
        for (PotionEffect effect : potionEffects) if (!effect.getIsAmbient()) return false;
        return true;
    }

    protected void updatePotionEffects() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superTickEffects();
    }

    public final void mcc$updatePotionEffects() {
        updatePotionEffects();
    }

    /** The bubbles and the invisibility are worked out again with the next tick of the effects. */
    protected void markPotionsDirty() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superEffectsDirty();
    }

    /** Works out the bubbles and the invisibility of the effects (server side, after they changed). */
    protected void updatePotionMetadata() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superEffectMetadata();
        else setInvisible(isPotionActive(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.INVISIBILITY));
    }

    public final void mcc$updatePotionMetadata() {
        updatePotionMetadata();
    }

    /** No bubbles. */
    protected void resetPotionEffectMetadata() {
        var h = mcc$livingHost();
        if (h != null) h.mcc$superRemoveBubbles();
    }

    /** The first hurt of a fight, and its end (the combat tracker's; players tell their client). */
    public void sendEnterCombat() {
    }

    public void sendEndCombat() {
    }

    public void setPartying(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean partying) {
    }

    @Override
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
    }

    // ------------------------------------------------------------------ combat and Forge attributes (area E, 1.12.2)

    /** Forge's swim speed attribute (NeoForge's swim speed). */
    public static final legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute SWIM_SPEED =
            new legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute(null, "forge.swimSpeed", 1.0D, 0.0D, 1024.0D).setShouldWatch(true);
    @Deprecated
    public EntityLivingBase revengeTarget;
    @Deprecated
    public int ticksSinceLastSwing;
    private int mcc$local_ticksSinceLastSwing;
    @Deprecated
    public int ticksElytraFlying;
    private legacyconnector.v1_12_2.net.minecraft.util.CombatTracker mcc$combatTracker;

    public static EntityLivingBase mcc$get$revengeTarget(EntityLivingBase e) {
        return e.mcc$base$getRevengeTarget();
    }

    public static void mcc$set$revengeTarget(EntityLivingBase e, EntityLivingBase v) {
        e.mcc$base$setRevengeTarget(v);
    }

    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 mcc$SWING =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.world.entity.LivingEntity.class, "attackStrengthTicker");

    /** Ticks since the last attack, without a limit (the modern attack strength ticker for players; kept locally for other entities). */
    public static int mcc$get$ticksSinceLastSwing(EntityLivingBase e) {
        if (e.mcc$entity instanceof net.minecraft.world.entity.player.Player p) return mcc$SWING.getInt(p);
        return e.mcc$local_ticksSinceLastSwing;
    }

    public static void mcc$set$ticksSinceLastSwing(EntityLivingBase e, int v) {
        if (e.mcc$entity instanceof net.minecraft.world.entity.player.Player p) mcc$SWING.set(p, v);
        e.mcc$local_ticksSinceLastSwing = v;
    }

    public static int mcc$get$ticksElytraFlying(EntityLivingBase e) {
        return e.mcc$base$getTicksElytraFlying();
    }

    public static void mcc$set$ticksElytraFlying(EntityLivingBase e, int v) {
        // counted by the modern entity
    }

    public legacyconnector.v1_12_2.net.minecraft.util.CombatTracker getCombatTracker() {
        if (mcc$combatTracker == null) mcc$combatTracker = new legacyconnector.v1_12_2.net.minecraft.util.CombatTracker(this);
        return mcc$combatTracker;
    }

    /** Plays the sound of putting on a piece of equipment. */
    protected void playEquipSound(ItemStack stack) {
        var l = mcc$living();
        if (l == null || stack == null || stack.isEmpty()) return;
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        if (stack.getItem() instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemArmor worn && worn.getArmorMaterial() != null
                && worn.getArmorMaterial().getSoundEvent() != null) {
            playSound(worn.getArmorMaterial().getSoundEvent(), 1.0F, 1.0F);
            return;
        }
        var equippable = modern.getItem() instanceof net.minecraft.world.item.ArmorItem armor ? armor.getEquipSound().value() : net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC.value();
        l.playSound(equippable, 1.0F, 1.0F);
    }

    /** Turns the body towards the movement direction, at most 75 degrees from the head; returns the walk animation direction. */
    public final float mcc$turnBody(float yaw, float distance) {
        return updateDistance(yaw, distance);
    }

    protected float updateDistance(float yaw, float distance) {
        float body = mcc$get$renderYawOffset(this);
        float f = net.minecraft.util.Mth.wrapDegrees(yaw - body);
        body += f * 0.3F;
        float rotationYaw = mcc$get$rotationYaw(this);
        float f1 = net.minecraft.util.Mth.wrapDegrees(rotationYaw - body);
        boolean backwards = f1 < -90.0F || f1 >= 90.0F;
        if (f1 < -75.0F) f1 = -75.0F;
        if (f1 >= 75.0F) f1 = 75.0F;
        body = rotationYaw - f1;
        if (f1 * f1 > 2500.0F) body += f1 * 0.2F;
        mcc$set$renderYawOffset(this, body);
        return backwards ? -distance : distance;
    }

    private static final java.lang.reflect.Method MCC$HURT_SHIELD = mcc$method(LivingEntity.class, "hurtCurrentlyUsedShield", float.class);

    /** Wears the raised shield by the blocked damage (players' shields; other entities have none to wear). */
    protected void damageShield(float damage) {
        var l = mcc$living();
        if (l == null || MCC$HURT_SHIELD == null) return;
        try {
            MCC$HURT_SHIELD.invoke(l, damage);
        } catch (ReflectiveOperationException e) {
            // the shield keeps its durability
        }
    }

    /** The yaw change a wandering mob wants (read by its movement; mods set it from their own AI). */
    public float randomYawVelocity;

    /** A shield took a hit: the attacker is pushed back from the blocker. */
    protected void blockUsingShield(EntityLivingBase attacker) {
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.shieldBlocked(this, attacker); // coremod hook site (no-op unless listed)
        if (attacker != null) attacker.knockBack(this, 0.5F, mcc$x() - attacker.mcc$x(), mcc$z() - attacker.mcc$z());
    }

    // ------------------------------------------------------------------ 1.8 forms

    /** 1.8: potions by numeric id. */
    public boolean isPotionActive(int id) {
        Potion potion = Potion.getPotionById(id);
        return potion != null && isPotionActive(potion);
    }

    /** 1.8: potions by numeric id. */
    public void removePotionEffect(int id) {
        Potion potion = Potion.getPotionById(id);
        if (potion != null) removePotionEffect(potion);
    }

    /**
     * 1.8: what the entity wears, feet first; mobs and armour stands had the held item before it, players only the armour (a copy of the list, live stacks,
     * null for an empty place).
     */
    @Override
    public ItemStack[] getInventory() {
        int held = this instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer ? 0 : 1;
        ItemStack[] out = new ItemStack[4 + held];
        for (int i = 0; i < out.length; i++) {
            ItemStack stack = getEquipmentInSlot(i + 1 - held);
            out[i] = stack == null || stack.isEmpty() ? null : stack;
        }
        return out;
    }

    /** 1.8: 0 is the held item, 1 to 4 boots to helmet. */
    public ItemStack getEquipmentInSlot(int slot) {
        return org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.getEquipmentInSlot(this, slot);
    }

    /** 1.8: 0 is the boots. */
    public ItemStack getCurrentArmor(int slot) {
        return org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.getCurrentArmor(this, slot);
    }

    /** 1.8: 0 is the held item, 1 to 4 boots to helmet. */
    public void setCurrentItemOrArmor(int slot, ItemStack stack) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.Redirects189.setCurrentItemOrArmor(this, slot, stack);
    }

    /** 1.8: there was one hand. */
    public ItemStack getHeldItem() {
        return getHeldItemMainhand();
    }

    private org.kylebeep.legacyconnector.core.CameraPitch mcc$cameraPitch;

    /** Only players have it, here as in the old game. */
    private org.kylebeep.legacyconnector.core.CameraPitch mcc$cameraPitch() {
        if (mcc$cameraPitch == null) mcc$cameraPitch = new org.kylebeep.legacyconnector.core.CameraPitch();
        if (mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            mcc$cameraPitch.at(p.tickCount, p.getDeltaMovement().y, p.onGround() || p.getHealth() <= 0.0F);
        }
        return mcc$cameraPitch;
    }

    public static float mcc$get$cameraPitch(EntityLivingBase e) {
        return e.mcc$cameraPitch().now();
    }

    public static void mcc$set$cameraPitch(EntityLivingBase e, float v) {
        e.mcc$cameraPitch().now(v);
    }

    public static float mcc$get$prevCameraPitch(EntityLivingBase e) {
        return e.mcc$cameraPitch().before();
    }

    public static void mcc$set$prevCameraPitch(EntityLivingBase e, float v) {
        e.mcc$cameraPitch().before(v);
    }

    private int mcc$local_arrowHitTimer;

    public static int mcc$get$arrowHitTimer(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? m.removeArrowTime : e.mcc$local_arrowHitTimer;
    }

    public static void mcc$set$arrowHitTimer(EntityLivingBase e, int v) {
        var m = e.mcc$living();
        if (m != null) m.removeArrowTime = v;
        else e.mcc$local_arrowHitTimer = v;
    }

    private float mcc$local_lastDamage;

    public static float mcc$get$lastDamage(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lastHurt(m) : e.mcc$local_lastDamage;
    }

    public static void mcc$set$lastDamage(EntityLivingBase e, float v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLastHurt(m, v);
        else e.mcc$local_lastDamage = v;
    }

    private ItemStack mcc$local_activeItemStack = ItemStack.EMPTY;

    public static ItemStack mcc$get$activeItemStack(EntityLivingBase e) {
        var m = e.mcc$living();
        if (m == null) return e.mcc$local_activeItemStack;
        // the stack itself, not whether the entity says it uses one: on a client that is the server's word, which an entity of the client alone never gets
        var used = m.getUseItem();
        if (used.isEmpty()) return ItemStack.EMPTY;
        // not getActiveItemStack: a mod's override may read this field
        return e.getHeldItem(used == m.getMainHandItem() ? EnumHand.MAIN_HAND : used == m.getOffhandItem() ? EnumHand.OFF_HAND : e.getActiveHand());
    }

    /** A mod that counts the use itself puts the hand's stack here when it was exchanged for an equal one; the game ends only the use of the very stack in the hand. */
    public static void mcc$set$activeItemStack(EntityLivingBase e, ItemStack v) {
        e.mcc$local_activeItemStack = v;
        var m = e.mcc$living();
        if (m == null || !m.isUsingItem() || v == null) return;
        var held = m.getItemInHand(m.getUsedItemHand());
        var given = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernRead(v);
        org.kylebeep.legacyconnector.core.entity.ItemUse.using(m, net.minecraft.world.item.ItemStack.matches(held, given) ? held : given.copy());
    }

    private int mcc$local_activeItemStackUseCount;

    public static int mcc$get$activeItemStackUseCount(EntityLivingBase e) {
        var m = e.mcc$living();
        return m != null ? m.getUseItemRemainingTicks() : e.mcc$local_activeItemStackUseCount;
    }

    public static void mcc$set$activeItemStackUseCount(EntityLivingBase e, int v) {
        var m = e.mcc$living();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.LIVING_USE_LEFT.set(m, v);
        else e.mcc$local_activeItemStackUseCount = v;
    }

    /** After a fall of more than three blocks the block landed on throws up dust, its own ({@code addLandingEffects}) or the game's; then the fall is dealt with. */
    @Override
    protected void updateFallState(double y, boolean onGroundIn, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!isInWater()) handleWaterMovement();
        float fallen = mcc$get$fallDistance(this);
        if (onGroundIn && fallen > 3.0F && state != null && mcc$world() instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world && !world.isRemote) {
            float over = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.ceil(fallen - 3.0F);
            if (!state.getBlock().isAir(state, world, pos)) {
                int count = (int) (150.0D * Math.min((double) (0.2F + over / 15.0F), 2.5D));
                if (!state.getBlock().addLandingEffects(state, world, pos, state, this, count)) {
                    world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_DUST, mcc$x(), mcc$y(), mcc$z(), count, 0.0D, 0.0D, 0.0D, 0.15000000596046448D,
                            legacyconnector.v1_12_2.net.minecraft.block.Block.getStateId(state));
                }
            }
        }
        super.updateFallState(y, onGroundIn, state, pos);
    }
}
