package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

public abstract class EntityLivingBase extends Entity {
    /** Minecraft 1.5.2 and older: the entity's texture as a string path (read by {@code RenderLiving}, see Textures152). */
    public String texture = DEFAULT_TEXTURE;
    /** The default of {@link #texture}, compared by identity: a mod that sets its own path makes {@code Render} use it. */
    public static final String DEFAULT_TEXTURE = new String("/mob/char.png");

    /** Minecraft 1.5.2: overridable by mods that switch texture at run time. */
    public String getTexture() {
        return texture;
    }

    /** Minecraft 1.4.7's numeric drop (a mod's reflection finds it by name; the bridge turns an override into {@code getDropItem}). */
    protected int getDropItemId() {
        return 0;
    }

    @Deprecated
    public float rotationYawHead;
    /** Phantom field: last tick's head yaw, which renderers lerp with {@code rotationYawHead} (a field that stayed 0 made models turn from 0 to the head yaw every frame). */
    @Deprecated
    public float prevRotationYawHead;
    @Deprecated
    public float renderYawOffset;
    @Deprecated
    public float prevRenderYawOffset;
    @Deprecated
    public int hurtTime;
    /** Phantom field: ticks since a player (or a machine that says so) last hit it; 0 means no experience and rare drops. */
    @Deprecated
    public int recentlyHit;
    /** Phantom fields: the arm swing (the modern {@code swinging}, {@code swingTime}, {@code attackAnim}, {@code oAttackAnim}). */
    @Deprecated
    public boolean isSwingInProgress;
    @Deprecated
    public int swingProgressInt;
    @Deprecated
    public float swingProgress;
    @Deprecated
    public float prevSwingProgress;
    @Deprecated
    public int deathTime;
    @Deprecated
    public float prevHealth;

    private legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap mcc$attributeMap;
    public int attackTime;
    /**
     * Client: where the server last put the entity and over how many ticks to get there ({@link #setPositionAndRotation2}). 1.7.10's
     * {@code onLivingUpdate} walked there; mobs with an update of their own that never calls it (copies of the ender dragon) read
     * these and move themselves.
     */
    public int newPosRotationIncrements;
    public double newPosX, newPosY, newPosZ, newRotationYaw, newRotationPitch;
    /** Phantom field: the modern idle time, which a player nearby and damage set back to 0 and the despawn rules read. */
    @Deprecated
    protected int entityAge;
    private int mcc$idle;

    public static int mcc$get$entityAge(EntityLivingBase e) {
        return e.mcc$entity != null ? e.mcc$living().getNoActionTime() : e.mcc$idle;
    }

    public static void mcc$set$entityAge(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) e.mcc$living().setNoActionTime(v);
        else e.mcc$idle = v;
    }

    protected float randomYawVelocity;
    /** Phantom field: {@link #mcc$get$jumpTicks} (the modern jump cooldown; mods also reach it by field position). */
    @Deprecated
    protected int jumpTicks;
    private int mcc$local_jumpTicks;

    /** jumpTicks: the modern jump cooldown ({@code noJumpDelay}). */
    public static int mcc$get$jumpTicks(EntityLivingBase e) {
        return e.mcc$entity != null ? org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.noJumpDelay(e.mcc$living()) : e.mcc$local_jumpTicks;
    }

    public static void mcc$set$jumpTicks(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setNoJumpDelay(e.mcc$living(), v);
        else e.mcc$local_jumpTicks = v;
    }

    /** Phantom field: accesses are redirected to {@code mcc$get$moveForward} (the modern forward input). */
    @Deprecated
    public float moveForward;
    private float mcc$local_moveForward;
    /** Phantom field: accesses are redirected to {@code mcc$get$moveStrafing} (the modern strafe input). */
    @Deprecated
    public float moveStrafing;
    private float mcc$local_moveStrafing;

    /**
     * Phantom field: the legacy {@code isJumping} input. Modern mobs reset their jumping flag from their jump control right
     * after the AI step, so a flag the legacy AI sets is handed to that control at the end of the step ({@link #mcc$applyJump}).
     */
    @Deprecated
    public boolean isJumping;
    private boolean mcc$local_isJumping;
    private boolean mcc$jumpPulse;

    /** Phantom fields: the legacy limb swing is the modern walk animation (position, speed, previous speed), see {@code core.LimbSwing}. */
    @Deprecated
    public float limbSwing;
    private float mcc$local_limbSwing;
    @Deprecated
    public float limbSwingAmount;
    private float mcc$local_limbSwingAmount;
    @Deprecated
    public float prevLimbSwingAmount;
    private float mcc$local_prevLimbSwingAmount;

    public static float mcc$get$limbSwing(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? org.kylebeep.legacyconnector.core.LimbSwing.swing(l) : e.mcc$local_limbSwing;
    }

    public static void mcc$set$limbSwing(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.core.LimbSwing.swing(l, v);
        else e.mcc$local_limbSwing = v;
    }

    public static float mcc$get$limbSwingAmount(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? org.kylebeep.legacyconnector.core.LimbSwing.amount(l) : e.mcc$local_limbSwingAmount;
    }

    public static void mcc$set$limbSwingAmount(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.core.LimbSwing.amount(l, v);
        else e.mcc$local_limbSwingAmount = v;
    }

    public static float mcc$get$prevLimbSwingAmount(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? org.kylebeep.legacyconnector.core.LimbSwing.prevAmount(l) : e.mcc$local_prevLimbSwingAmount;
    }

    public static void mcc$set$prevLimbSwingAmount(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.core.LimbSwing.prevAmount(l, v);
        else e.mcc$local_prevLimbSwingAmount = v;
    }
    /** Phantom field: the horizontal speed in the air (the host's flying speed reads it). */
    @Deprecated
    public float jumpMovementFactor;
    private float mcc$local_jumpMovementFactor = 0.02F;

    public static boolean mcc$get$isJumping(EntityLivingBase e) {
        // a player's flag is the game's own (the local player's input sets it each tick): a coremod's movement code (Smart Moving) reads the jump key here
        if (e.mcc$entity instanceof net.minecraft.world.entity.player.Player p) return org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.jumping(p);
        return e.mcc$local_isJumping;
    }

    public static void mcc$set$isJumping(EntityLivingBase e, boolean v) {
        if (e.mcc$entity instanceof net.minecraft.world.entity.player.Player p) {
            p.setJumping(v);
            return;
        }
        e.mcc$local_isJumping = v;
        if (v) e.mcc$jumpPulse = true;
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

    /** One jump for the coming movement step (the legacy AI asked for it this tick). */
    public final void mcc$pulseJump() {
        mcc$jumpPulse = true;
    }

    /** Called at the end of the legacy AI step: passes what the legacy AI asked (isJumping) on to the modern jump control. */
    public final void mcc$applyJump() {
        if ((mcc$local_isJumping || mcc$jumpPulse) && mcc$entity instanceof net.minecraft.world.entity.Mob m) m.getJumpControl().jump();
        mcc$jumpPulse = false;
    }

    public static float mcc$get$moveForward(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? l.zza : e.mcc$local_moveForward;
    }

    public static void mcc$set$moveForward(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof LivingEntity l) l.zza = v;
        else e.mcc$local_moveForward = v;
    }

    public static float mcc$get$moveStrafing(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? l.xxa : e.mcc$local_moveStrafing;
    }

    public static void mcc$set$moveStrafing(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof LivingEntity l) l.xxa = v;
        else e.mcc$local_moveStrafing = v;
    }

    public EntityLivingBase(World world) {
        super(world);
        if (!mcc$existingNativeView() || mcc$ownAttributes(getClass())) applyEntityAttributes();
        mcc$applyLegacyMaxHealth();
        // a view of an entity that exists already (a class swap) leaves its health alone
        if ((mcc$entity == null || mcc$entity instanceof LivingEntity) && !mcc$existingNativeView()) mcc$startHealth();
    }

    /** Whether a mod's class below the game's own gives its mob attributes. */
    private static boolean mcc$ownAttributes(Class<?> type) {
        for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "applyEntityAttributes")) return true;
        }
        return false;
    }

    private static final java.util.Set<String> mcc$startHealthFailed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The original constructor's {@code setHealth(getMaxHealth())}: the mob's own override runs in it. One that fails there (it would have ended the
     * original game) does not keep the mob from being made.
     */
    private void mcc$startHealth() {
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h
                && !org.kylebeep.legacyconnector.v1_7_10.entity.StartHealth.throughMethod(getClass())) {
            h.mcc$superSetHealth(getMaxHealth());
            return;
        }
        try {
            setHealth(getMaxHealth());
        } catch (RuntimeException | LinkageError e) {
            if (mcc$startHealthFailed.add(getClass().getName()))
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("setHealth of {} failed in its constructor (reported once)", getClass().getName(), e);
            if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superSetHealth(getMaxHealth());
            else if (mcc$entity == null) mcc$own().health = getMaxHealth();
        }
    }

    // ------------------------------------------------------------------ without an entity of the game

    /** No initializer: the constructor of {@link Entity} uses it already. */
    private org.kylebeep.legacyconnector.v1_7_10.entity.LivingWithoutHost1710 mcc$own;

    private org.kylebeep.legacyconnector.v1_7_10.entity.LivingWithoutHost1710 mcc$own() {
        if (mcc$own == null) mcc$own = new org.kylebeep.legacyconnector.v1_7_10.entity.LivingWithoutHost1710();
        return mcc$own;
    }

    /** 1.7.10 kept the health in the watcher's slot 6, where mods read and write it too; a mod with a slot 6 of its own leaves it here. */
    private float mcc$ownHealth() {
        return dataWatcher != null && dataWatcher.mcc$gamesSlot(6) ? dataWatcher.getWatchableObjectFloat(6) : mcc$own().health;
    }

    private void mcc$ownHealth(float health) {
        mcc$own().health = net.minecraft.util.Mth.clamp(health, 0.0F, getMaxHealth());
        if (dataWatcher != null && dataWatcher.mcc$gamesSlot(6)) dataWatcher.updateObject(6, mcc$own().health);
    }

    /** What the game's entity gets: its maximum before its health, the effects' own changes only once. */
    @Override
    Runnable mcc$carried() {
        var own = mcc$own;
        if (own == null) return super.mcc$carried();
        float health = mcc$ownHealth();
        for (var effect : own.effects.values()) {
            var potion = mcc$potion(effect);
            if (potion != null) potion.removeAttributesModifiersFromEntity(this, getAttributeMap(), effect.getAmplifier());
        }
        return () -> {
            if (!(mcc$entity instanceof LivingEntity living)) return;
            mcc$own = null;
            if (mcc$attributeMap != null) mcc$attributeMap.mcc$carry();
            mcc$applyLegacyMaxHealth();
            for (int slot = 0; slot < 5; slot++) if (own.gear[slot] != null) mcc$putLoaded(slot, own.gear[slot]);
            var effects = new java.util.ArrayList<>(own.others);
            for (var effect : own.effects.values()) effects.add(effect.mcc$modern());
            for (var effect : effects) {
                if (effect == null) continue;
                org.kylebeep.legacyconnector.core.SavedLiving.effect(living, effect);
                effect.getEffect().value().addAttributeModifiers(living.getAttributes(), effect.getAmplifier());
            }
            if (own.absorption != 0.0F) org.kylebeep.legacyconnector.core.LegacyAbsorption.set(living, own.absorption);
            if (living instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superSetHealth(health);
            else living.setHealth(health);
            if (own.headTurned) living.setYHeadRot(own.yawHead);
            if (own.bodyYaw != 0.0F) living.yBodyRot = own.bodyYaw;
            if (own.arrows != 0) living.setArrowCount(own.arrows);
            if (own.hurtTime != 0) living.hurtTime = own.hurtTime;
            if (own.maxHurtTime != 0) living.hurtDuration = own.maxHurtTime;
            if (own.deathTime != 0) living.deathTime = own.deathTime;
            if (own.recentlyHit != 0) mcc$set$recentlyHit(this, own.recentlyHit);
            if (own.lastDamage != 0.0F) mcc$set$lastDamage(this, own.lastDamage);
        };
    }

    @Override
    boolean mcc$knowsItself() {
        return true;
    }

    @Override
    Runnable mcc$leaving() {
        var living = mcc$living();
        var own = new org.kylebeep.legacyconnector.v1_7_10.entity.LivingWithoutHost1710();
        own.health = living.getHealth();
        own.absorption = living.getAbsorptionAmount();
        own.yawHead = living.getYHeadRot();
        own.headTurned = true;
        own.prevYawHead = living.yHeadRotO;
        own.bodyYaw = living.yBodyRot;
        own.prevBodyYaw = living.yBodyRotO;
        own.arrows = living.getArrowCount();
        own.hurtTime = living.hurtTime;
        own.maxHurtTime = living.hurtDuration;
        own.deathTime = living.deathTime;
        own.recentlyHit = mcc$get$recentlyHit(this);
        own.lastDamage = mcc$get$lastDamage(this);
        for (int slot = 0; slot < 5; slot++) own.gear[slot] = ItemStack.mcc$wrap(living.getItemBySlot(mcc$slot(slot)));
        for (var effect : living.getActiveEffects()) {
            var old = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(effect);
            if (old == null) own.others.add(effect);
            else own.effects.put(old.getPotionID(), old);
            effect.getEffect().value().removeAttributeModifiers(living.getAttributes());
        }
        // what it wears changes its numbers again where it is worn
        for (var slot : EquipmentSlot.values()) {
            living.getItemBySlot(slot).forEachModifier(slot, (attribute, modifier) -> {
                var instance = living.getAttribute(attribute);
                if (instance != null) instance.removeModifier(modifier.id());
            });
        }
        if (mcc$attributeMap != null) mcc$attributeMap.mcc$back();
        return () -> {
            mcc$own = own;
            if (dataWatcher.mcc$gamesSlot(6)) dataWatcher.updateObject(6, own.health);
            var world = mcc$get$worldObj(this);
            if (world == null || world.isRemote) return;
            for (var effect : own.effects.values()) {
                var potion = mcc$potion(effect);
                if (potion != null) potion.applyAttributesModifiersToEntity(this, getAttributeMap(), effect.getAmplifier());
            }
        };
    }

    private static legacyconnector.v1_7_10.net.minecraft.potion.Potion mcc$potion(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        var all = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes;
        int id = effect.getPotionID();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    @Override
    public boolean isEntityAlive() {
        return super.isEntityAlive() && (mcc$entity != null || getHealth() > 0.0F);
    }

    protected EntityLivingBase(LivingEntity modern) {
        super(modern);
    }

    public int getArrowCountInEntity() {
        return mcc$entity == null ? mcc$own().arrows : mcc$living().getArrowCount();
    }

    public void setArrowCountInEntity(int count) {
        if (mcc$entity != null) mcc$living().setArrowCount(count);
        else mcc$own().arrows = count;
    }

    /** Ticks an arm swing takes: 6, shorter with Haste, longer with Mining Fatigue (mods reflect this private method). */
    protected int getArmSwingAnimationEnd() {
        if (mcc$entity == null) return 6;
        var living = mcc$living();
        var haste = living.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
        if (haste != null) return 6 - (1 + haste.getAmplifier());
        var fatigue = living.getEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN);
        return fatigue != null ? 6 + (1 + fatigue.getAmplifier()) * 2 : 6;
    }

    public LivingEntity mcc$living() {
        return (LivingEntity) mcc$entity;
    }

    public static float mcc$get$rotationYawHead(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().yawHead : e.mcc$living().getYHeadRot();
    }

    public static void mcc$set$rotationYawHead(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().setYHeadRot(v);
        else {
            e.mcc$own().yawHead = v;
            e.mcc$own().headTurned = true;
        }
    }

    public static float mcc$get$prevRotationYawHead(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().prevYawHead : e.mcc$living().yHeadRotO;
    }

    public static void mcc$set$prevRotationYawHead(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().yHeadRotO = v;
        else e.mcc$own().prevYawHead = v;
    }

    public static float mcc$get$prevRenderYawOffset(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().prevBodyYaw : e.mcc$living().yBodyRotO;
    }

    public static void mcc$set$prevRenderYawOffset(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().yBodyRotO = v;
        else e.mcc$own().prevBodyYaw = v;
    }

    public static float mcc$get$renderYawOffset(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().bodyYaw : e.mcc$living().yBodyRot;
    }

    public static void mcc$set$renderYawOffset(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().yBodyRot = v;
        else e.mcc$own().bodyYaw = v;
    }

    public static int mcc$get$recentlyHit(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().recentlyHit : org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lastHurtByPlayerTime(e.mcc$living());
    }

    public static void mcc$set$recentlyHit(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLastHurtByPlayerTime(e.mcc$living(), v);
        else e.mcc$own().recentlyHit = v;
    }

    public static boolean mcc$get$isSwingInProgress(EntityLivingBase e) {
        return e.mcc$entity != null ? e.mcc$living().swinging : e.mcc$own().swinging;
    }

    public static void mcc$set$isSwingInProgress(EntityLivingBase e, boolean v) {
        if (e.mcc$entity != null) e.mcc$living().swinging = v;
        else e.mcc$own().swinging = v;
    }

    public static int mcc$get$swingProgressInt(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().swingTicks : e.mcc$living().swingTime;
    }

    public static void mcc$set$swingProgressInt(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) e.mcc$living().swingTime = v;
        else e.mcc$own().swingTicks = v;
    }

    public static float mcc$get$swingProgress(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().swingProgress : e.mcc$living().attackAnim;
    }

    public static void mcc$set$swingProgress(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().attackAnim = v;
        else e.mcc$own().swingProgress = v;
    }

    public static float mcc$get$prevSwingProgress(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().prevSwingProgress : e.mcc$living().oAttackAnim;
    }

    public static void mcc$set$prevSwingProgress(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) e.mcc$living().oAttackAnim = v;
        else e.mcc$own().prevSwingProgress = v;
    }

    public static int mcc$get$hurtTime(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().hurtTime : e.mcc$living().hurtTime;
    }

    public static void mcc$set$hurtTime(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) e.mcc$living().hurtTime = v;
        else e.mcc$own().hurtTime = v;
    }

    /** Phantom field: how long the red flash of the last hit lasts. */
    @Deprecated
    public int maxHurtTime;

    public static int mcc$get$maxHurtTime(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().maxHurtTime : e.mcc$living().hurtDuration;
    }

    public static void mcc$set$maxHurtTime(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) e.mcc$living().hurtDuration = v;
        else e.mcc$own().maxHurtTime = v;
    }

    /** Phantom field: ticks after a full hit in which only stronger ones count (20); one hurt test of the game serves both shims. */
    @Deprecated
    public int maxHurtResistantTime;
    private int mcc$hurtWindow = 20;

    public static int mcc$get$maxHurtResistantTime(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$hurtWindow : legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$hurtWindow(e.mcc$living(), e.mcc$hurtWindow);
    }

    public static void mcc$set$maxHurtResistantTime(EntityLivingBase e, int v) {
        e.mcc$hurtWindow = v;
        if (e.mcc$entity != null) legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$setHurtWindow(e.mcc$living(), v);
    }

    /** Phantom field: the player whose hit makes the entity drop experience. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer attackingPlayer;

    public static legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer mcc$get$attackingPlayer(EntityLivingBase e) {
        var by = e.mcc$entity == null ? null : e.mcc$living().lastHurtByPlayer;
        return by != null && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(by) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p ? p : null;
    }

    public static void mcc$set$attackingPlayer(EntityLivingBase e, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer v) {
        if (e.mcc$entity != null) e.mcc$living().lastHurtByPlayer = v != null && v.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null;
    }

    public static int mcc$get$deathTime(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().deathTime : e.mcc$living().deathTime;
    }

    public static void mcc$set$deathTime(EntityLivingBase e, int v) {
        if (e.mcc$entity != null) e.mcc$living().deathTime = v;
        else e.mcc$own().deathTime = v;
    }

    public static float mcc$get$prevHealth(EntityLivingBase e) {
        return e.mcc$base$getHealth();
    }

    public static void mcc$set$prevHealth(EntityLivingBase e, float v) {
    }

    /** Phantom field: whether the death was handled already (the modern entity's own flag). */
    @Deprecated
    protected boolean dead;

    public static boolean mcc$get$dead(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l && org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.dead(l);
    }

    public static void mcc$set$dead(EntityLivingBase e, boolean v) {
        if (e.mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setDead(l, v);
    }

    /** Phantom field: the score a player gets for the kill, the modern {@code deathScore} (the modern death awards it). */
    @Deprecated
    protected int scoreValue;

    public static int mcc$get$scoreValue(EntityLivingBase e) {
        return e.mcc$entity instanceof LivingEntity l ? org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.deathScore(l) : 0;
    }

    public static void mcc$set$scoreValue(EntityLivingBase e, int v) {
        if (e.mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setDeathScore(l, v);
    }

    /** Phantom field: the side the last hit came from, which the hurt camera tilts by (the modern game keeps it for players only). */
    @Deprecated
    public float attackedAtYaw;
    private float mcc$local_attackedAtYaw;

    public static float mcc$get$attackedAtYaw(EntityLivingBase e) {
        return e.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p.getHurtDir() : e.mcc$local_attackedAtYaw;
    }

    public static void mcc$set$attackedAtYaw(EntityLivingBase e, float v) {
        if (e.mcc$entity instanceof net.minecraft.world.entity.player.Player p) p.hurtDir = v;
        else e.mcc$local_attackedAtYaw = v;
    }

    /** Phantom field: the damage of the last hit, the modern entity's {@code lastHurt} (the hit cooldown compares the next hit against it). */
    @Deprecated
    public float lastDamage;

    public static float mcc$get$lastDamage(EntityLivingBase e) {
        return e.mcc$entity == null ? e.mcc$own().lastDamage : org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.lastHurt(e.mcc$living());
    }

    public static void mcc$set$lastDamage(EntityLivingBase e, float v) {
        if (e.mcc$entity != null) org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setLastHurt(e.mcc$living(), v);
        else e.mcc$own().lastDamage = v;
    }

    /** How far the arm swing has got, 0..1 (renderers pose the arm with it). */
    public float getSwingProgress(float partialTicks) {
        return mcc$entity == null ? 0 : mcc$living().getAttackAnim(partialTicks);
    }

    public float getHealth() {
        return mcc$base$getHealth();
    }

    /** The stored health, never through an override of the getter (1.5.2: {@code health} the field; mods' {@code getHealth()} returns it, so reading the field must not call the getter). */
    public static float mcc$storedHealth(EntityLivingBase e) {
        return e.mcc$base$getHealth();
    }

    /** The value of {@link #getHealth()}, for the phantom field accessor (mods override the getter to read the field). */
    private float mcc$base$getHealth() {
        return mcc$entity == null ? mcc$ownHealth() : mcc$living().getHealth();
    }


    public void setHealth(float health) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> ((EntityLivingBase) e).setHealth(health));
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superSetHealth(health);
        else if (mcc$entity != null) mcc$living().setHealth(health);
        else mcc$ownHealth(health);
    }

    /**
     * 1.5.2 and 1.4.7 mobs declared their maximum health by overriding {@code int getMaxHealth()}; the forward layer bridges such an override to this
     * method. The default is the current maximum (the attribute), so a class without an override changes nothing.
     */
    public float mcc$legacyMaxHealth() {
        return getMaxHealth();
    }

    private void mcc$applyLegacyMaxHealth() {
        var l = mcc$entity instanceof LivingEntity living ? living : null;
        if (l == null && mcc$entity != null) return;
        float legacy;
        try {
            legacy = mcc$legacyMaxHealth();
        } catch (RuntimeException e) {
            return;   // the override reads a field of the mod's constructor that is not set yet
        }
        if (l == null) {
            var own = getAttributeMap().getAttributeInstance(SharedMonsterAttributes.maxHealth);
            if (own != null && legacy > 0 && legacy != getMaxHealth()) own.setBaseValue(legacy);
            return;
        }
        net.minecraft.world.entity.ai.attributes.AttributeInstance max = l.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (max != null && legacy > 0 && legacy != l.getMaxHealth()) max.setBaseValue(legacy);
    }

    public final float getMaxHealth() {
        if (mcc$entity != null) return mcc$living().getMaxHealth();
        var max = getAttributeMap().getAttributeInstance(SharedMonsterAttributes.maxHealth);
        return max == null ? 20 : (float) max.getAttributeValue();
    }

    public void heal(float amount) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> ((EntityLivingBase) e).heal(amount));
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superHeal(amount);
        else if (mcc$entity != null) mcc$living().heal(amount);
        else {
            float healed = legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.onLivingHeal(this, amount);
            float health = getHealth();
            if (healed > 0.0F && health > 0.0F) setHealth(health + healed);
        }
    }

    public float getAbsorptionAmount() {
        return mcc$entity == null ? mcc$own().absorption : mcc$living().getAbsorptionAmount();
    }

    public void setAbsorptionAmount(float amount) {
        if (mcc$entity != null) org.kylebeep.legacyconnector.core.LegacyAbsorption.set(mcc$living(), amount);
        else mcc$own().absorption = Math.max(0.0F, amount);
    }

    public Random getRNG() {
        return rand;
    }

    public boolean isChild() {
        return mcc$entity != null && mcc$living().isBaby();
    }

    public int getAge() {
        return mcc$get$entityAge(this);
    }

    public boolean isEntityUndead() {
        return mcc$entity != null ? mcc$living().isInvertedHealAndHarm() : getCreatureAttribute() == EnumCreatureAttribute.UNDEAD;
    }

    public boolean isOnLadder() {
        // a hosted mob's modern onClimbable asks this method when the mod overrides it: the base answers with the vanilla rule instead
        if (mcc$host() != null) return mcc$host().mcc$superOnClimbable();
        if (mcc$entity == null) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.LADDER)) {
            return mcc$living().onClimbable();
        }
    }

    public boolean isPlayerSleeping() {
        return mcc$entity != null && mcc$living().isSleeping();
    }

    public int getTotalArmorValue() {
        if (mcc$entity == null) {
            int points = 0;
            for (ItemStack worn : getLastActiveItems()) {
                if (worn != null && worn.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armour) points += armour.damageReduceAmount;
            }
            return points;
        }
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) return h.mcc$superArmorValue();
        return org.kylebeep.legacyconnector.v1_7_10.entity.WornArmour1710.points(mcc$living());
    }

    /** Ray from the eyes along the look direction, against blocks (null on a miss). */
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition rayTrace(double distance, float partialTicks) {
        var eye = mcc$entity.getEyePosition(partialTicks);
        var look = mcc$entity.getViewVector(partialTicks);
        return ((legacyconnector.v1_7_10.net.minecraft.world.World) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(mcc$entity.level())).rayTraceBlocks(
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x, eye.y, eye.z),
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x + look.x * distance, eye.y + look.y * distance, eye.z + look.z * distance));
    }

    /** The modern slot of a 1.7.10 one: the held item is the off hand's while an item there runs its code. */
    private EquipmentSlot mcc$heldSlot(int legacy) {
        return legacy == 0 && mcc$living() instanceof net.minecraft.world.entity.player.Player p && org.kylebeep.legacyconnector.core.ActingHand.heldIsOff(p)
                ? EquipmentSlot.OFFHAND : mcc$slot(legacy);
    }

    public ItemStack getHeldItem() {
        return mcc$entity == null ? mcc$own().gear[0] : ItemStack.mcc$wrap(mcc$living().getItemBySlot(mcc$heldSlot(0)));
    }

    /** 0 = held item, 1-4 = armor from boots to helmet. */
    /** Vanilla's per-tick copy of the equipment (mods diff it against the current items to notice equip changes). */
    public ItemStack[] previousEquipment = new ItemStack[5];

    /** Called after the living-update event handlers ran, where vanilla's own update refreshed the copy. */
    /** The modern stacks previousEquipment was last copied from (an unchanged slot is not wrapped again). */
    private final net.minecraft.world.item.ItemStack[] mcc$previousModern = new net.minecraft.world.item.ItemStack[5];

    /**
     * Called after every LivingUpdateEvent (for every living entity, every tick): only slots whose modern stack changed are wrapped
     * and copied again (wrapping all five slots each tick was 0.75% of the server tick in ATM10).
     */
    public void mcc$syncPreviousEquipment() {
        if (mcc$entity == null) return;
        for (int i = 0; i < 5; i++) {
            net.minecraft.world.item.ItemStack modern = mcc$living().getItemBySlot(mcc$slot(i));
            net.minecraft.world.item.ItemStack last = mcc$previousModern[i];
            if (last != null && net.minecraft.world.item.ItemStack.matches(last, modern)) continue;
            mcc$previousModern[i] = modern.copy();
            ItemStack current = ItemStack.mcc$wrap(modern);
            previousEquipment[i] = current == null ? null : current.copy();
        }
    }

    public ItemStack getEquipmentInSlot(int slot) {
        if (mcc$entity == null) return mcc$own().gear[slot];
        return org.kylebeep.legacyconnector.v1_7_10.bridge.ModelHookArmor.seen(ItemStack.mcc$wrap(mcc$living().getItemBySlot(mcc$heldSlot(slot))), slot - 1);
    }

    /** {@code getCurrentArmor(slot)}, 0 the boots: 1.7.10 has it on EntityLiving, up to 1.5.2 every living thing had it. */
    public ItemStack func_130225_q(int armorSlot) {
        return getEquipmentInSlot(armorSlot + 1);
    }

    public void setCurrentItemOrArmor(int slot, ItemStack stack) {
        if (mcc$entity != null) mcc$living().setItemSlot(mcc$heldSlot(slot), ItemStack.mcc$toModern(stack));
        else mcc$own().gear[slot] = stack;
    }

    /** A loaded stack: into the slot itself, as the original's reader did, past a mod's {@link #setCurrentItemOrArmor}. */
    final void mcc$putLoaded(int slot, ItemStack stack) {
        if (mcc$living() != null) org.kylebeep.legacyconnector.core.SavedLiving.put(mcc$living(), mcc$slot(slot), ItemStack.mcc$toModern(stack));
        else mcc$own().gear[slot] = stack;
    }

    public ItemStack[] getLastActiveItems() {
        ItemStack[] out = new ItemStack[5];
        for (int i = 0; i < 5; i++) out[i] = getEquipmentInSlot(i);
        return out;
    }

    protected static EquipmentSlot mcc$slot(int legacy) {
        return switch (legacy) {
            case 1 -> EquipmentSlot.FEET;
            case 2 -> EquipmentSlot.LEGS;
            case 3 -> EquipmentSlot.CHEST;
            case 4 -> EquipmentSlot.HEAD;
            default -> EquipmentSlot.MAINHAND;
        };
    }

    /** Puts the rider beside the vehicle it left: on solid ground or water next to it, else on top of the vehicle. */
    public void dismountEntity(Entity vehicle) {
        double x = Entity.mcc$get$posX(vehicle);
        double y = Entity.mcc$get$boundingBox(vehicle).minY + Entity.mcc$get$height(vehicle);
        double z = Entity.mcc$get$posZ(vehicle);
        double px = Entity.mcc$get$posX(this), py = Entity.mcc$get$posY(this), pz = Entity.mcc$get$posZ(this);
        var world = Entity.mcc$get$worldObj(this);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz < 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                int bx = (int) (px + dx), bz = (int) (pz + dz);
                if (!world.func_147461_a(Entity.mcc$get$boundingBox(this).getOffsetBoundingBox(dx, 1.0D, dz)).isEmpty()) continue;
                if (legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, bx, (int) py, bz)) {
                    setPositionAndUpdate(px + dx, py + 1.0D, pz + dz);
                    return;
                }
                if (legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, bx, (int) py - 1, bz)
                        || world.getBlock(bx, (int) py - 1, bz).getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water) {
                    x = px + dx;
                    y = py + 1.0D;
                    z = pz + dz;
                }
            }
        }
        setPositionAndUpdate(x, y, z);
    }

    public void setPositionAndUpdate(double x, double y, double z) {
        if (mcc$entity != null) mcc$entity.teleportTo(x, y, z);
        else setPosition(x, y, z);
    }

    public boolean canEntityBeSeen(Entity other) {
        if (mcc$entity == null || other == null || other.mcc$entity == null || mcc$entity.level() != other.mcc$entity.level()) return false;
        var from = mcc$entity.getEyePosition();
        var to = org.kylebeep.legacyconnector.core.LegacyMobRules.sightEnd(from, other.mcc$entity.getEyePosition());
        // any block with an outline is in the way (tall grass too)
        return mcc$world().rayTraceBlocks(legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(from.x, from.y, from.z),
                legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(to.x, to.y, to.z)) == null;
    }

    public void swingItem() {
        if (mcc$entity != null) mcc$living().swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    public EntityLivingBase getAITarget() {
        return mcc$lastAttacker();
    }

    private EntityLivingBase mcc$lastAttacker() {
        if (mcc$entity == null) return null;
        var t = mcc$living().getLastHurtByMob();
        return t == null ? null : (EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(t);
    }

    public EntityLivingBase getLastAttacker() {
        if (mcc$entity == null) return null;
        var t = mcc$living().getLastHurtMob();
        return t == null ? null : (EntityLivingBase) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(t);
    }

    public void knockBack(Entity source, float strength, double dx, double dz) {
        if (mcc$entity == null) return;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$entity, org.kylebeep.legacyconnector.core.swap.SwapSlot.KNOCKBACK)) {
            if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost host) host.mcc$knockBack(0.4F, dx, dz);
            else mcc$living().knockback(0.4F, dx, dz);
        }
    }

    /** 1.7.10's server played a player's sound for everybody but that player, whose client played it itself, with the particles. */
    public void renderBrokenItemStack(ItemStack stack) {
        if (stack == null) return;
        playSound("random.break", 0.8F, 0.8F + (mcc$entity == null ? rand.nextFloat() : mcc$entity.level().random.nextFloat()) * 0.4F);
        if (mcc$entity != null) org.kylebeep.legacyconnector.core.BrokenOnClient.particles(mcc$living(), stack.mcc$modern());
    }

    /**
     * 2: hurt. Today's game tells of damage in another way, so this comes only from a mod that sends or calls it. 3: dead; the game does that itself for
     * an entity it has.
     */
    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 2) {
            mcc$set$limbSwingAmount(this, 1.5F);
            mcc$set$hurtResistantTime(this, mcc$get$maxHurtResistantTime(this));
            mcc$set$maxHurtTime(this, 10);
            mcc$set$hurtTime(this, 10);
            mcc$set$attackedAtYaw(this, 0.0F);
            playSound(getHurtSound(), getSoundVolume(), (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            attackEntityFrom(DamageSource.generic, 0.0F);
        } else if (state == 3) {
            if (mcc$entity != null) return;
            playSound(getDeathSound(), getSoundVolume(), (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            setHealth(0.0F);
            onDeath(DamageSource.generic);
        } else {
            super.handleHealthUpdate(state);
        }
    }

    /** Phantom field: the active effects by potion id; accesses are redirected to {@code mcc$get$activePotionsMap}. */
    @Deprecated
    public java.util.HashMap activePotionsMap;

    /** The active effects by potion id. 1.7.10 kept them in this map: what is taken out of it or put into it changes the mob's effects. */
    public static java.util.HashMap mcc$get$activePotionsMap(EntityLivingBase e) {
        var map = new org.kylebeep.legacyconnector.core.LiveView.Mapped<Integer, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect>(e::addPotionEffect,
                pe -> e.removePotionEffect(pe.getPotionID()));
        for (legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect pe : e.mcc$activeEffects()) map.hold(pe.getPotionID(), pe);
        return map;
    }

    public static void mcc$set$activePotionsMap(EntityLivingBase e, java.util.HashMap v) {
        java.util.List<Object> effects = v == null ? java.util.List.of() : new java.util.ArrayList<Object>(v.values());
        e.clearActivePotions();
        for (Object o : effects) {
            if (o instanceof legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect pe) e.addPotionEffect(pe);
        }
    }

    public boolean isPotionActive(int potionId) {
        return mcc$entity != null ? org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.isActive(mcc$living(), potionId) : mcc$own().effects.containsKey(potionId);
    }

    public boolean isPotionActive(legacyconnector.v1_7_10.net.minecraft.potion.Potion potion) {
        return potion != null && isPotionActive(potion.id);
    }

    public legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect getActivePotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion potion) {
        if (potion == null) return null;
        if (mcc$entity == null) return mcc$own().effects.get(potion.id);
        var holder = org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.effectOrNull(potion.id);
        var modern = holder == null ? null : mcc$living().getEffect(holder);
        return modern == null ? null : legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(modern, mcc$living());
    }

    /** 1.7.10 handed out its own values: an effect taken out of them is taken from the mob. */
    public java.util.Collection<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> getActivePotionEffects() {
        return org.kylebeep.legacyconnector.core.LiveView.of(mcc$activeEffects(), e -> removePotionEffect(e.getPotionID()));
    }

    private java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> mcc$activeEffects() {
        java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> out = new java.util.ArrayList<>();
        if (mcc$entity == null) {
            out.addAll(mcc$own().effects.values());
            return out;
        }
        for (var modern : mcc$living().getActiveEffects()) {
            var e = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(modern, mcc$living());
            if (e != null) out.add(e);
        }
        return out;
    }

    public void removePotionEffect(int potionId) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> ((EntityLivingBase) e).removePotionEffect(potionId));
        if (mcc$entity != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.remove(mcc$living(), potionId);
            return;
        }
        var ended = mcc$own().effects.remove(potionId);
        if (ended != null) onFinishedPotionEffect(ended);
    }

    public void clearActivePotions() {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> ((EntityLivingBase) e).clearActivePotions());
        if (mcc$entity != null) {
            mcc$living().removeAllEffects();
            return;
        }
        var world = mcc$get$worldObj(this);
        if (world != null && world.isRemote) return;
        for (var effect : mcc$activeEffects()) {
            mcc$own().effects.remove(effect.getPotionID());
            onFinishedPotionEffect(effect);
        }
    }

    /** Experience dropped on death; reflected on by mods that boost it (EnderCore). */
    protected int getExperiencePoints(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return 0;
    }

    public void addPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.OneWorld125.change(this, e -> ((EntityLivingBase) e).addPotionEffect(effect));
        if (effect == null) return;
        if (mcc$entity == null) {
            if (!isPotionApplicable(effect)) return;
            var active = mcc$own().effects.get(effect.getPotionID());
            if (active != null) {
                active.combine(effect);
                onChangedPotionEffect(active, true);
            } else {
                mcc$own().effects.put(effect.getPotionID(), effect);
                onNewPotionEffect(effect);
            }
            return;
        }
        // a mod's own class behind one of the game's entities (a machine's player) may refuse it; a host asks its mob by itself
        if (!mcc$hosted() && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(getClass(), "isPotionApplicable",
                legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.class) && !isPotionApplicable(effect)) return;
        mcc$living().addEffect(effect.mcc$modern());
    }

    public boolean attackEntityAsMob(Entity target) {
        if (mcc$hosted() && !(this instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob)) {
            setLastAttacker(target); // only a monster's class hits for its attack damage; an animal's own attack calls this and hits itself
            return false;
        }
        return mcc$entity != null && target.mcc$entity != null && mcc$living().doHurtTarget(target.mcc$entity);
    }

    private legacyconnector.v1_7_10.net.minecraft.util.CombatTracker mcc$combatTracker;

    public legacyconnector.v1_7_10.net.minecraft.util.CombatTracker getCombatTracker() {
        if (mcc$combatTracker == null) mcc$combatTracker = new legacyconnector.v1_7_10.net.minecraft.util.CombatTracker(this);
        return mcc$combatTracker;
    }

    /**
     * Takes damage that got past invulnerability: armour, resistance and absorption reduce it, the rest comes off health
     * (the modern actuallyHurt, which hosts route here so mods' overrides apply). Without a host only absorption is applied.
     */
    protected void damageEntity(DamageSource source, float amount) {
        if (mcc$entity == null || source == null) return;
        var modern = source.mcc$modern(mcc$entity.level());
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) {
            h.mcc$superActuallyHurt(modern, amount);
            return;
        }
        if (isEntityInvulnerable()) return;
        LivingEntity l = mcc$living();
        float absorbed = Math.min(amount, l.getAbsorptionAmount());
        l.setAbsorptionAmount(l.getAbsorptionAmount() - absorbed);
        float rest = amount - absorbed;
        if (rest > 0.0F) {
            l.getCombatTracker().recordDamage(modern, rest);
            l.setHealth(l.getHealth() - rest);
        }
    }

    public final void mcc$damageEntity(DamageSource source, float amount) {
        damageEntity(source, amount);
    }

    public void onDeath(DamageSource source) {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) {
            h.mcc$superDie(source.mcc$modern(mcc$entity.level()));
            return;
        }
        // one of the game's that a mod kills itself dies its present death, once; a player only when no health is left, as on 1.12.2
        var l = mcc$entity == null ? null : mcc$living();
        if (l != null && !l.level().isClientSide() && (!(l instanceof net.minecraft.world.entity.player.Player) || l.getHealth() <= 0.0F)) {
            org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.die(l, source != null ? source.mcc$modern(l.level()) : l.damageSources().generic());
        }
    }

    /**
     * 1.7.10's per-tick action hook of every living entity (func_70626_be); a mod's {@code EntityLivingBase} subclass that is no mob (Portal Gun's
     * turret looks for targets here) overrides it, and {@link #mcc$serverAiStep} is what the host calls.
     */
    protected void updateEntityActionState() {
        if (!mcc$forwardActionState() && mcc$hosted()) mcc$set$entityAge(this, mcc$get$entityAge(this) + 1);
    }

    /**
     * Inside the swap slot's dispatch of a coremod's override of {@link #updateEntityActionState} (Player API on the player: Smart Moving reads the
     * jump flag there), the override's super call is the modern {@code serverAiStep}, run here; true when it ran.
     */
    protected final boolean mcc$forwardActionState() {
        if (!(mcc$entity instanceof net.minecraft.world.entity.LivingEntity living)
                || !org.kylebeep.legacyconnector.core.swap.SwapGuard.inside(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.ACTION_STATE)) return false;
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.ACTION_STATE)) {
            ((org.kylebeep.legacyconnector.mixin.LivingEntityServerAiStepInvoker) living).legacyconnector$serverAiStep();
        }
        return true;
    }

    /** The swap slot's call of {@link #updateEntityActionState} (protected). */
    public static void mcc$swapActionState(EntityLivingBase entity) {
        entity.updateEntityActionState();
    }

    public void mcc$serverAiStep() {
        updateEntityActionState();
    }

    public void onLivingUpdate() {
        // a coremod's swapped player class runs this override from the modern aiStep (PlayerSwapRuntime): its super call is the modern aiStep itself
        if (mcc$entity instanceof net.minecraft.world.entity.LivingEntity living && org.kylebeep.legacyconnector.core.swap.SwapGuard.inside(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.LIVING_UPDATE)) {
            living.aiStep();
            return;
        }
        if (attackTime > 0) --attackTime;
        // the modern update below does the walking, towards what the fields say now: a mod's setPositionAndRotation2 may only write them, without a super call
        if (newPosRotationIncrements > 0) {
            if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) {
                h.mcc$superLerpTo(newPosX, newPosY - mcc$yShift(), newPosZ, (float) newRotationYaw, (float) newRotationPitch, newPosRotationIncrements);
            }
            --newPosRotationIncrements;
        }
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superAiStep();
    }

    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        newPosX = x;
        newPosY = y;
        newPosZ = z;
        newRotationYaw = yaw;
        newRotationPitch = pitch;
        newPosRotationIncrements = increments;
        super.setPositionAndRotation2(x, y, z, yaw, pitch, increments);
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(7, Integer.valueOf(0));
        dataWatcher.addObject(8, Byte.valueOf((byte) 0));
        dataWatcher.addObject(9, Byte.valueOf((byte) 0));
        dataWatcher.addObject(6, Float.valueOf(1.0F));
    }

    // ------------------------------------------------------------------ attributes

    protected void applyEntityAttributes() {
        getAttributeMap().registerAttribute(SharedMonsterAttributes.maxHealth);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.knockbackResistance);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.movementSpeed);
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap getAttributeMap() {
        return mcc$ownAttributeMap();
    }

    private legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap mcc$ownAttributeMap() {
        if (mcc$attributeMap == null) {
            mcc$attributeMap = new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.ServersideAttributeMap();
            mcc$attributeMap.mcc$bind(() -> mcc$entity instanceof LivingEntity l ? l : null);
        }
        return mcc$attributeMap;
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttributeInstance getEntityAttribute(
            legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttribute attribute) {
        return getAttributeMap().getAttributeInstance(attribute);
    }

    /** What only the old game's attributes say goes into the modern entity's {@code persistent} data, right before the entity is saved. */
    public final void mcc$saveOwnAttributes(net.minecraft.nbt.CompoundTag persistent) {
        if (mcc$attributeMap == null) return;
        var held = mcc$attributeMap.mcc$held();
        org.kylebeep.legacyconnector.core.OwnAttributes.write(persistent, "1.7.10", SharedMonsterAttributes.mcc$write(held.values()).mcc$modern(), held.keySet());
    }

    /** Read back when the entity's data is, so before it joins the world. As in the old game, one that no mod has registered is passed over. */
    public final void mcc$loadOwnAttributes(net.minecraft.nbt.CompoundTag persistent) {
        if (mcc$attributeMap == null) return;
        var saved = org.kylebeep.legacyconnector.core.OwnAttributes.read(persistent, "1.7.10");
        if (!saved.isEmpty()) SharedMonsterAttributes.func_151475_a(mcc$attributeMap, new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList(saved));
    }

    public EnumCreatureAttribute getCreatureAttribute() {
        if (mcc$entity instanceof LivingEntity l && !mcc$hosted()) {
            if (l.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)) return EnumCreatureAttribute.UNDEAD;
            if (l.getType().is(net.minecraft.tags.EntityTypeTags.ARTHROPOD)) return EnumCreatureAttribute.ARTHROPOD;
        }
        return EnumCreatureAttribute.UNDEFINED;
    }

    // ------------------------------------------------------------------ movement

    /** Vanilla movement for one tick; legacy flying/swimming mobs override this. */
    public void moveEntityWithHeading(float strafe, float forward) {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) {
            h.mcc$superTravel(strafe, forward);
            return;
        }
        // any other living entity (a player, a vanilla mob): the game's travel; inside a swap dispatch (a coremod's override of this method
        // calling super) with the vertical input of the game's call, which 1.7.10's two arguments do not carry
        if (mcc$host() == null && mcc$entity instanceof net.minecraft.world.entity.LivingEntity living) {
            var pending = org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime.pending(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.TRAVEL);
            double up = pending != null && pending[2] instanceof net.minecraft.world.phys.Vec3 v ? v.y : 0.0;
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.TRAVEL)) {
                living.travel(new net.minecraft.world.phys.Vec3(strafe, up, forward));
            }
        }
    }

    public void moveFlying(float strafe, float forward, float friction) {
        if (mcc$entity != null) mcc$entity.moveRelative(friction, new net.minecraft.world.phys.Vec3(strafe, 0, forward));
    }

    /**
     * The speed walking accelerates with. Mobs on the old AI (isAIEnabled() false: HBM's glyphids) walked at 0.1 whatever their
     * movement speed attribute, which only set how hard they pushed forward; the new AI's move helper sets it per move.
     */
    public float getAIMoveSpeed() {
        if (!isAIEnabled()) return 0.1F;
        return mcc$entity instanceof LivingEntity l ? l.getSpeed() : 0.1F;
    }

    public void setAIMoveSpeed(float speed) {
        if (mcc$entity instanceof LivingEntity l) l.setSpeed(speed);
    }

    public void setJumping(boolean jumping) {
        mcc$local_isJumping = jumping;
        if (jumping) mcc$jumpPulse = true;
        if (mcc$entity instanceof LivingEntity l && !(l instanceof net.minecraft.world.entity.Mob)) l.setJumping(jumping);
    }

    protected void jump() {
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyMobHost m) {
            m.mcc$jump();
            return;
        }
        // any other living entity: the game's jump (a coremod's override of this method calling super lands here)
        if (mcc$host() == null && mcc$entity instanceof net.minecraft.world.entity.LivingEntity living) {
            try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(living, org.kylebeep.legacyconnector.core.swap.SwapSlot.JUMP)) {
                living.jumpFromGround();
            }
        }
    }

    /** {@link #jump} for the class swap's dispatch ({@code PlayerSwaps1710}) and the hosts, which sit outside this package. */
    public static void mcc$swapJump(EntityLivingBase entity) {
        entity.jump();
    }

    public float getRotationYawHead() {
        return mcc$get$rotationYawHead(this);
    }

    public void setRotationYawHead(float yaw) {
        mcc$set$rotationYawHead(this, yaw);
    }

    public boolean isAIEnabled() {
        return false;
    }

    /** The task AI's step; {@code EntityLiving} fills it. */
    protected void updateAITasks() {
    }

    protected void updateAITick() {
    }

    @Override
    public boolean canBeCollidedWith() {
        return mcc$hosted() ? isEntityAlive() : super.canBeCollidedWith();
    }

    @Override
    public boolean canBePushed() {
        return mcc$hosted() ? isEntityAlive() : super.canBePushed();
    }

    // ------------------------------------------------------------------ combat

    /** 1.7.10's own keys, for a mod's own tag; in the layer's save the modern entity wrote its keys, which are read back by it. */
    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (!mcc$ownTag(tag)) mcc$oldKeys(tag);
    }

    @Override
    void mcc$addOldKeys(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        var old = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        // one of the game's own says all of 1.7.10's keys (a donkey's Type, a zombie's IsVillager); a mod's mob writes its own itself
        if (mcc$entity == null || mcc$hosted()) mcc$oldKeys(old);
        else try {
            writeEntityToNBT(old);
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 keys of " + getClass().getSimpleName(), null, e); // the save itself is complete
        }
        org.kylebeep.legacyconnector.core.OldKeys.add(tag.mcc$modern(), old.mcc$modern(), mcc$effectPlaces());
    }

    /** Where the effects that have a number here are among all of the entity's, null when every one has. */
    private int[] mcc$effectPlaces() {
        if (mcc$living() == null) return null;
        var places = new java.util.ArrayList<Integer>();
        int at = 0;
        for (var modern : mcc$living().getActiveEffects()) {
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.idOf(modern.getEffect()) >= 0) places.add(at);
            at++;
        }
        return places.size() == at ? null : places.stream().mapToInt(Integer::intValue).toArray();
    }

    void mcc$oldKeys(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        tag.setFloat("HealF", getHealth());
        tag.setShort("Health", (short) ((int) Math.ceil(getHealth())));
        tag.setShort("HurtTime", (short) mcc$get$hurtTime(this));
        tag.setShort("DeathTime", (short) mcc$get$deathTime(this));
        tag.setShort("AttackTime", (short) attackTime);
        tag.setFloat("AbsorptionAmount", getAbsorptionAmount());
        // the original took the equipment's modifiers off for this and put them back; here they are applied unsaved and left out
        tag.setTag("Attributes", SharedMonsterAttributes.writeBaseAttributeMapToNBT(getAttributeMap()));
        var effects = getActivePotionEffects();
        if (effects.isEmpty()) return;
        var list = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        for (var effect : effects) list.appendTag(effect.writeCustomPotionEffectToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()));
        tag.setTag("ActiveEffects", list);
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        var living = mcc$entity instanceof LivingEntity l ? l : null;
        if (mcc$ownTag(tag)) {
            // the host has read its own keys; these are 1.7.10's, but for those the layer added and no mod changed
            tag = mcc$present(tag);
            mcc$readOldAttributes(tag);
            mcc$readOldEffects(tag, living);
            if (tag.hasKey("HealF", 99)) setHealth(tag.getFloat("HealF"));
            if (tag.hasKey("AttackTime", 99)) attackTime = tag.getShort("AttackTime");
            return;
        }
        tag = mcc$present(tag);
        setAbsorptionAmount(tag.getFloat("AbsorptionAmount"));
        mcc$readOldAttributes(tag);
        if (living != null) org.kylebeep.legacyconnector.core.SavedLiving.present(living, tag.mcc$modern());
        mcc$readOldEffects(tag, living);
        if (tag.hasKey("HealF", 99)) setHealth(tag.getFloat("HealF"));
        else if (!tag.hasKey("Health")) setHealth(getMaxHealth());
        else if (tag.hasKey("Health", 5)) setHealth(tag.getFloat("Health"));
        else if (tag.hasKey("Health", 2)) setHealth(tag.getShort("Health"));
        mcc$set$hurtTime(this, tag.getShort("HurtTime"));
        mcc$set$deathTime(this, tag.getShort("DeathTime"));
        attackTime = tag.getShort("AttackTime");
    }

    private void mcc$readOldAttributes(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        var world = mcc$entity == null ? mcc$get$worldObj(this) : null;
        boolean server = mcc$entity != null ? !mcc$entity.level().isClientSide() : world != null && !world.isRemote;
        if (tag.hasKey("Attributes", 9) && server) SharedMonsterAttributes.func_151475_a(getAttributeMap(), tag.getTagList("Attributes", 10));
    }

    private void mcc$readOldEffects(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag, LivingEntity living) {
        if ((living != null || mcc$entity == null) && tag.hasKey("ActiveEffects", 9)) {
            var list = tag.getTagList("ActiveEffects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                var effect = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
                if (effect == null) continue;
                if (living != null) org.kylebeep.legacyconnector.core.SavedLiving.effect(living, effect.mcc$modern());
                else mcc$own().effects.put(effect.getPotionID(), effect);
            }
        }
    }

    public void setRevengeTarget(EntityLivingBase target) {
        mcc$lastAttacker(target);
    }

    private void mcc$lastAttacker(EntityLivingBase target) {
        var attacker = target == null ? null : target.mcc$living();
        // the host would ask this entity's own method once more
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost host) host.mcc$superLastHurtByMob(attacker);
        else if (mcc$entity instanceof LivingEntity l) l.setLastHurtByMob(attacker);
    }

    public int getRevengeTimer() {
        return mcc$entity instanceof LivingEntity l ? l.getLastHurtByMobTimestamp() : 0;
    }

    public void setLastAttacker(Entity target) {
        if (mcc$entity instanceof LivingEntity l && target != null && target.mcc$entity instanceof LivingEntity t) l.setLastHurtMob(t);
    }

    /** The 1.4.7 name of {@link #setLastAttacker}. */
    public void setLastAttackingEntity(Entity target) {
        setLastAttacker(target);
    }

    /** 1.4.7: the factor Speed and Slowness effects put on the walking speed (+20% per Speed level, -15% per Slowness level). */
    public float getSpeedModifier() {
        float factor = 1.0F;
        legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect speed = getActivePotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion.moveSpeed);
        if (speed != null) factor *= 1.0F + 0.2F * (speed.getAmplifier() + 1);
        legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect slow = getActivePotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.Potion.moveSlowdown);
        if (slow != null) factor *= 1.0F - 0.15F * (slow.getAmplifier() + 1);
        return factor;
    }

    /** 1.4.7: the URL the entity's skin is downloaded from (null for the texture its renderer names). */
    public String skinUrl;

    /** The entity's team on its level's scoreboard (players and mobs a team lists by UUID). */
    public legacyconnector.v1_7_10.net.minecraft.scoreboard.Team getTeam() {
        if (mcc$entity == null || !(mcc$entity.getTeam() instanceof net.minecraft.world.scores.PlayerTeam team)) return null;
        return legacyconnector.v1_7_10.net.minecraft.scoreboard.Scoreboard.mcc$wrap(team.getScoreboard()).getTeam(team.getName());
    }

    /**
     * 1.7.10: {@code isOnTeam(other.getTeam())}, so a mod's own {@code getTeam()} override decides; the modern rule (owners, raiders) still
     * counts for the game's own entities.
     */
    public boolean isOnSameTeam(EntityLivingBase other) {
        if (other == null) return false;
        if (isOnTeam(other.getTeam())) return true;
        return mcc$entity != null && other.mcc$entity != null && mcc$entity.isAlliedTo(other.mcc$entity);
    }

    public boolean canBreatheUnderwater() {
        // a hosted entity answers with the legacy default: the host asks this method itself
        return !mcc$hosted() && mcc$entity instanceof LivingEntity l && l.canBreatheUnderwater();
    }

    // ------------------------------------------------------------------ death, drops, sounds (bridged for the host)

    protected void dropFewItems(boolean recentlyHit, int looting) {
    }

    protected void dropEquipment(boolean recentlyHit, int looting) {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superDropEquipment();
        // a view of a vanilla mob (a mod's item dropping a zombie's gear): the game's own gear drop, with its drop chances
        else if (mcc$entity instanceof net.minecraft.world.entity.Mob mob && !mcc$hosted()) {
            org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.dropMobEquipment(mob, recentlyHit);
        }
    }

    protected void dropRareDrop(int looting) {
    }

    /** {@code func_146066_aG} (MCP {@code canDropLoot}): whether the entity drops its loot when it dies: no child but a monster's does (mods turn it off per entity). */
    protected boolean func_146066_aG() {
        return !isChild();
    }

    /** For the host: {@link #func_146066_aG}. */
    public final boolean mcc$canDropLoot() {
        return func_146066_aG();
    }

    /** The roll that decided on the rare drop, which {@code LivingDropsEvent.specialDropValue} tells mods. */
    public int mcc$specialDrop;

    public final void mcc$dropLoot(boolean recentlyHit, int looting) {
        mcc$specialDrop = 0;
        if (!func_146066_aG()) return;
        dropFewItems(recentlyHit, looting);
        dropEquipment(recentlyHit, looting);
        if (!recentlyHit) return;
        mcc$specialDrop = getRNG().nextInt(200) - looting;
        if (mcc$specialDrop < 5) dropRareDrop(mcc$specialDrop <= 0 ? 1 : 0);
    }

    protected String getHurtSound() {
        return "game.neutral.hurt";
    }

    protected String getDeathSound() {
        return "game.neutral.die";
    }

    protected float getSoundVolume() {
        return 1.0F;
    }

    protected float getSoundPitch() {
        float base = isChild() ? 1.5F : 1.0F;
        return (getRNG().nextFloat() - getRNG().nextFloat()) * 0.2F + base;
    }

    /** The sound of a fall that hurts this much: more than 4 is the big one. */
    protected String func_146067_o(int damage) {
        return damage > 4 ? "game.neutral.hurt.fall.big" : "game.neutral.hurt.fall.small";
    }

    public final String mcc$fallSound(int damage) {
        return func_146067_o(damage);
    }

    public final String mcc$hurtSound() {
        return getHurtSound();
    }

    public final String mcc$deathSound() {
        return getDeathSound();
    }

    public final float mcc$soundVolume() {
        return getSoundVolume();
    }

    public final float mcc$soundPitch() {
        return getSoundPitch();
    }

    /**
     * 1.7.10 {@code !worldObj.isRemote}: despite the name, true on the logical server; {@code EntityClientPlayerMP} answers true as well (the local
     * player moves itself), which mods read to run their own movement for the entity this side controls (a flight modifier's travel hook). 1.21.1 says
     * the same of the local player with {@code isEffectiveAi}; on the server the answer stays the plain side check (a mob's NoAI flag is not 1.7.10's).
     */
    public boolean isClientWorld() {
        return mcc$entity != null && (!mcc$entity.level().isClientSide() || mcc$entity.isEffectiveAi());
    }

    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getItemIcon(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int pass) {
        return stack.getItem().requiresMultipleRenderPasses() ? stack.getItem().getIconFromDamageForRenderPass(stack.getItemDamage(), pass) : stack.getIconIndex();
    }

    /** Who gets the credit for killing this entity: the player who hit it last, else its last attacker (the modern kill credit). */
    public EntityLivingBase func_94060_bK() {
        var killer = mcc$entity instanceof LivingEntity l ? l.getKillCredit() : null;
        return killer != null && org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(killer) instanceof EntityLivingBase e ? e : null;
    }

    /** A dead mob cannot move or act. */
    public final boolean mcc$isMovementBlocked() {
        return isMovementBlocked();
    }

    protected boolean isMovementBlocked() {
        return getHealth() <= 0.0F;
    }

    /** A player's arm swings in the modern game; what a mod added to the method runs here, once per tick as 1.7.10 ran it. */
    public final void mcc$armSwingTick() {
        updateArmSwingProgress();
    }

    protected void updateArmSwingProgress() {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superSwing();
    }

    // ------------------------------------------------------------------ collisions, pickups, teams

    /** Pushes away an entity this one touches. Hosts route the modern push here so mods' overrides run. */
    protected void collideWithEntity(Entity other) {
        if (other == null) return;
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h && other.mcc$entity != null) {
            h.mcc$superDoPush(other.mcc$entity);
            return;
        }
        other.applyEntityCollision(this);
    }

    public final void mcc$collideWithEntity(Entity other) {
        collideWithEntity(other);
    }

    /** Shows {@code entity} (an item or orb) flying into this entity as it is picked up. */
    public void onItemPickup(Entity entity, int count) {
        if (entity != null && entity.mcc$entity != null && mcc$entity instanceof LivingEntity l && !l.level().isClientSide()) l.take(entity.mcc$entity, count);
    }

    /** Credits {@code score} points for killing {@code killed}; only players keep a score. */
    public void addToPlayerScore(Entity killed, int score) {
    }

    /** The tick the entity last hit another one (see {@link #setLastAttacker}). */
    public int getLastAttackerTime() {
        return mcc$entity instanceof LivingEntity l ? l.getLastHurtMobTimestamp() : 0;
    }

    public boolean isOnTeam(legacyconnector.v1_7_10.net.minecraft.scoreboard.Team team) {
        var mine = getTeam();
        return mine != null && mine.isSameTeam(team);
    }

    /** Whether the name tag is always drawn (mobs: when set with a name tag; never for others). */
    public boolean getAlwaysRenderNameTagForRender() {
        return false;
    }

    protected boolean isPlayer() {
        return false;
    }

    // ------------------------------------------------------------------ potions

    /** Forge: removes every effect {@code stack} cures (milk cures all vanilla effects). */
    public void curePotionEffects(ItemStack stack) {
        if (!(mcc$entity instanceof LivingEntity l) || l.level().isClientSide()) return;
        var cure = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$cureFor(stack);
        if (cure != null) l.removeEffectsCuredBy(cure);
    }

    /** Whether the effect can be applied (the undead are immune to regeneration and poison). */
    public boolean isPotionApplicable(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        if (effect == null) return false;
        if (mcc$entity instanceof LivingEntity l && !mcc$hosted()) {
            var holder = org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.effectOrNull(effect.getPotionID());
            return holder == null || l.canBeAffected(effect.mcc$modern());
        }
        if (getCreatureAttribute() == EnumCreatureAttribute.UNDEAD) {
            int id = effect.getPotionID();
            return id != legacyconnector.v1_7_10.net.minecraft.potion.Potion.regeneration.id && id != legacyconnector.v1_7_10.net.minecraft.potion.Potion.poison.id;
        }
        return true;
    }

    /**
     * Damage after the Resistance effect and protection enchantments (the modern getDamageAfterMagicAbsorb). Hosts route the modern
     * calculation here so mods' overrides run.
     */
    protected float applyPotionDamageCalculations(DamageSource source, float amount) {
        if (!(mcc$entity instanceof LivingEntity l) || source == null) return amount;
        var modern = source.mcc$modern(l.level());
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) return h.mcc$superMagicAbsorb(modern, amount);
        return org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.damageAfterMagicAbsorb(l, modern, amount);
    }

    public final float mcc$applyPotionDamageCalculations(DamageSource source, float amount) {
        return applyPotionDamageCalculations(source, amount);
    }

    /** {@code func_70655_b}: damage left after the armour (the modern getDamageAfterArmorAbsorb). Hosts route the modern calculation here so mods' overrides run. */
    protected float applyArmorCalculations(DamageSource source, float amount) {
        if (source == null || source.isUnblockable()) return amount;
        int armor = 25 - Math.min(25, Math.max(0, getTotalArmorValue()));
        return amount * armor / 25.0F;
    }

    public final float mcc$applyArmorCalculations(DamageSource source, float amount) {
        return applyArmorCalculations(source, amount);
    }

    /** Air left after one tick under water ({@code air - 1}, or {@code air} when Respiration saves the breath). */
    protected int decreaseAirSupply(int air) {
        if (!(mcc$entity instanceof LivingEntity l)) return air - 1;
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) return h.mcc$superDecreaseAirSupply(air);
        return org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.decreaseAirSupply(l, air);
    }

    public final int mcc$decreaseAirSupply(int air) {
        return decreaseAirSupply(air);
    }

    /**
     * One tick of lying dead: after 20 ticks the body disappears in a puff of smoke and drops its experience (the modern tickDeath).
     * Hosts route the modern tickDeath here so mods' death animations run.
     */
    protected void onDeathUpdate() {
        if (mcc$host() instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost h) h.mcc$superTickDeath();
        else if (mcc$entity instanceof LivingEntity l) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.tickDeath(l);
    }

    public final void mcc$onDeathUpdate() {
        onDeathUpdate();
    }

    // Members125 batch 1

    /** Phantom field {@code stuckArrows} of 1.2.5's living entity (the arrows sticking in it, drawn by the renderer). */
    public static int mcc$get$mcc125$stuckArrows(EntityLivingBase e) {
        return e.getArrowCountInEntity();
    }

    public static void mcc$set$mcc125$stuckArrows(EntityLivingBase e, int v) {
        e.setArrowCountInEntity(v);
    }

    /** Phantom field {@code swingArm} of 1.2.5's player (the arm is mid-swing; 1.3 named it {@code isSwingInProgress}). */
    public static boolean mcc$get$mcc125$swingArm(EntityLivingBase e) {
        return e.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l && l.swinging;
    }

    public static void mcc$set$mcc125$swingArm(EntityLivingBase e, boolean v) {
        if (e.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) l.swinging = v;
    }

    /** 1.2.5 {@code EntityLiving.beforeRemove()} (Feather name): an empty hook the 1.2.5 game never called itself; mods override it and call {@code super}. */
    public void mcc125$beforeRemove() {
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

    /** The potion of an effect when one of the three callbacks below was called by a mod, on the server: then they change the attributes, as they did. */
    private legacyconnector.v1_7_10.net.minecraft.potion.Potion mcc$ownCall(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        if (mcc$effectsDone || effect == null || mcc$entity != null && mcc$entity.level().isClientSide()) return null;
        if (mcc$entity == null) {
            var world = mcc$get$worldObj(this);
            return world == null || world.isRemote ? null : mcc$potion(effect);
        }
        int id = effect.getPotionID();
        var all = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes;
        return id < 0 || id >= all.length ? null : all[id];
    }

    /** Called when an effect was newly applied. */
    protected void onNewPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        var potion = mcc$ownCall(effect);
        if (potion != null) potion.applyAttributesModifiersToEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    /** Called when an active effect was replaced by a stronger one. */
    protected void onChangedPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect, boolean reapply) {
        var potion = reapply ? mcc$ownCall(effect) : null;
        if (potion == null) return;
        potion.removeAttributesModifiersFromEntity(this, getAttributeMap(), effect.getAmplifier());
        potion.applyAttributesModifiersToEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    public final void mcc$onFinishedPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        mcc$told(() -> onFinishedPotionEffect(effect));
    }

    public final void mcc$onNewPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        mcc$told(() -> onNewPotionEffect(effect));
    }

    public final void mcc$onChangedPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect, boolean reapply) {
        mcc$told(() -> onChangedPotionEffect(effect, reapply));
    }

    /** The per-tick effect update. */
    protected void updatePotionEffects() {
        if (mcc$entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost host) host.mcc$superTickEffects();
    }

    public final void mcc$updatePotionEffects() {
        updatePotionEffects();
    }

    /** Damages the worn armor by the share of a hit (vanilla's hook on the base; players override it). */
    protected void damageArmor(float damage) {
    }

    /** Called when an effect ended. */
    public void onFinishedPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
        var potion = mcc$ownCall(effect);
        if (potion != null) potion.removeAttributesModifiersFromEntity(this, getAttributeMap(), effect.getAmplifier());
    }

    /** Plays the hurt animation (the red flash and tilt) without damaging: ten ticks of hurt time. */
    public void performHurtAnimation() {
        mcc$set$hurtTime(this, 10);
        if (mcc$entity instanceof LivingEntity l) l.hurtDuration = 10;
    }

    /** The client's side of an effect ending: removes the effect with that id from this view. */
    public void removePotionEffectClient(int potionId) {
        removePotionEffect(potionId);
    }

    /** For the hosts (HostForwards1710): the mod's {@code collideWithNearbyEntities}. */
    public final void mcc$collideWithNearbyEntities() {
        collideWithNearbyEntities();
    }

    /** Pushes the entities this one overlaps (a 0.2 block margin sideways), as 1.7.10 did every living update. */
    protected void collideWithNearbyEntities() {
        legacyconnector.v1_7_10.net.minecraft.world.World world = mcc$world();
        if (world == null) return;
        java.util.List list = world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(this).expand(0.2D, 0.0D, 0.2D));
        if (list == null || list.isEmpty()) return;
        for (Object o : list) {
            Entity other = (Entity) o;
            if (other.canBePushed()) collideWithEntity(other);
        }
    }

    /**
     * {@code func_110146_f} (MCP {@code func_110146_f(bodyYaw, movement)}, the body turn): eases the body yaw towards the given yaw,
     * keeps it within 75 degrees of the head and returns the movement, negated when the head faces away from the body.
     */
    public final float mcc$turnBody(float yaw, float movement) {
        return func_110146_f(yaw, movement);
    }

    protected float func_110146_f(float yaw, float movement) {
        float diff = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.wrapAngleTo180_float(yaw - mcc$get$renderYawOffset(this));
        mcc$set$renderYawOffset(this, mcc$get$renderYawOffset(this) + diff * 0.3F);
        float headRel = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.wrapAngleTo180_float(mcc$get$rotationYaw(this) - mcc$get$renderYawOffset(this));
        boolean behind = headRel < -90.0F || headRel >= 90.0F;
        if (headRel < -75.0F) headRel = -75.0F;
        if (headRel >= 75.0F) headRel = 75.0F;
        mcc$set$renderYawOffset(this, mcc$get$rotationYaw(this) - headRel);
        if (headRel * headRel > 2500.0F) mcc$set$renderYawOffset(this, mcc$get$renderYawOffset(this) + headRel * 0.2F);
        return behind ? -movement : movement;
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

    /** Phantom: the tilt of a falling or climbing player's view. */
    @Deprecated
    public float cameraPitch;

    public static float mcc$get$cameraPitch(EntityLivingBase e) {
        return e.mcc$cameraPitch().now();
    }

    public static void mcc$set$cameraPitch(EntityLivingBase e, float v) {
        e.mcc$cameraPitch().now(v);
    }

    /** Phantom: the same, a tick ago. */
    @Deprecated
    public float prevCameraPitch;

    public static float mcc$get$prevCameraPitch(EntityLivingBase e) {
        return e.mcc$cameraPitch().before();
    }

    public static void mcc$set$prevCameraPitch(EntityLivingBase e, float v) {
        e.mcc$cameraPitch().before(v);
    }

    /** Phantom: {@link #getAttributeMap}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap attributeMap;

    public static legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap mcc$get$attributeMap(EntityLivingBase e) {
        return e.mcc$ownAttributeMap(); // not getAttributeMap: a mod's override may read this field
    }

    public static void mcc$set$attributeMap(EntityLivingBase e, legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap v) {
        e.mcc$attributeMap = v;
    }

    /** Phantom: who hurt the entity last ({@link #getAITarget}). */
    @Deprecated
    public EntityLivingBase entityLivingToAttack;

    public static EntityLivingBase mcc$get$entityLivingToAttack(EntityLivingBase e) {
        return e.mcc$lastAttacker(); // not getAITarget: a mod's override may read this field
    }

    public static void mcc$set$entityLivingToAttack(EntityLivingBase e, EntityLivingBase v) {
        e.mcc$lastAttacker(v);
    }
}
